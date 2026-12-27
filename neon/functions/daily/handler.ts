// Runs once a day from Neon's scheduler: refreshes the official lists, applies retention, sends the update notice.
import { analyzePhone } from "../_shared/engine.ts";
import { LISTS, siteKey } from "../_shared/intel.ts";
import { APP_VERSION, as, env, guarded, json, Refused, sameSecret } from "../_shared/server.ts";

type Row = { name: string; websites: string[]; phones: string[]; added: string };
const COPY = () => env("COPY_URL", "https://data.opensanctions.org/datasets/latest/{}/targets.nested.json");

/** One JSON object per line; unreadable lines are skipped. */
export function parseCopy(text: string): Row[] {
  const out: Row[] = [];
  for (const line of text.split("\n")) {
    try {
      const o = JSON.parse(line), p = o.properties ?? {}, name = o.caption || p.name?.[0];
      if (name) out.push({ name, websites: p.website ?? [], phones: p.phone ?? [], added: p.createdAt?.[0] ?? "" });
    } catch { /* skip */ }
  }
  return out;
}

async function fetchList(id: string, dataset: string): Promise<Row[]> {
  if (id === "bnm_fca") {   // Bank Negara's own Open API first. It answered 404 when checked in December 2026.
    try {
      const r = await fetch(env("BNM_URL", "https://api.bnm.gov.my/public/consumer-alert"), { headers: { Accept: "application/vnd.BNM.API.v1+json" }, signal: AbortSignal.timeout(20_000) });
      const rows = r.ok ? (await r.json()).data : (await r.body?.cancel(), null);
      if (Array.isArray(rows) && rows.length) return rows.map((a) => ({ name: a.name ?? "", websites: a.websites ?? [], phones: a.phones ?? [], added: a.added_date ?? "" }));
    } catch { /* use the copy */ }
  }
  const r = await fetch(COPY().replace("{}", dataset), { signal: AbortSignal.timeout(60_000) });
  if (!r.ok) { await r.body?.cancel(); throw new Error("list unavailable"); }
  return parseCopy(await r.text());
}

export async function sync(id: string): Promise<number> {
  const list = LISTS.find((l) => l.id === id);
  if (!list) throw new Refused(404, "Unknown list");
  const seen = new Set<string>(), rows: { kind: string; value: string; name: string; source: string; added_on: string }[] = [];
  for (const a of await fetchList(list.id, list.dataset)) {
    const name = String(a.name).trim().slice(0, 500);
    if (!name) continue;
    const keys: [string, string][] = a.websites.filter((w) => w?.trim()).map((w): [string, string] => ["url", siteKey(w)]).filter(([, k]) => k);
    for (const p of a.phones) if (p) { const x = analyzePhone(String(p)); if (x.valid && x.kind !== "short_code") keys.push(["phone", x.e164]); }
    for (const [kind, v] of keys.length ? keys : [["name", name.toLowerCase().replace(/\s+/g, " ")]]) {
      const value = v.slice(0, 500);
      if (!value || seen.has(kind + "\0" + value)) continue;
      seen.add(kind + "\0" + value);
      rows.push({ kind, value, name, source: list.source, added_on: String(a.added ?? "").slice(0, 20) });
    }
  }
  if (!rows.length) throw new Error("empty list, keeping the previous copy");
  await as("scamshield_daily", async (q) => {
    await q`delete from scamshield.official_entries where source = ${list.source}`;
    for (let i = 0; i < rows.length; i += 1000) await q`insert into scamshield.official_entries ${q(rows.slice(i, i + 1000))}`;
  });
  return rows.length;
}

const url64 = (b: Uint8Array) => { let s = ""; for (const x of b) s += String.fromCharCode(x); return btoa(s).replaceAll("+", "-").replaceAll("/", "_").replace(/=+$/, ""); };
/** Signs in to Google with the Firebase service account and returns a short-lived token. */
async function googleToken(a: { client_email: string; private_key: string; token_uri: string }): Promise<string> {
  const te = new TextEncoder(), now = Math.floor(Date.now() / 1000), part = (o: unknown) => url64(te.encode(JSON.stringify(o)));
  const head = part({ alg: "RS256", typ: "JWT" }) + "." + part({ iss: a.client_email, scope: "https://www.googleapis.com/auth/firebase.messaging", aud: a.token_uri, iat: now, exp: now + 3600 });
  const der = Uint8Array.from(atob(a.private_key.replace(/-----[^-]+-----|\s/g, "")), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey("pkcs8", der, { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" }, false, ["sign"]);
  const sig = url64(new Uint8Array(await crypto.subtle.sign("RSASSA-PKCS1-v1_5", key, te.encode(head))));
  const r = await fetch(a.token_uri, { method: "POST", body: new URLSearchParams({ grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer", assertion: `${head}.${sig}` }), signal: AbortSignal.timeout(20_000) });
  if (!r.ok) throw new Error("sign-in refused");
  return (await r.json()).access_token;
}
/** Tells every phone once, through one Firebase topic. The message carries only a version number and no list of phones is kept. */
export async function announce(): Promise<string> {
  const v = APP_VERSION(), packed = env("FCM_SERVICE_ACCOUNT_B64");
  if (!v || !packed) return "off: set LATEST_APP_VERSION and FCM_SERVICE_ACCOUNT_B64";
  return await as("scamshield_daily", async (q) => {
    const [{ m }] = await q`select coalesce(max(version), 0) m from scamshield.announcements`;
    // The row is only kept if sending works. A second run waits here, then finds the version taken.
    if (m >= v || !(await q`insert into scamshield.announcements (version) values (${v}) on conflict do nothing`).count) return `version ${v} or newer was already announced`;
    const a = JSON.parse(atob(packed));
    const r = await fetch(`${env("FCM_URL", "https://fcm.googleapis.com/v1/projects/")}${a.project_id}/messages:send`, {
      method: "POST", signal: AbortSignal.timeout(20_000), headers: { Authorization: `Bearer ${await googleToken(a)}`, "Content-Type": "application/json" },
      body: JSON.stringify({ message: { topic: "updates", data: { version_code: String(v) }, android: { priority: "HIGH", ttl: "604800s", collapse_key: "update" } } }),
    });
    await r.body?.cancel();
    if (!r.ok) throw new Error("not sent");
    return `announced version ${v}`;
  });
}

export const handle = guarded(async (r) => {
  // Neon removes this header from outside requests, so its presence proves that the scheduler is calling. The key is for running a job by hand.
  const scheduled = !!r.headers.get("x-neon-trigger-invocation-id");
  if (r.method !== "POST" || !(scheduled || await sameSecret(r.headers.get("x-daily-key") ?? "", env("DAILY_KEY")))) throw new Refused(404, "Not Found");
  const job = new URL(r.url).pathname.replace(/\/+$/, "").split("/").pop()!;
  if (job === "tidy") {
    const old = await as("scamshield_daily", async (q) => {
      await q`delete from scamshield.rate where minute < floor(extract(epoch from now()) / 60)`;
      return (await q`delete from scamshield.reports where created_at < now() - interval '365 days'`).count;
    });
    // Only the type of error is kept: its text could hold part of the key.
    const notice = await announce().catch((e) => `not sent (${e?.name}), it is tried again tomorrow`);
    return json({ reports_expired: old, update_notice: notice });
  }
  return json({ list: job, entries: await sync(job) });
});
