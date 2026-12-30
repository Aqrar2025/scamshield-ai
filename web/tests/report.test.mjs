import assert from "node:assert/strict";
import test from "node:test";
import { build } from "esbuild";

const load = async (f) => import("data:text/javascript;base64," + Buffer.from((await build({ entryPoints: [f], bundle: true, format: "esm", write: false })).outputFiles[0].text).toString("base64"));
const { can, isYearly, OPINIONS, PRICE, PRICE_KEY, PRICE_YEAR, SHARE, which } = await load("lib/plans.ts"), { csv, MONTH, summarise } = await load("lib/report.ts");
const c = (id, at, level = "high", score = 66, x = {}) => ({ id, source: "app", kind: "message", level, score, category: level === "low" ? "none" : "phishing", at, ...x });

test("the three plans", () => {
  assert.deepEqual(PRICE, { free: "RM0", plus: "RM14.90", pro: "RM29.90" }); assert.deepEqual(OPINIONS, { free: 3, plus: 100, pro: 300 });
  assert.equal(which(PRICE_KEY.month.pro), "pro"); assert.equal(which(PRICE_KEY.year.plus), "plus"); assert.equal(which(PRICE_KEY.once.plus), null, "one month is not a plan that renews"); assert.ok(isYearly(PRICE_KEY.year.pro) && !isYearly(PRICE_KEY.month.pro) && !isYearly(null));
  for (const p of ["plus", "pro"]) assert.equal(Math.round(100 * (12 * Number(PRICE[p].slice(2)) - Number(PRICE_YEAR[p].slice(2)))), Math.round(200 * Number(PRICE[p].slice(2))), "two months free, as the page says"); assert.equal(which("something_else"), null); assert.equal(which(undefined), null); assert.ok(SHARE.free < SHARE.plus && SHARE.plus < SHARE.pro);
  assert.deepEqual(can("free", true), { days: 7, detailed: false, reports: false }); assert.deepEqual(can("plus", true), { days: 365, detailed: true, reports: false }); assert.deepEqual(can("pro", true), { days: 365, detailed: true, reports: true });
  for (const p of ["free", "plus", "pro"]) assert.deepEqual(can(p, false), { days: 365, detailed: true, reports: true }, "a trial for all until sales start");
});
test("a report adds up, and its days are Malaysian days", () => {
  const checks = [c("1", "2026-12-28T16:30:00Z"), c("2", "2026-12-29T15:59:00Z", "critical", 100, { source: "web" }), c("3", "2026-12-01T01:00:00Z", "low", 4, { kind: "qr" })];
  const r = summarise("2026-12", { checks, before: { n: 4, risky: 1 }, opinions: { asked: 2, answered: 1 }, months: ["2026-12", "2026-11"] });
  assert.equal(r.total, 3); assert.equal(r.risky, 2); assert.deepEqual(r.busiest, { day: "2026-12-29", n: 2 }); assert.equal(r.highest, 100); assert.equal(r.weeks.reduce((t, w) => t + w.n, 0), 3); assert.deepEqual(r.weeks.at(-1), { from: 29, to: 31, n: 2, risky: 2 });
  assert.equal(r.kinds.reduce((t, k) => t + k.n, 0), 3); assert.deepEqual(r.types.map((t) => [t.id, t.n, t.highest]), [["phishing", 2, 100]]); assert.deepEqual([r.app, r.web], [2, 1]);
  const feb = summarise("2027-02", { checks: [], before: { n: 0, risky: 0 }, opinions: { asked: 0, answered: 0 }, months: [] }); assert.equal(feb.weeks.length, 4); assert.equal(feb.weeks.at(-1).to, 28); assert.equal(feb.busiest, null);
  assert.ok(MONTH.test("2026-12") && !MONTH.test("2026-13") && !MONTH.test("2026-1"));
});
test("the spreadsheet file", () => {
  const t = csv([c("1", "2026-12-28T16:30:00Z")], { phishing: { en: "Phishing link" } }).split("\r\n"); assert.equal(t[0], '\uFEFF"Date","Time (Malaysia)","Where","What","Risk level","Score out of 100","Scam type"'); assert.equal(t[1], '"2026-12-29","00:30","App","Message","high","66","Phishing link"');
});
