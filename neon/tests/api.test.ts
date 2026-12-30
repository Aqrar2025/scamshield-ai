// The whole server against a real Postgres. scam.ai, the domain registry, the list copy and Google are stand-ins on this machine.
import { createServer } from "node:http";
import { test } from "node:test";
import postgres from "postgres";

const T = "http://localhost:8099", seen: { path: string; body: string; headers: Headers }[] = [];
let reply = 200;
const rsa = await crypto.subtle.generateKey({ name: "RSASSA-PKCS1-v1_5", modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: "SHA-256" }, true, ["sign", "verify"]);
const pem = `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...new Uint8Array(await crypto.subtle.exportKey("pkcs8", rsa.privateKey))))}\n-----END PRIVATE KEY-----\n`;
const line = (caption: string, website: string[], phone: string[] = []) => JSON.stringify({ caption, properties: { website, phone, createdAt: ["2026-01-02"] } });
const standIn = async (r: Request): Promise<Response> => {
  const path = new URL(r.url).pathname, body = await r.text();
  seen.push({ path, body, headers: r.headers });
  if (path === "/scamai") {
    if (reply !== 200) return new Response("{}", { status: reply });
    const bad = body.includes("quiet-shop");
    return Response.json({ status: "done", verdict: bad ? "LIKELY_SCAM" : "NO_SCAM_SIGNS", score: bad ? .91 : .05, summary: "x", visited_page: bad, reasons: bad ? [{ text: "Copies a login form.", source: { name: "Stand-in" } }] : [] });
  }
  if (path.startsWith("/rdap/")) return Response.json({ events: [{ eventAction: "registration", eventDate: new Date(Date.now() - 5 * 86_400_000).toISOString() }] });
  if (path === "/copy/my_consumer_alert_list") return new Response([line("Fake Fund", ["https://fake-fund.example.com/x", "https://t.me/fakefund", "https://facebook.com"], ["+60 12-345 6789"]), "not json", line("Only A Name", [])].join("\n"));
  if (path === "/copy/my_investor_alert_list") return new Response("");
  if (path === "/token") return Response.json({ access_token: "tok" });
  if (path === "/fcm/p1/messages:send") return new Response("{}", { status: reply });
  return new Response("", { status: 404 });
};
await new Promise<void>((ready) => createServer(async (q, a) => {
  const parts: Buffer[] = []; for await (const c of q) parts.push(c as Buffer);
  const x = await standIn(new Request("http://localhost" + q.url, { method: q.method, headers: q.headers as Record<string, string>, body: parts.length ? Buffer.concat(parts) : undefined }));
  a.writeHead(x.status, Object.fromEntries(x.headers)); a.end(Buffer.from(await x.arrayBuffer()));
}).listen(8099, ready));
const E: Record<string, string> = { DATA_KEY: btoa("k".repeat(32)), DAILY_KEY: "daily-secret", SCAMAI_URL: T + "/scamai", RDAP_URL: T + "/rdap/", BNM_URL: T + "/none", COPY_URL: T + "/copy/{}", FCM_URL: T + "/fcm/", MMBERT: "off", RATE_ANALYZE_PER_MINUTE: "100000" };
for (const [k, v] of Object.entries(E)) process.env[k] = (v);
const { handle } = await import("../functions/api/handler.ts");
const daily = (await import("../functions/daily/handler.ts")).handle;
const { unseal } = await import("../functions/_shared/server.ts");
const { mask } = await import("../functions/_shared/scamai.ts");
const db = postgres(process.env.DATABASE_URL!, { max: 2 });

