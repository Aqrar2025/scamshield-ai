// The ScamShield API, on the same addresses as the FastAPI server, so the app works with either one.
// Nothing sent here for a check is stored or logged. There are no accounts.
import { big, bigState, warm } from "../_shared/big.ts";
import { analyze, type Analysis, D, ENGINE_VERSION, type Kind, M } from "../_shared/engine.ts";
import { domainAge, gather, LISTS, matchValues } from "../_shared/intel.ts";
import { BIG } from "../_shared/mmbert.ts";
import { check, fuse, state } from "../_shared/scamai.ts";
import { APP_VERSION, as, env, guarded, json, keyedHash, Refused, RELEASE_URL, seal } from "../_shared/server.ts";

const STARTED = Date.now(), MAX_BODY = 64_000;
const KINDS = new Set(["message", "url", "phone", "qr"]);
const len = (s: string) => { let n = 0; for (const _ of s) n++; return n; };

// ---------- input: known fields only, bounded sizes, and errors that never repeat what was sent ----------
type Rule = (v: unknown) => unknown;
const no = (): never => { throw new Error(); };
const text = (lo: number, hi: number): Rule => (v) => { if (typeof v !== "string") no(); const s = (v as string).replaceAll("\0", "").trim(), n = len(s); return n >= lo && n <= hi ? s : no(); };
const match = (re: RegExp): Rule => (v) => typeof v === "string" && re.test(v) ? v : no();
const LANGUAGE: Rule = match(/^(?:en|ms)$/), REGION: Rule = match(/^[A-Z]{2}$/), INSTALL: Rule = match(/^[A-Za-z0-9_-]{20,64}$/);
const listOf = (item: Rule, max: number): Rule => (v) => Array.isArray(v) && v.length > 0 && v.length <= max ? v.map(item) : no();

async function readBody(r: Request, fields: Record<string, [Rule, string?]>): Promise<Record<string, string>> {
  const parts: Uint8Array[] = [];
  let size = 0;
  // Always read to the end, dropping what is too much. Stopping early leaves the rest on a connection that the next visitor shares.
  if (r.body) for await (const c of r.body) { size += c.length; if (size <= MAX_BODY) parts.push(c); }
  if (size > MAX_BODY) throw new Refused(413, "Request is too large");
  let b: Record<string, unknown>;
  try { b = JSON.parse(await new Blob(parts as BlobPart[]).text()); } catch { throw new Refused(422, [{ field: "", problem: "json_invalid" }]); }
  if (!b || typeof b !== "object" || Array.isArray(b)) throw new Refused(422, [{ field: "", problem: "object_expected" }]);
  const out: Record<string, string> = {}, bad: { field: string; problem: string }[] = [];
  if (Object.keys(b).some((k) => !Object.hasOwn(fields, k))) bad.push({ field: "", problem: "extra_forbidden" });
  for (const [k, [rule, or]] of Object.entries(fields)) {
    if (!Object.hasOwn(b, k)) { if (or === undefined) bad.push({ field: k, problem: "missing" }); else out[k] = or; continue; }
    try { out[k] = rule(b[k]) as string; } catch { bad.push({ field: k, problem: "invalid" }); }
  }
  if (bad.length) throw new Refused(422, bad);
  return out;
}

// ---------- bot protection: a shared per-minute allowance for each sender ----------
/** The last address in the list is the one Neon's own gateway saw; earlier ones can be made up by the sender. It is hashed before it is counted. */
const sender = (r: Request) => r.headers.get("x-forwarded-for")?.split(",").pop()!.trim() || "unknown";
async function allow(r: Request, group: "a" | "r" | "o", cost: number, limit: number) {
  const key = `${group}:${await keyedHash("ip:" + sender(r))}`;
  const [{ wait }] = await as("scamshield_api", (q) => q`select scamshield.take(${key}, ${cost}, ${limit}) wait`);
  if (wait > 0) throw new Refused(429, "Too many requests", { "Retry-After": String(wait) });
}
const PER_MINUTE = () => Number(env("RATE_ANALYZE_PER_MINUTE", "40")) || 40;

// ---------- checks ----------
async function checkAll(kind: Kind, items: string[], language: string, home: string): Promise<Analysis[]> {
  const known = await gather(kind, items, home), out: Analysis[] = new Array(items.length);
  let next = 0;
  const work = async () => {
    for (let i = next++; i < items.length; i = next++) {
      const [second, age, read] = await Promise.all([check(kind, items[i], language, home), domainAge(kind, items[i]), big(kind, items[i])]);
      out[i] = fuse(analyze(kind, items[i], { ...known[i], ageDays: age }, home, read), second);
    }
  };
  await Promise.all(Array.from({ length: 5 }, work));
  return out;
}

