// The site's own payment code, with a stand-in for Stripe, Clerk and the database.
import assert from "node:assert/strict";
import { test, beforeEach } from "node:test";
import { build } from "esbuild";

const FAKE = {
  "server-only": "", "next/server": "export const NextResponse = Response;",
  "@clerk/nextjs/server": "export const auth = async () => ({ userId: globalThis.W.me }); export const clerkClient = async () => ({ users: { getUser: async () => ({ primaryEmailAddress: { emailAddress: 'a@example.com' } }), deleteUser: async (u) => { globalThis.W.gone.push(u); } } });",
  "@/lib/mail": "export const mailMember = async (u, what, once, to, plan) => { globalThis.W.mails.push(what + ':' + (plan ?? '')); }; export const mailOwner = async (what) => { globalThis.W.owner.push(what); };",
  "@/lib/db": `const W = () => globalThis.W;
    export const member = async (u) => W().members[u] ??= { plan: "free", customer: null }; export const take = async (k) => W().take(k);
    export const setCustomer = async (u, c) => { W().members[u].customer = c; }; export const memberOf = async (c) => Object.keys(W().members).find((u) => W().members[u].customer === c) ?? null;
    export const setPlan = async (u, s) => { const b = W().members[u].plan; W().members[u] = { ...s }; return b; }; export const forget = async (u) => { delete W().members[u]; };
    export const seenEvent = async (id) => W().seen.has(id); export const markEvent = async (id) => { W().seen.add(id); };`,
  stripe: `const W = () => globalThis.W, no = () => { throw Object.assign(new Error("No such thing"), { code: "resource_missing" }); }, get = (t) => async (id) => structuredClone(W()[t][id] ?? no());
    async function* each(l) { yield* l; } const list = (f) => (p) => { const l = f(p); return Object.assign(Promise.resolve({ data: structuredClone(l) }), { [Symbol.asyncIterator]: () => each(l) }); };
    export default class { constructor(k) { if (!k) throw new Error("no key"); }
      customers = { retrieve: get("customers"), create: async (p, o) => { const id = "cus_" + o.idempotencyKey.replace(/[^a-z0-9]/gi, "").slice(-20); W().customers[id] = { id, ...p }; return { id }; } };
      prices = { list: async ({ lookup_keys: [k] }) => ({ data: [{ id: "price_" + k }] }) };
      subscriptions = { retrieve: get("subs"), list: list(({ customer, status }) => Object.values(W().subs).filter((s) => s.customer === customer && (status === "all" || s.status !== "canceled")).reverse()), cancel: async (id) => { W().subs[id].status = "canceled"; } };
      checkout = { sessions: { list: list(({ customer }) => W().pages.filter((p) => p.customer === customer && p.status === "open")), expire: async (id) => { W().pages.find((p) => p.id === id).status = "expired"; }, create: async (p) => { const id = "cs_" + W().pages.length; W().pages.push({ id, status: "open", ...p }); return { id, client_secret: id + "_secret_x" }; } } };
      billingPortal = { sessions: { create: async (p) => ({ url: "https://billing.stripe.com/" + p.customer }) } };
      charges = { retrieve: get("charges") }; invoices = { retrieve: get("invoices") }; invoicePayments = { list: list(({ payment }) => W().paid[payment.payment_intent] ?? []) };
      webhooks = { constructEvent: (t, sig) => { if (sig !== "good") throw new Error("bad"); return JSON.parse(t); } }; }`,
};
const out = (await build({ stdin: { contents: `export { POST as buy, GET as canBuy } from "./app/api/checkout/route"; export { POST as portal } from "./app/api/portal/route"; export { POST as hook } from "./app/api/stripe/webhook/route"; export { DELETE as remove } from "./app/api/account/route";`, resolveDir: process.cwd(), loader: "ts" }, bundle: true, format: "esm", platform: "node", write: false,
  plugins: [{ name: "fakes", setup(b) { b.onResolve({ filter: /.*/ }, (a) => { const p = a.path === "./db" ? "@/lib/db" : a.path; return p in FAKE ? { path: p, namespace: "fake" } : p.startsWith("@/") ? b.resolve("./" + p.slice(2), { resolveDir: process.cwd(), kind: a.kind }) : undefined; }); b.onLoad({ filter: /.*/, namespace: "fake" }, (a) => ({ contents: FAKE[a.path] })); } }] })).outputFiles[0].text;
const site = await import("data:text/javascript;base64," + Buffer.from(out).toString("base64"));