let ip = 0;
const ok = (c: unknown, m = "check failed") => { if (!c) throw new Error(m); };
const call = (path: string, body?: unknown, h: Record<string, string> = {}) => handle(new Request("http://x/api" + path, { method: body === undefined ? "GET" : "POST", body: body === undefined ? undefined : typeof body === "string" ? body : JSON.stringify(body), headers: { "x-forwarded-for": `6.6.6.6, 10.0.${ip >> 8}.${ip++ & 255}`, ...h } }));
// deno-lint-ignore no-explicit-any
const res = async (path: string, body?: unknown): Promise<any> => (await call(path, body)).json();
const job = (j: string, key = "daily-secret") => daily(new Request("http://x/daily/" + j, { method: "POST", headers: { "x-daily-key": key } }));
const phone = (n: number) => "install-number-000000" + n;
const t = (name: string, fn: () => Promise<void>) => test(name, fn);

t("answers a check in the shape the app reads", async () => {
  const r = (await res("/v1/analyze/message", { content: "Tahniah! Anda memenangi RM8,888. Bayar RM250 duit proses di http://shopee-hadiah.top/tuntut", language: "ms" })).result;
  ok(r.score === 100 && r.level === "critical" && r.highlights.length > 0 && r.contributions.rules > 0, JSON.stringify(r).slice(0, 200));
  ok(r.details.scamai === "not_set_up");
  for (const k of ["type", "score", "level", "category", "confidence", "basis", "indicators", "highlights", "contributions", "actions", "details", "engine_version", "model_version", "analyzed_at"]) ok(k in r, k);
});
t("bad input is refused and never repeated back", async () => {
  for (const b of [{ content: "" }, { content: "  " }, { content: "x".repeat(10_001) }, {}, { content: 5 }, { content: "OTP 123456 private", extra: 1 }, { content: "a", home: "my" }, { content: "a", language: "fr" }, [], "nope", "null", { content: "a", __proto__x: 1 }]) {
    const r = await call("/v1/analyze/message", b), s = await r.text();
    ok(r.status === 422 && !s.includes("123456"), r.status + s);
  }
  const r = await call("/v1/reports", { install_id: "short", kind: "message", value: "my-private-text", category: "job" });
  ok(r.status === 422 && !(await r.text()).includes("my-private-text"));
  ok((await call("/v1/analyze/batch", { kind: "url", items: Array(21).fill("a.com") })).status === 422 && (await call("/v1/analyze/batch", { kind: "message", items: ["a"] })).status === 422);
});
t("oversized, injected and strange requests do no harm", async () => {
  ok((await call("/v1/analyze/message", "x".repeat(70_000))).status === 413);
  const chunks = new ReadableStream({ start(c) { for (let i = 0; i < 4; i++) c.enqueue(new Uint8Array(30_000).fill(65)); c.close(); } });
  ok((await handle(new Request("http://x/api/v1/analyze/message", { method: "POST", body: chunks, duplex: "half" } as RequestInit))).status === 413);
  // Whatever the answer, the whole request is read: leftovers would block the next visitor's request on the same connection.
  for (const [to, url, status] of [[handle, "http://x/api/v1/analyze/message", 413], [handle, "http://x/api/v1/nothing-here", 404], [daily, "http://x/tidy", 404]] as const) {
    let sent = 0;
    const big = new ReadableStream({ pull(c) { if (sent++ < 200) c.enqueue(new Uint8Array(30_000)); else c.close(); } });
    ok((await to(new Request(url, { method: "POST", body: big, duplex: "half" } as RequestInit))).status === status && sent === 201, `${url} read ${sent} of 201 parts`);
  }
  for (const s of ["'; DROP TABLE scamshield.reports; --", "<script>alert(1)</script>", "\0\0abc", "🙂".repeat(500), "a".repeat(9_999), "(".repeat(5000), "http://x.com'); delete from scamshield.reports;--"]) for (const k of ["message", "url", "phone", "qr"]) ok((await call("/v1/analyze/" + k, { content: s })).status === 200, k + s.slice(0, 20));
  ok((await db`select count(*) from scamshield.reports`).length === 1);
  for (const p of ["/v1/analyze/constructor", "/v1/analyze/__proto__", "/v1/auth/login", "/../daily/tidy", "/v1/analyze/explain"]) ok((await call(p, {})).status === 404, p);
});
t("the address being checked is never opened, only its registry entry", async () => {
  seen.length = 0;
  const r = (await res("/v1/analyze/url", { content: "http://evil-site.example.org/login" })).result;
  await call("/v1/analyze/message", { content: "go to http://evil-site.example.org/login" });
  ok(seen.map((x) => x.path).join() === "/rdap/example.org" && r.indicators.some((i: { id: string }) => i.id === "new_domain"), seen.map((x) => x.path).join());
});
t("the daily job loads official lists, needs its key, and keeps the old copy when a list is empty", async () => {
  for (const k of ["", "wrong", "daily-secret2"]) ok((await job("bnm_fca", k)).status === 404);
  ok((await daily(new Request("http://x/tidy", { method: "POST", headers: { "x-neon-trigger-invocation-id": "inv1" } }))).status === 200 && (await daily(new Request("http://x/tidy", { headers: { "x-neon-trigger-invocation-id": "inv1" } }))).status === 404);
  const r = await (await job("bnm_fca")).json();
  ok(r.entries === 4, JSON.stringify(r));   // site, Telegram page, phone, name; plain facebook.com is never listed
  await db`insert into scamshield.official_entries (kind, value, name, source) values ('url', 'old.example', 'Old', 'Securities Commission Malaysia')`;
  ok((await job("sc_ial")).status === 503 && (await db`select 1 from scamshield.official_entries where value = 'old.example'`).length === 1);
  const u = (await res("/v1/analyze/url", { content: "https://www.fake-fund.example.com/" })).result;
  ok(u.basis === "confirmed" && u.indicators[0].why.en.includes("Bank Negara"), JSON.stringify(u.indicators[0]));
  const p = (await res("/v1/analyze/phone", { content: "012-345 6789" })).result;
  ok(p.basis === "confirmed" && p.score >= 90 && p.indicators[0].id === "confirmed_match");
  ok((await res("/v1/analyze/url", { content: "https://t.me/fakefund" })).result.basis === "confirmed" && (await res("/v1/analyze/url", { content: "https://t.me/other" })).result.basis === "model");
  const s = await res("/v1/official/search?q=fake"); ok(s.length === 1 && s[0].name === "Fake Fund" && s[0].sites.length === 2, JSON.stringify(s));
  ok((await res("/v1/official/search?q=%25%25")).length === 0 && (await call("/v1/official/search?q=a")).status === 422);
  const l = await res("/v1/official"); ok(l[0].names === 2 && l[0].last_sync, JSON.stringify(l));
});
t("a report shows only after three phones, stays encrypted, and each phone can only delete its own", async () => {
  const b = (n: number) => ({ install_id: phone(n), kind: "url", value: "https://bad-shop.example.net/pay", category: "phishing", note: "secret-note" });
  for (const n of [1, 2]) ok((await call("/v1/reports", b(n))).status === 201);
  ok((await res("/v1/reports", b(1))).message === "You already reported this");
  const seenBy = async () => (await res("/v1/analyze/url", { content: "bad-shop.example.net" })).result.indicators.some((i: { id: string }) => i.id === "community_report");
  ok(!await seenBy()); await call("/v1/reports", b(3)); ok(await seenBy());
  const rows = await db`select * from scamshield.reports`;
  ok(rows.length === 3 && !JSON.stringify(rows).match(/bad-shop|secret-note|install-number/) && rows.every((r) => r.status === "unverified"));
  ok(JSON.stringify(await unseal(rows[0].payload)).includes("secret-note"));
  ok((await call("/v1/reports", { ...b(4), status: "rejected" })).status === 422 && (await call("/v1/reports", { ...b(4), category: "constructor" })).status === 422);
  ok((await res("/v1/reports/forget", { install_id: phone(9) })).message === "Deleted 0" && (await res("/v1/reports/forget", { install_id: phone(1) })).message === "Deleted 1");
  ok((await db`select 1 from scamshield.reports`).length === 2 && !await seenBy());
});
t("checks leave no trace in the database", async () => {
  const size = async () => JSON.stringify(await db`select (select count(*) from scamshield.reports) a, (select count(*) from scamshield.official_entries) b, (select count(*) from scamshield.announcements) c`);
  const before = await size();
  await call("/v1/analyze/message", { content: "giraffe-marker OTP 482913" });
  ok(before === await size() && !JSON.stringify(await db`select * from scamshield.rate`).includes("10.0."));
  const tables = (await db`select table_name from information_schema.tables where table_schema = 'scamshield' order by 1`).map((x) => x.table_name).join();
  ok(tables === "announcements,daily_use,official_entries,rate,reports", tables);
});
t("each sender has a limit, also when requests arrive together", async () => {
  process.env["RATE_ANALYZE_PER_MINUTE"] = ("40");
  let fake = 0;
  const me = () => ({ "x-forwarded-for": `9.9.9.${fake++}, 203.0.113.7` });   // a made-up address in front changes nothing
  while (new Date().getSeconds() > 50) await new Promise((r) => setTimeout(r, 500));
  const codes = (await Promise.all(Array.from({ length: 60 }, () => call("/v1/analyze/phone", { content: "997" }, me())))).map((r) => [r.status, r.headers.get("retry-after")]);
  ok(codes.filter(([s]) => s === 200).length === 40 && codes.filter(([s, a]) => s === 429 && Number(a) > 0).length === 20, JSON.stringify(codes.map((c) => c[0])));
  ok((await call("/v1/analyze/batch", { kind: "phone", items: Array.from({ length: 20 }, (_, i) => "01234567" + (10 + i)) }, me())).status === 429 && (await call("/v1/analyze/phone", { content: "997" })).status === 200);
  process.env["RATE_ANALYZE_PER_MINUTE"] = ("100000");
});
t("scam.ai can raise a score, is told nothing private, and its failures are said plainly", async () => {
  process.env["SCAMAI_API_KEY"] = ("stand-in"); seen.length = 0;
  const b = await res("/v1/analyze/batch", { kind: "url", items: ["https://quiet-shop.example.org/login", "https://www.maybank2u.com.my"] });
  ok(b.items[0].result.score === 91 && b.items[0].result.level === "critical" && b.items[0].result.details.scamai === "LIKELY_SCAM" && b.items[1].result.score < 25, JSON.stringify(b).slice(0, 300));
  const s = seen.find((x) => x.path === "/scamai")!; ok(s.headers.get("x-check-keep") === "no" && s.headers.get("x-api-key") === "stand-in" && Object.keys(JSON.parse(s.body)).sort().join() === "language,region,urls", s.body);
  seen.length = 0; await call("/v1/analyze/message", { content: "TAC 482913 kad 4111 1111 1111 1111 IC 900101-14-5678 akaun 1234567890 lihat http://a.com/?email=me@x.com" });
  const sent = seen.find((x) => x.path === "/scamai")!.body; ok(!/482913|4111|5678|1234567890|me@x/.test(sent), sent);
  seen.length = 0; await call("/v1/analyze/qr", { content: "WIFI:S:Home;P:hunter2;;" }); ok(!seen.length);
  reply = 500; ok((await res("/v1/analyze/url", { content: "https://one.example.org" })).result.details.scamai === "failed");
  process.env["SCAMAI_DAILY_LIMIT"] = ("1"); ok((await res("/v1/analyze/url", { content: "https://two.example.org" })).result.details.scamai === "limit" && (await res("/v1/system/status")).scamai === "limit"); delete process.env["SCAMAI_DAILY_LIMIT"];
  reply = 402; ok((await res("/v1/analyze/url", { content: "https://three.example.org" })).result.details.scamai === "no_credit"); reply = 200;
  delete process.env["SCAMAI_API_KEY"];
  ok(mask("call 60123456789 or 0123456789") === "call 60123456789 or 0123456789");
});
t("the update notice goes out once, and again only if sending failed", async () => {
  const say = async () => (await (await job("tidy")).json()).update_notice;
  ok((await say()).startsWith("off"));
  process.env["LATEST_APP_VERSION"] = ("77"); process.env["FCM_SERVICE_ACCOUNT_B64"] = (btoa(JSON.stringify({ project_id: "p1", client_email: "a@b", private_key: pem, token_uri: T + "/token" })));
  reply = 500; const f = await say(); ok(f.startsWith("not sent") && !f.includes("KEY"), f); reply = 200; seen.length = 0;
  ok((await Promise.all([say(), say(), say()])).filter((x) => x === "announced version 77").length === 1);
  const m = seen.filter((x) => x.path.startsWith("/fcm")); ok(m.length === 1 && m[0].headers.get("authorization") === "Bearer tok" && JSON.parse(m[0].body).message.data.version_code === "77");
  const [h, p, s] = new URLSearchParams(seen.find((x) => x.path === "/token")!.body).get("assertion")!.split(".");
  const raw = Uint8Array.from(atob(s.replaceAll("-", "+").replaceAll("_", "/")), (c) => c.charCodeAt(0));
  ok(await crypto.subtle.verify("RSASSA-PKCS1-v1_5", rsa.publicKey, raw, new TextEncoder().encode(h + "." + p)), "signature");
  ok((await res("/v1/system/status")).latest_app_version === 77);
});
t("old reports expire", async () => {
  await db`update scamshield.reports set created_at = now() - interval '366 days' where reporter_hash = (select reporter_hash from scamshield.reports limit 1)`;
  ok((await (await job("tidy")).json()).reports_expired === 1 && (await db`select 1 from scamshield.reports`).length === 1);
});
t("the database itself blocks tampering, whatever the server's code does", async () => {
  const tries: [string, string][] = [
    ["scamshield_api", "update scamshield.reports set status = 'rejected'"], ["scamshield_api", "select payload from scamshield.reports"],
    ["scamshield_api", "insert into scamshield.reports (reporter_hash, kind, value_hash, payload, category, status) values (repeat('a',64), 'url', repeat('b',64), repeat('c',30), 'job', 'rejected')"],
    ["scamshield_api", "insert into scamshield.official_entries (kind, value, name, source) values ('url', 'x.com', 'x', 'x')"], ["scamshield_api", "delete from scamshield.official_entries"], ["scamshield_api", "select * from scamshield.rate"], ["scamshield_api", "update scamshield.daily_use set used = 0"], ["scamshield_api", "drop table scamshield.reports"],
    ["scamshield_daily", "select reporter_hash from scamshield.reports"], ["scamshield_daily", "select key from scamshield.rate"], ["scamshield_daily", "update scamshield.reports set status = 'rejected'"],
    ...["stranger"].flatMap((r): [string, string][] => ["official_entries", "reports", "announcements", "rate", "daily_use"].map((x) => [r, `select * from scamshield.${x}`])), ["stranger", "select scamshield.take('a:x', 1, 1)"], ["stranger", "select scamshield.reserve_paid(5)"],
  ];
  for (const [role, q] of tries) {
    let blocked = false;
    try { await db.begin(async (s) => { await s.unsafe("set local role " + role); await s.unsafe(q); }); } catch (e) { blocked = (e as { code: string }).code === "42501"; }
    ok(blocked, `${role} was able to: ${q}`);
  }
  const n = await db.begin(async (s) => { await s.unsafe("set local role scamshield_api"); return (await s`delete from scamshield.reports`).count; });
  ok(n === 0, "deleted reports without naming a phone");
  ok((await db`select relname from pg_class where relnamespace = 'scamshield'::regnamespace and relkind = 'r' and not relrowsecurity`).length === 0);
});
t("a broken database is said plainly", async () => {
  await db`alter table scamshield.official_entries rename to gone`;
  const r = await call("/v1/analyze/url", { content: "https://example.com" }), s = await res("/v1/system/status");
  await db`alter table scamshield.gone rename to official_entries`;
  ok(r.status === 503 && s.status === "degraded" && s.database === "unavailable", r.status + JSON.stringify(s).slice(0, 100));
});