async function status() {
  let db = "unavailable", scamai = env("SCAMAI_API_KEY") ? "failed" : "not_set_up";
  const n: Record<string, number> = {};
  let reports = 0;
  try {
    await as("scamshield_api", async (q) => {
      for (const x of await q`select source, count(*)::int n from scamshield.official_entries group by source`) n[x.source] = x.n;
      reports = (await q`select count(*)::int n from scamshield.reports`)[0].n;
    });
    scamai = await state();
    db = "ok";
  } catch { /* said in the answer */ }
  const manual = (id: string, name: string, note: string) => ({ id, name, access: "manual_only", status: "manual", records: 0, note });
  return {
    status: db === "ok" ? "ok" : "degraded", database: db, engine_version: ENGINE_VERSION, model_version: bigState() === "ready" ? BIG.name : M.version, mmbert: bigState(), rules_version: D.version, uptime_seconds: Math.floor((Date.now() - STARTED) / 1000), median_latency_ms: null, scamai, llm: "none",
    adapters: [
      ...LISTS.map((l) => ({ id: l.id, name: `${l.source} ${l.title}`, access: "open_data", status: n[l.source] ? "active" : "empty", records: n[l.source] ?? 0, note: "Official list, copy republished daily by OpenSanctions (CC BY-NC 4.0)" })),
      { id: "community", name: "User reports (anonymous, unverified)", access: "internal", status: reports ? "active" : "empty", records: reports, note: "" },
      manual("semak_mule", "PDRM Semak Mule", "No public API. Check at semakmule.rmp.gov.my"), manual("nsrc", "National Scam Response Centre", "Phone service only. Call 997"),
      manual("interpol", "INTERPOL", "Publishes advice, not a list of scam numbers or websites"), manual("cyber999", "Cyber999, CyberSecurity Malaysia", "Reports by form or email at mycert.org.my. No public API"),
    ],
    latest_app_version: APP_VERSION(), release_url: RELEASE_URL(),
  };
}

async function officialSearch(r: Request, u: URL) {
  const q = (u.searchParams.get("q") ?? "").replaceAll("\0", "").trim(), limit = Number(u.searchParams.get("limit") ?? 30);
  if (len(q) < 2 || len(q) > 100 || !Number.isInteger(limit) || limit < 1 || limit > 100) throw new Refused(422, [{ field: "q", problem: "invalid" }]);
  await allow(r, "o", 1, 60);
  const like = "%" + q.replace(/[\\%_]/g, "\\$&") + "%";
  return (await as("scamshield_api", (s) => s`select name, source, min(added_on) added_on, coalesce(array_agg(value order by value) filter (where kind = 'url'), '{}') sites
    from scamshield.official_entries where name ilike ${like} or value ilike ${like} group by name, source order by name limit ${limit}`)).map((x) => ({ ...x }));
}

export const handle = guarded(async (r) => {
  const u = new URL(r.url), path = u.pathname.replace(/\/+$/, "");
  if (r.method === "GET") {
    if (path === "/api/health") return json({ status: "ok" });
    if (path === "/api/v1/system/status") { warm(); await allow(r, "o", 1, 60).catch((e) => { if (e instanceof Refused) throw e; }); return json(await status()); }
    if (path === "/api/v1/guidance/emergency") return json(D.emergency);
    if (path === "/api/v1/official/search") return json(await officialSearch(r, u));
    if (path === "/api/v1/official") {
      await allow(r, "o", 1, 60);
      const rows = await as("scamshield_api", (q) => q`select source, count(distinct name)::int n, max(fetched_at) at from scamshield.official_entries group by source`);
      return json(LISTS.map((l) => { const x = rows.find((y) => y.source === l.source); return { id: l.id, source: l.source, title: l.title, page: l.page, names: x?.n ?? 0, last_sync: x?.at?.toISOString() ?? null, licence: "CC BY-NC 4.0, copy by OpenSanctions" }; }));
    }
  }
  if (r.method === "POST") {
    const kind = /^\/api\/v1\/analyze\/([a-z]+)$/.exec(path)?.[1];
    if (kind && KINDS.has(kind)) {
      const b = await readBody(r, { content: [text(1, 10_000)], language: [LANGUAGE, "en"], home: [REGION, "MY"] });
      await allow(r, "a", 1, PER_MINUTE());
      return json({ result: (await checkAll(kind as Kind, [b.content], b.language, b.home))[0] });
    }
    if (kind === "batch") {
      const b = await readBody(r, { kind: [match(/^(?:url|phone)$/)], items: [listOf(text(1, 2048), 20)], language: [LANGUAGE, "en"], home: [REGION, "MY"] });
      const items = [...new Set(b.items as unknown as string[])];
      await allow(r, "a", items.length, PER_MINUTE());
      const res = await checkAll(b.kind as Kind, items, b.language, b.home);
      return json({ items: items.map((content, i) => ({ content, result: res[i] })) });
    }
    if (path === "/api/v1/reports") {
      const b = await readBody(r, { install_id: [INSTALL], kind: [match(/^(?:message|url|phone)$/)], value: [text(1, 10_000)], category: [text(1, 40)], note: [text(0, 500), ""] });
      if (!Object.hasOwn(D.categories, b.category)) throw new Refused(422, "Unknown category");
      await allow(r, "r", 1, 8);
      const m = matchValues(b.kind as Kind, b.value), subject = m.number ? "phone:" + m.number : m.sites.length ? "url:" + m.sites[0] : "message:" + b.value.toLowerCase();
      const row = { reporter_hash: await keyedHash("install:" + b.install_id), kind: b.kind, value_hash: await keyedHash(subject), payload: await seal({ value: b.value, note: b.note }), category: b.category };
      const added = await as("scamshield_api", (q) => q`insert into scamshield.reports ${q(row)} on conflict (reporter_hash, kind, value_hash) do nothing`);
      return json({ message: added.count ? "Report saved as unverified" : "You already reported this" }, 201);
    }
    if (path === "/api/v1/reports/forget") {
      const b = await readBody(r, { install_id: [INSTALL] });
      await allow(r, "r", 1, 8);
      const me = await keyedHash("install:" + b.install_id);
      // The database itself limits this delete to the rows of the phone named here.
      const gone = await as("scamshield_api", async (q) => { await q`select set_config('scamshield.reporter', ${me}, true)`; return await q`delete from scamshield.reports where reporter_hash = ${me}`; });
      return json({ message: `Deleted ${gone.count}` });
    }
  }
  return json({ detail: "Not Found" }, 404);
});
