// The website's copy of the engine must agree with the phone and the server on every shared case, and with itself on what it was given.
import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { test } from "node:test";
import { cannotCheck, check, kindOf } from "../generated/check.mjs";

test("recognises what was pasted", () => {
  for (const [t, k] of [["0123456789", "phone"], ["+60 12-345 6789", "phone"], ["shopee-hadiah.top/tuntut", "url"], ["https://a.com/?q=1", "url"], ["hi@a.com", "message"], ["Hello there", "message"], ["Pay at http://a.top", "message"]]) assert.equal(kindOf(t), k, t);
});
test("says so when it cannot check something, instead of giving a low score", () => {
  for (const [t, k] of [["0x52908400098527886E0F7030069857D2E4169EE7", "wallet"], ["TJRabPrwbZy45sbavfcjinPJC18kjpRTv8", "wallet"], ["bc1qar0srrr7xfkvy5l643lydnw9re59gtzzwf5mdq", "wallet"], ["aina@example.com", "email"], ["0123456789", null], ["shopee-hadiah.top/tuntut", null], ["Hello there", null], ["https://a.com/x@b.com", null]]) assert.equal(cannotCheck(t), k, t);
});
test("scores the shared cases the same", async () => {
  const cases = JSON.parse(readFileSync(new URL("../../shared/parity.json", import.meta.url), "utf8"));
  let n = 0;
  for (const kind of ["message", "url", "phone"]) for (const c of cases[kind]) {
    if ((c.home ?? "MY") !== "MY" || c.in !== c.in.trim() || kindOf(c.in) !== kind) continue;
    const { result } = await check(c.in);
    assert.equal(result.score, c.score, c.in); assert.equal(result.level, c.level, c.in); n++;
  }
  assert.ok(n > 200, `only ${n} cases compared`);
});
test("marks only words that are really there, and hides nothing it was unsure of", async () => {
  const v = await check("Tahniah! Anda memenangi RM8,888. Bayar RM250 sekarang.");
  for (const h of v.result.highlights) assert.ok(h.start >= 0 && h.end <= v.content.length && h.end > h.start);
  assert.ok(!v.result.actions.includes(undefined) && v.level.en && v.level.ms);
});
test("no secret is in what visitors download", () => {
  const dir = new URL("../.next/static", import.meta.url);
  if (!existsSync(dir)) return;
  for (const f of readdirSync(dir, { recursive: true }).filter((x) => String(x).endsWith(".js"))) assert.doesNotMatch(readFileSync(new URL(`../.next/static/${f}`, import.meta.url), "utf8"), /(?:sk|rk)_(?:test|live)_\w{8}|whsec_\w{8}|\bre_\w{16}|postgres(?:ql)?:\/\/\w+:/, String(f));
});