const ME = "user_aaaaaaaaaaaa", sub = (id, plan, x = {}) => ({ id, customer: "cus_me", status: "active", cancel_at_period_end: false, cancel_at: null, latest_invoice: "in_" + id, items: { data: [{ price: { lookup_key: `scamshield_${plan}_monthly` }, current_period_end: 1801242346 }] }, ...x });
const ask = (b) => new Request("https://s.test/x", { method: "POST", headers: { "sec-fetch-site": "same-origin", "content-type": "application/json" }, body: JSON.stringify(b) });
const buy = async (plan) => { const r = await site.buy(ask({ plan })); return [r.status, await r.json()]; };
let n = 0;
const event = async (type, object, x = {}) => (await site.hook(new Request("https://s.test/h", { method: "POST", headers: { "stripe-signature": x.sig ?? "good" }, body: JSON.stringify({ id: x.id ?? "evt_" + ++n, type, data: { object, previous_attributes: x.was } }) }))).status;
/** A member with one working plan and one bill for it, as the sandbox showed it. */
const paying = (plan = "pro") => { W.members[ME] = { plan, customer: "cus_me" }; W.customers.cus_me = { id: "cus_me" }; W.subs.sub_1 = sub("sub_1", plan); W.paid.pi_1 = [{ invoice: "in_sub_1" }]; W.invoices.in_sub_1 = { id: "in_sub_1", parent: { subscription_details: { subscription: "sub_1" } } }; };
beforeEach(() => { globalThis.W = { me: ME, take: () => true, members: {}, customers: {}, subs: {}, pages: [], charges: {}, invoices: {}, paid: {}, mails: [], owner: [], gone: [], seen: new Set() }; Object.assign(process.env, { STRIPE_SECRET_KEY: "rk_test_x", STRIPE_WEBHOOK_SECRET: "x", STRIPE_TESTERS: "user_zzzzzzzzzzzz, " + ME, SITE_URL: "https://s.test" }); });

