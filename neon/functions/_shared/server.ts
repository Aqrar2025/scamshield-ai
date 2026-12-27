// Database access, encryption and small helpers shared by the two functions.
import postgres from "postgres";

export const env = (k: string, or = "") => process.env[k] || or;
export const RELEASE_URL = () => env("RELEASE_URL", "https://github.com/Aqrar2025/scamshield-ai/releases/latest");
export const APP_VERSION = () => Number(env("LATEST_APP_VERSION", "0")) || 0;

let pool: postgres.Sql | undefined;
const sql = () => pool ??= connect(env("DATABASE_URL"));
function connect(address: string): postgres.Sql {
  const u = new URL(address), local = u.hostname === "localhost";
  u.search = "";   // Neon's address carries options this driver would pass on to the database
  // The certificate is checked, so nobody on the way can pose as the database.
  return postgres(u.href, { max: 5, idle_timeout: 20, connect_timeout: 15, prepare: false, ssl: local ? false : "verify-full", onnotice: () => {} });
}

/** Runs queries as a role that can only do what its row-level security policies allow. */
export function as<T>(role: "scamshield_api" | "scamshield_daily", work: (q: postgres.TransactionSql) => Promise<T>): Promise<T> {
  return sql().begin(async (q) => { await q.unsafe(`set local role ${role}; set local statement_timeout = '20s'`); return await work(q); }) as Promise<T>;
}

const te = new TextEncoder();
const b64 = (b: Uint8Array) => { let s = ""; for (const x of b) s += String.fromCharCode(x); return btoa(s); };
const unb64 = (s: string) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
/** One secret, two separate keys: one for hashing, one for encryption. */
const keys = (() => {
  let k: Promise<{ mac: CryptoKey; aes: CryptoKey }> | undefined;
  return () => k ??= (async () => {
    const raw = unb64(env("DATA_KEY"));
    if (raw.length !== 32) throw new Error("DATA_KEY must be 32 bytes in base64");
    const base = await crypto.subtle.importKey("raw", raw, "HKDF", false, ["deriveKey"]);
    const from = (info: string) => ({ name: "HKDF", hash: "SHA-256", salt: new Uint8Array(), info: te.encode(info) });
    return {
      mac: await crypto.subtle.deriveKey(from("scamshield hash"), base, { name: "HMAC", hash: "SHA-256", length: 256 }, false, ["sign"]),
      aes: await crypto.subtle.deriveKey(from("scamshield seal"), base, { name: "AES-GCM", length: 256 }, false, ["encrypt", "decrypt"]),
    };
  })();
})();
export async function keyedHash(v: string): Promise<string> {
  const h = new Uint8Array(await crypto.subtle.sign("HMAC", (await keys()).mac, te.encode(v)));
  return [...h].map((b) => b.toString(16).padStart(2, "0")).join("");
}
export async function seal(v: unknown): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const c = new Uint8Array(await crypto.subtle.encrypt({ name: "AES-GCM", iv }, (await keys()).aes, te.encode(JSON.stringify(v))));
  return "1." + b64(iv) + "." + b64(c);
}
export async function unseal(s: string): Promise<unknown> {
  const [, iv, c] = s.split(".");
  return JSON.parse(new TextDecoder().decode(await crypto.subtle.decrypt({ name: "AES-GCM", iv: unb64(iv) }, (await keys()).aes, unb64(c))));
}
/** Compares two secrets without revealing by timing how much of them matched. */
export async function sameSecret(a: string, b: string): Promise<boolean> {
  return !!b && await keyedHash("cmp:" + a) === await keyedHash("cmp:" + b);
}

export class Refused extends Error {
  constructor(public status: number, public detail: unknown, public headers: Record<string, string> = {}) { super("refused"); }
}
export function json(body: unknown, status = 200, headers: Record<string, string> = {}): Response {
  return new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json", "X-Content-Type-Options": "nosniff", "Referrer-Policy": "no-referrer", "Cache-Control": "no-store", "Strict-Transport-Security": "max-age=31536000", ...headers } });
}
/** Turns any failure into a plain answer. Only the type of error is logged: its text could repeat private input. */
export const guarded = (work: (r: Request) => Promise<Response>) => async (r: Request): Promise<Response> => {
  try { return await work(r); } catch (e) {
    if (e instanceof Refused) return json({ detail: e.detail }, e.status, e.headers);
    console.error("failed:", (e as { code?: string })?.code ?? (e as Error)?.name ?? "unknown");
    return json({ detail: "The server had a problem" }, 503);
  } finally {
    // A request nobody read would block the connection for the next visitor.
    if (r.body && !r.bodyUsed) try { for await (const _ of r.body); } catch { /* the sender hung up */ }
  }
};
