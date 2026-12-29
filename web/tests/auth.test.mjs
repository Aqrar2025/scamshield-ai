import assert from "node:assert/strict";
import test from "node:test";
import { build } from "esbuild";

const out = await build({ entryPoints: ["lib/auth.ts"], bundle: true, format: "esm", write: false });
const { EMAIL, ERR, explain, goal, NAME } = await import("data:text/javascript;base64," + Buffer.from(out.outputFiles[0].text).toString("base64"));
const here = "https://shield.example";

test("after signing in, only pages of this site are opened", () => {
  assert.equal(goal("?redirect_url=" + encodeURIComponent(here + "/connect?c=abc&l=ms"), here), "/connect?c=abc&l=ms");
  assert.equal(goal("?redirect_url=/plans", here), "/plans");
  for (const u of ["", "?redirect_url=https://evil.example/x", "?redirect_url=//evil.example", "?redirect_url=/\\evil.example", "?redirect_url=javascript:alert(1)", "?redirect_url=https://shield.example.evil.example", "?redirect_url=/sign-in", "?redirect_url=http://["]) assert.equal(goal(u, here), "/account", u);
});
test("Clerk's reasons become our words, in both languages", () => {
  const e = (code, paramName, status = 422) => explain({ status, errors: [{ code, meta: { paramName } }] });
  assert.equal(e("form_identifier_not_found"), "none"); assert.equal(e("form_password_incorrect"), "wrong"); assert.equal(e("form_identifier_exists", "username"), "nameTaken"); assert.equal(e("form_identifier_exists", "email_address"), "emailTaken");
  assert.equal(e("form_password_pwned"), "leaked"); assert.equal(e("form_password_length_too_short"), "short"); assert.equal(e("x", "", 429), "wait"); assert.equal(e("x", "", 503), "offline"); assert.equal(e("something_new"), "other"); assert.equal(explain(new Error("x")), "other");
  for (const [k, v] of Object.entries(ERR)) assert.ok(v.en && v.ms, k);
});
test("the form's own checks", () => { assert.ok(EMAIL.test("aina@example.com") && !EMAIL.test("aina")); assert.ok(NAME.test("aina_1") && !NAME.test("a b") && !NAME.test("abc")); });