test("test keys only sell to the testers, live keys to everyone", async () => {
  const may = async () => (await (await site.canBuy()).json()).open; assert.equal(await may(), true);
  assert.equal((await buy("pro"))[0], 200);
  W.me = "user_bbbbbbbbbbbb"; assert.equal(await may(), false); assert.equal((await buy("pro"))[0], 503);
  process.env.STRIPE_TESTERS = ""; W.me = ME; assert.equal((await buy("pro"))[0], 503);
  process.env.STRIPE_SECRET_KEY = "rk_live_x"; assert.equal((await buy("pro"))[0], 200);
  process.env.STRIPE_WEBHOOK_SECRET = ""; assert.equal((await buy("pro"))[0], 503); assert.equal(await event("invoice.paid", { customer: "cus_me" }), 503);
});
test("buying, from the page to the plan", async () => {
  const [s, a] = await buy("plus"); assert.equal(s, 200); assert.equal(a.client_secret, "cs_0_secret_x");
  const page = W.pages[0], customer = W.members[ME].customer; assert.equal(page.line_items[0].price, "price_scamshield_plus_monthly"); assert.equal(page.payment_method_types, undefined); assert.equal(page.ui_mode, "form"); assert.equal(page.return_url, "https://s.test/account?paid=1"); for (const k of ["success_url", "cancel_url", "origin_context"]) assert.equal(page[k], undefined, k + " is refused with this form"); assert.equal(W.members[ME].plan, "free");
  W.subs.sub_1 = sub("sub_1", "plus", { customer });
  assert.equal(await event("checkout.session.completed", { customer }), 200); assert.equal(await event("customer.subscription.created", { customer }), 200); assert.equal(await event("invoice.paid", { customer }), 200);
  assert.equal(W.members[ME].plan, "plus"); assert.deepEqual(W.mails, ["started:plus"]);
  assert.equal((await buy("plus"))[0], 409); assert.equal((await buy("pro"))[0], 409); assert.equal(W.pages.length, 1);
});
test("two tabs cannot start two plans", async () => {
  await buy("plus"); await buy("pro"); assert.deepEqual(W.pages.map((p) => p.status), ["expired", "open"]); assert.equal(Object.keys(W.customers).length, 1);
  // Paid, but Stripe's message has not arrived yet.
  W.subs.sub_1 = sub("sub_1", "pro", { customer: W.members[ME].customer }); assert.equal((await buy("plus"))[0], 409); assert.equal(W.members[ME].plan, "pro");
});
test("an unpaid plan must be settled, not bought again", async () => { paying(); W.subs.sub_1.status = "unpaid"; assert.equal((await buy("pro"))[0], 409); assert.equal(W.members[ME].plan, "free"); });
test("a full refund of the newest payment ends the plan", async () => {
  paying(); assert.equal(await event("charge.refunded", { payment_intent: "pi_1", refunded: true }), 200);
  assert.equal(W.subs.sub_1.status, "canceled"); assert.equal(W.members[ME].plan, "free"); assert.deepEqual(W.mails, ["ended:pro"]);
});
test("a partial refund, or one for an old month, does not", async () => {
  paying(); await event("charge.refunded", { payment_intent: "pi_1", refunded: false }); assert.equal(W.members[ME].plan, "pro");
  W.subs.sub_1.latest_invoice = "in_newer"; await event("charge.refunded", { payment_intent: "pi_1", refunded: true }); assert.equal(W.members[ME].plan, "pro"); assert.deepEqual(W.mails, []);
});
test("a dispute or a fraud warning ends the plan and tells the owner", async () => {
  paying(); W.subs.sub_1.latest_invoice = "in_newer"; W.charges.ch_1 = { payment_intent: "pi_1" };
  assert.equal(await event("charge.dispute.created", { payment_intent: null, charge: "ch_1" }), 200); assert.equal(W.members[ME].plan, "free"); assert.deepEqual(W.owner, ["dispute"]);
  paying(); await event("radar.early_fraud_warning.created", { payment_intent: "pi_1", charge: "ch_1" }); assert.equal(W.members[ME].plan, "free"); assert.deepEqual(W.owner, ["dispute", "fraud"]);
});
test("late news about an old plan cannot end the new one", async () => {
  paying("plus"); W.subs.sub_1.status = "canceled"; W.subs.sub_2 = sub("sub_2", "pro"); await event("customer.subscription.created", { customer: "cus_me" }); assert.equal(W.members[ME].plan, "pro");
  await event("customer.subscription.deleted", { customer: "cus_me", id: "sub_1" }); assert.equal(W.members[ME].plan, "pro"); assert.deepEqual(W.mails, ["started:pro"]);
});
test("the same event twice, a false one, and one that broke off", async () => {
  paying(); assert.equal(await event("invoice.payment_failed", { customer: "cus_me" }, { id: "evt_x" }), 200); assert.equal(await event("invoice.payment_failed", { customer: "cus_me" }, { id: "evt_x" }), 200); assert.deepEqual(W.mails, ["failed:pro"]);
  assert.equal(await event("customer.subscription.deleted", { customer: "cus_me" }, { sig: "bad" }), 400);
  const subs = W.subs; W.subs = null; const err = console.error; console.error = () => {}; assert.equal(await event("invoice.paid", { customer: "cus_me" }, { id: "evt_y" }), 500); console.error = err; assert.ok(!W.seen.has("evt_y")); W.subs = subs; assert.equal(await event("invoice.paid", { customer: "cus_me" }, { id: "evt_y" }), 200);
});
test("cancelling keeps the plan until the month ends", async () => {
  paying(); W.subs.sub_1.cancel_at = 1801242346; await event("customer.subscription.updated", { customer: "cus_me" }, { was: { cancel_at: null } });
  assert.equal(W.members[ME].plan, "pro"); assert.equal(W.members[ME].endsAtPeriod, true); assert.deepEqual(W.mails, ["ending:pro"]);
});
test("a customer from test mode is replaced once the live keys are in use", async () => {
  W.members[ME] = { plan: "pro", customer: "cus_old", subscription: "sub_old" }; process.env.STRIPE_SECRET_KEY = "rk_live_x";
  assert.equal((await buy("plus"))[0], 200); assert.notEqual(W.members[ME].customer, "cus_old"); assert.equal(W.members[ME].plan, "free");
});
test("deleting an account stops every charge, and later news does not bring it back", async () => {
  paying(); W.subs.sub_2 = sub("sub_2", "plus", { status: "unpaid" }); W.pages.push({ id: "cs_0", customer: "cus_me", status: "open" });
  const r = await site.remove(new Request("https://s.test/a", { method: "DELETE", headers: { "sec-fetch-site": "same-origin", "content-type": "application/json" }, body: '{"confirm":"delete"}' }));
  assert.equal(r.status, 200); assert.ok(Object.values(W.subs).every((s) => s.status === "canceled")); assert.equal(W.pages[0].status, "expired"); assert.deepEqual(W.gone, [ME]);
  assert.equal(await event("customer.subscription.deleted", { customer: "cus_me" }), 200); assert.deepEqual(W.members, {}); assert.deepEqual(W.mails, ["deleted:"]);
});
