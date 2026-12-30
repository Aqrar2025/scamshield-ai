// The site's own payment code, with a stand-in for Stripe, Clerk and the database.
import assert from "node:assert/strict";
import { test, beforeEach } from "node:test";
import { build } from "esbuild";

const FAKE = {
  "server-only": "", "next/server": "export const NextResponse = Response;",
  "@clerk/nextjs/server": "export const auth = async () => ({ userId: globalThis.W.me }); export const clerkClient = async () => ({ users: { getUser: async () => ({ primaryEmailAddress: { emailAddress: 'a@example.com' } }), verifyPassword: async ({ password }) => { if (password !== globalThis.W.password) throw Object.assign(new Error('no'), { status: 422, errors: [{ code: 'incorrect_password' }] }); }, updateUser: async (u, x) => { if (x.username === 'taken') throw Object.assign(new Error('no'), { status: 422, errors: [{ code: 'form_identifier_exists' }] }); globalThis.W.changed.push(x); }, deleteUser: async (u) => { globalThis.W.gone.push(u); } } });",
  "@/lib/mail": "export const mailMember = async (u, what, once, to, plan, yearly) => { globalThis.W.mails.push(what + ':' + (plan ?? '') + (yearly ? ' yearly' : '')); }; export const mailOwner = async (what) => { globalThis.W.owner.push(what); };",
  "@/lib/phone": "export const whoIs = async () => globalThis.W.me && { userId: globalThis.W.me, name: 'Aina', email: 'a@example.com', username: 'aina', password: !!globalThis.W.password, google: false }; export const keyHash = () => 'hash';",
  "@/lib/db": `const W = () => globalThis.W; export const appPhones = async () => [{ since: "2026-12-28T00:00:00.000Z", this: true }]; export const appEndOthers = async () => { W().ended++; return 1; };
    export const member = async (u) => W().members[u] ??= { plan: "free", customer: null }; export const take = async (k) => W().take(k);
    export const setCustomer = async (u, c) => { W().members[u].customer = c; }; export const memberOf = async (c) => Object.keys(W().members).find((u) => W().members[u].customer === c) ?? null;
    export const setPlan = async (u, s) => { const b = W().members[u].plan; W().members[u] = { ...s, month: W().members[u].month }; return b; }; export const forget = async (u) => { delete W().members[u]; };
    export const addMonth = async (c, p, plan, at) => { const u = await memberOf(c); if (!u || W().months[p]) return null; W().months[p] = { u, plan }; W().members[u].month = { plan, until: new Date(+at + 30 * 864e5).toISOString() }; return u; };
    export const endMonth = async (p) => { const m = W().months[p]; if (!m) return null; delete W().months[p]; W().members[m.u].month = null; return { userId: m.u, plan: m.plan }; };
    export const seenEvent = async (id) => W().seen.has(id); export const markEvent = async (id) => { W().seen.add(id); };`,
  stripe: `const W = () => globalThis.W, no = () => { throw Object.assign(new Error("No such thing"), { code: "resource_missing" }); }, get = (t) => async (id) => structuredClone(W()[t][id] ?? no());
    async function* each(l) { yield* l; } const list = (f) => (p) => { const l = f(p); return Object.assign(Promise.resolve({ data: structuredClone(l) }), { [Symbol.asyncIterator]: () => each(l) }); };
    export default class { constructor(k) { if (!k) throw new Error("no key"); }
      customers = { retrieve: async (id) => ({ invoice_settings: { default_payment_method: null }, ...(await get("customers")(id)) }), update: async (id, p) => { Object.assign(W().customers[id], p); }, create: async (p, o) => { const id = "cus_" + o.idempotencyKey.replace(/[^a-z0-9]/gi, "").slice(-20); W().customers[id] = { id, ...p }; return { id }; } };
      prices = { list: async ({ lookup_keys: [k] }) => ({ data: [{ id: "price_" + k }] }), retrieve: async (id) => ({ id, lookup_key: id.slice(6) }) };
      subscriptions = { retrieve: get("subs"), list: list(({ customer, status }) => Object.values(W().subs).filter((s) => s.customer === customer && (status === "all" || (status ? s.status === status : s.status !== "canceled"))).reverse()), cancel: async (id) => { W().subs[id].status = "canceled"; },
        create: async (p) => { const id = "sub_" + (Object.keys(W().subs).length + 1); W().subs[id] = { id, customer: p.customer, status: "incomplete", cancel_at_period_end: false, cancel_at: null, schedule: null, asked: p, items: { data: [{ id: "si_1", price: { id: p.items[0].price, lookup_key: p.items[0].price.slice(6) }, current_period_end: 1801242346 }] }, latest_invoice: { confirmation_secret: { client_secret: "pi_1_secret_x" } } }; return structuredClone(W().subs[id]); },
        update: async (id, p) => { const s = W().subs[id]; if (s.schedule && ("cancel_at_period_end" in p || "cancel_at" in p)) throw new Error("managed by the schedule"); W().asked.push(p); if (p.items && W().bankAsks) return { ...structuredClone(s), pending_update: {}, latest_invoice: { confirmation_secret: { client_secret: "pi_up_secret_x" } } };
          if (p.items) s.items.data[0].price = { id: p.items[0].price, lookup_key: p.items[0].price.slice(6) }; if ("cancel_at_period_end" in p) s.cancel_at_period_end = p.cancel_at_period_end; if (p.cancel_at === "") s.cancel_at = null; if (p.default_payment_method) s.default_payment_method = p.default_payment_method; return { ...structuredClone(s), pending_update: null }; } };
      subscriptionSchedules = { create: async ({ from_subscription: f }) => { const s = W().subs[f], c = { id: "sub_sched_1", phases: [{ start_date: 1, end_date: 2, items: [{ price: s.items.data[0].price.id }] }] }; s.schedule = c; return structuredClone(c); },
        update: async (id, p) => { const s = Object.values(W().subs).find((x) => x.schedule?.id === id); Object.assign(s.schedule, p); }, release: async (id) => { Object.values(W().subs).find((x) => x.schedule?.id === id).schedule = null; } };
      setupIntents = { create: async (p) => { if (W().noCards) throw Object.assign(new Error("x"), { type: "StripePermissionError" }); W().setups.seti_12345678 = { id: "seti_12345678", status: "succeeded", payment_method: "pm_new", ...p }; return { client_secret: "seti_12345678_secret_x" }; }, retrieve: get("setups") };
      paymentMethods = { retrieve: async (id) => { if (W().noCards) throw Object.assign(new Error("x"), { type: "StripePermissionError" }); return { type: "card", card: { brand: "visa", last4: id === "pm_new" ? "5556" : "4242", exp_month: 3, exp_year: 2030 } }; } };
      checkout = { sessions: { list: list(({ customer }) => W().pages.filter((p) => p.customer === customer && p.status === "open")), expire: async (id) => { W().pages.find((p) => p.id === id).status = "expired"; }, create: async (p) => { const id = "cs_" + W().pages.length; W().pages.push({ id, status: "open", ...p }); return { id, client_secret: id + "_secret_x" }; }, retrieve: async (id) => structuredClone(W().pages.find((p) => p.id === id) ?? no()) } };
      billingPortal = { sessions: { create: async (p) => ({ url: "https://billing.stripe.com/" + p.customer }) } };
      charges = { retrieve: get("charges") }; invoices = { retrieve: get("invoices"), list: list(() => Object.values(W().invoices)), createPreview: async () => ({ amount_due: 1500 }) }; invoicePayments = { list: list(({ payment }) => W().paid[payment.payment_intent] ?? []) };
      webhooks = { constructEvent: (t, sig) => { if (sig !== "good") throw new Error("bad"); return JSON.parse(t); } }; }`,
};
const out = (await build({ stdin: { contents: `export { POST as buy, GET as canBuy } from "./app/api/checkout/route"; export { GET as back } from "./app/checkout/back/route"; export { POST as portal } from "./app/api/portal/route"; export { POST as hook } from "./app/api/stripe/webhook/route"; export { DELETE as remove } from "./app/api/account/route"; export { POST as plan } from "./app/api/app/plan/route"; export { GET as mine, POST as my } from "./app/api/app/account/route";`, resolveDir: process.cwd(), loader: "ts" }, bundle: true, format: "esm", platform: "node", write: false,
  plugins: [{ name: "fakes", setup(b) { b.onResolve({ filter: /.*/ }, (a) => { const p = a.path.startsWith("./") && "@/lib/" + a.path.slice(2) in FAKE ? "@/lib/" + a.path.slice(2) : a.path; return p in FAKE ? { path: p, namespace: "fake" } : p.startsWith("@/") ? b.resolve("./" + p.slice(2), { resolveDir: process.cwd(), kind: a.kind }) : undefined; }); b.onLoad({ filter: /.*/, namespace: "fake" }, (a) => ({ contents: FAKE[a.path] })); } }] })).outputFiles[0].text;
const site = await import("data:text/javascript;base64," + Buffer.from(out).toString("base64"));

const ME = "user_aaaaaaaaaaaa", sub = (id, plan, x = {}) => ({ id, customer: "cus_me", status: "active", cancel_at_period_end: false, cancel_at: null, latest_invoice: "in_" + id, items: { data: [{ price: { lookup_key: `scamshield_${plan}_monthly` }, current_period_end: 1801242346 }] }, ...x });
const ask = (b) => new Request("https://s.test/x", { method: "POST", headers: { "sec-fetch-site": "same-origin", "content-type": "application/json" }, body: JSON.stringify(b) });
const buy = async (plan, every) => { const r = await site.buy(ask({ plan, every })); return [r.status, await r.json()]; };
let n = 0;
const event = async (type, object, x = {}) => (await site.hook(new Request("https://s.test/h", { method: "POST", headers: { "stripe-signature": x.sig ?? "good" }, body: JSON.stringify({ id: x.id ?? "evt_" + ++n, type, data: { object, previous_attributes: x.was } }) }))).status;
/** A member with one working plan and one bill for it, as the sandbox showed it. */
const paying = (plan = "pro") => { W.members[ME] = { plan, customer: "cus_me" }; W.customers.cus_me = { id: "cus_me" }; W.subs.sub_1 = sub("sub_1", plan); W.paid.pi_1 = [{ invoice: "in_sub_1" }]; W.invoices.in_sub_1 = { id: "in_sub_1", parent: { subscription_details: { subscription: "sub_1" } } }; };
beforeEach(() => { globalThis.W = { me: ME, take: () => true, members: {}, customers: {}, subs: {}, pages: [], charges: {}, invoices: {}, paid: {}, months: {}, mails: [], owner: [], gone: [], seen: new Set(), asked: [], setups: {}, changed: [], ended: 0, password: "the old password" }; Object.assign(process.env, { STRIPE_SECRET_KEY: "rk_test_x", STRIPE_WEBHOOK_SECRET: "x", STRIPE_TESTERS: "user_zzzzzzzzzzzz, " + ME, SITE_URL: "https://s.test" }); });

test("test keys only sell to the testers, live keys to everyone once the list of testers is gone", async () => {
  const may = async () => (await (await site.canBuy()).json()).open; assert.equal(await may(), true);
  assert.equal((await buy("pro"))[0], 200);
  W.me = "user_bbbbbbbbbbbb"; assert.equal(await may(), false); assert.equal((await buy("pro"))[0], 503);
  process.env.STRIPE_TESTERS = ""; W.me = ME; assert.equal((await buy("pro"))[0], 503);
  process.env.STRIPE_SECRET_KEY = "rk_live_x"; assert.equal((await buy("pro"))[0], 200);
  process.env.STRIPE_TESTERS = ME; assert.equal((await buy("pro"))[0], 200); W.me = "user_bbbbbbbbbbbb"; assert.equal(await may(), false); assert.equal((await buy("pro"))[0], 503);
  process.env.STRIPE_TESTERS = ""; assert.equal((await buy("pro"))[0], 200); W.me = ME;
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
test("one month, paid once, as with GrabPay", async () => {
  const [st, a] = await buy("plus", "once"); assert.equal(st, 200); assert.equal(a.client_secret, "cs_0_secret_x"); const p = W.pages[0], customer = p.customer;
  assert.equal(p.mode, "payment"); assert.equal(p.line_items[0].price, "price_scamshield_plus_once"); assert.equal(p.payment_method_types, undefined); assert.equal(p.subscription_data, undefined); assert.deepEqual(p.payment_intent_data.metadata, { month: "plus" }); assert.equal(p.payment_intent_data.receipt_email, "a@example.com"); assert.equal(p.return_url, "https://s.test/checkout/back?s={CHECKOUT_SESSION_ID}");
  const back = async (id) => (await site.back(new Request("https://s.test/checkout/back?s=" + id))).headers.get("location"); p.id = "cs_test_1234567890";
  assert.equal(await back(p.id), "https://s.test/checkout?plan=plus&once=1&again=1", "gave up at Grab"); assert.equal(W.members[ME].month, undefined);
  const paid = { id: p.id, mode: "payment", status: "complete", payment_status: "paid", payment_intent: "pi_month", customer, metadata: { month: "plus" } };
  assert.equal(await event("checkout.session.completed", { ...paid, payment_status: "unpaid" }), 200); assert.equal(W.members[ME].month, undefined, "nothing before the money");
  Object.assign(p, paid); assert.equal(await back(p.id), "https://s.test/account?paid=1"); assert.equal(await event("checkout.session.completed", paid), 200); assert.equal(await back(p.id), "https://s.test/account?paid=1");
  assert.equal(W.members[ME].month.plan, "plus"); assert.deepEqual(W.mails, ["month:plus"]); assert.equal(Object.keys(W.months).length, 1);
  assert.equal((await buy("plus"))[0], 409, "a renewing plan would overlap"); assert.equal((await buy("pro", "once"))[0], 409); assert.equal((await buy("plus", "once"))[0], 200, "another month may be added");
  W.members[ME].month.until = new Date(Date.now() + 55 * 864e5).toISOString(); assert.equal((await buy("plus", "once"))[0], 409, "but not many");
  assert.equal(await event("charge.refunded", { payment_intent: "pi_month", refunded: false }), 200); assert.ok(W.members[ME].month); assert.equal(await event("charge.refunded", { payment_intent: "pi_month", refunded: true }), 200); assert.equal(W.members[ME].month, null); assert.deepEqual(W.mails, ["month:plus", "ended:plus"]);
  W.me = "user_bbbbbbbbbbbb"; W.members[W.me] = { plan: "free", customer: "cus_other" }; assert.equal(await back(p.id), "https://s.test/account", "someone else's payment"); W.me = null; assert.equal(await back(p.id), "https://s.test/account");
});
test("a plan that renews cannot be doubled with a month", async () => { paying("plus"); assert.equal((await buy("plus", "once"))[0], 409); assert.equal((await buy("pro", "once"))[0], 409); });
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

// The same things on the app's own screens.
const app = (go) => async (b) => { const r = await go(new Request("https://s.test/x", { method: "POST", headers: { "x-scamshield-app": "3.5.0", "content-type": "application/json" }, body: JSON.stringify(b) })); return [r.status, await r.json()]; };
const plan = app((r) => site.plan(r)), my = app((r) => site.my(r)), mine = async () => (await site.mine(new Request("https://s.test/x"))).json();
test("the app buys with Stripe's own form, and a try that is left leaves nothing to pay", async () => {
  W.me = null; assert.equal((await plan({ do: "buy", plan: "plus" }))[0], 401); W.me = ME; process.env.STRIPE_PUBLISHABLE_KEY = "pk_test_x";
  const [s, a] = await plan({ do: "buy", plan: "plus" }); assert.equal(s, 200); assert.deepEqual([a.secret, a.kind, a.key, a.test], ["pi_1_secret_x", "payment", "pk_test_x", true]);
  const made = W.subs.sub_1; assert.equal(made.asked.payment_behavior, "default_incomplete"); assert.equal(made.asked.payment_settings.payment_method_types, undefined); assert.equal(W.members[ME].plan, "free");
  assert.equal((await plan({ do: "stop" }))[0], 200); assert.equal(made.status, "canceled");
  await plan({ do: "buy", plan: "plus" }); await plan({ do: "buy", plan: "pro" }); assert.deepEqual(Object.values(W.subs).map((x) => x.status), ["canceled", "canceled", "incomplete"]);
  await buy("plus"); assert.equal(W.subs.sub_3.status, "canceled", "the website closes it too");
  await plan({ do: "buy", plan: "pro" }); assert.equal(W.pages[0].status, "expired"); W.subs.sub_4.status = "active"; assert.deepEqual((await plan({ do: "done" }))[1], { ok: true, plan: "pro" }); assert.deepEqual(W.mails, ["started:pro"]);
  assert.equal(await event("customer.subscription.updated", { customer: W.members[ME].customer }), 200); assert.deepEqual(W.mails, ["started:pro"], "one email, not two"); assert.equal((await plan({ do: "buy", plan: "pro" }))[0], 409);
  W.members[ME].blocked = true; W.subs.sub_4.status = "canceled"; assert.equal((await plan({ do: "buy", plan: "plus" }))[0], 403);
});
test("moving up charges the difference, moving down waits for the month to end", async () => {
  paying("plus"); W.subs.sub_1.items.data[0].id = "si_1"; W.subs.sub_1.items.data[0].price.id = "price_scamshield_plus_monthly"; W.members[ME].paid = "plus"; W.subs.sub_1.default_payment_method = "pm_old";
  assert.deepEqual((await plan({ do: "price", plan: "pro" }))[1], { ok: true, sen: 1500 }); assert.equal((await plan({ do: "price", plan: "plus" }))[0], 400);
  W.bankAsks = true; const [, ask1] = await plan({ do: "change", plan: "pro" }); assert.equal(ask1.secret, "pi_up_secret_x"); assert.equal(W.members[ME].plan, "plus", "not before it is paid"); W.bankAsks = false;
  assert.deepEqual((await plan({ do: "change", plan: "pro" }))[1], { ok: true }); assert.equal(W.members[ME].plan, "pro"); const up = W.asked.at(-1); assert.deepEqual([up.proration_behavior, up.payment_behavior], ["always_invoice", "pending_if_incomplete"]);
  W.members[ME].paid = "pro"; assert.equal((await plan({ do: "change", plan: "plus" }))[0], 200); assert.equal(W.members[ME].plan, "pro"); let p = (await mine()).plan; assert.equal(p.next, "plus"); assert.deepEqual(p.card, { brand: "visa", last4: "4242", until: "03/30" });
  assert.deepEqual(W.subs.sub_1.schedule.phases.map((x) => x.items[0].price), ["price_scamshield_pro_monthly", "price_scamshield_plus_monthly"]);
  W.members[ME].paid = "pro"; assert.equal((await plan({ do: "keep" }))[0], 200); assert.equal(W.subs.sub_1.schedule, null);
  await plan({ do: "change", plan: "plus" }); assert.equal((await plan({ do: "cancel" }))[0], 200); assert.equal(W.subs.sub_1.schedule, null); assert.equal(W.subs.sub_1.cancel_at_period_end, true); await plan({ do: "keep" }); assert.equal(W.subs.sub_1.cancel_at_period_end, false);
  W.subs.sub_1.status = "past_due"; assert.equal((await plan({ do: "change", plan: "plus" }))[0], 409); assert.equal((await plan({ do: "nonsense" }))[0], 400);
});
test("a year: buying it, being told before it renews, and changing to and from it", async () => {
  assert.equal((await buy("pro", "year"))[0], 200); const page = W.pages[0], customer = page.customer; assert.equal(page.mode, "subscription"); assert.equal(page.line_items[0].price, "price_scamshield_pro_yearly"); assert.equal((await buy("plus", "nonsense"))[0], 200); assert.equal(W.pages.at(-1).line_items[0].price, "price_scamshield_plus_monthly");
  const price = (plan, every) => ({ id: `price_scamshield_${plan}_${every}`, lookup_key: `scamshield_${plan}_${every}` }), s = (W.subs.sub_1 = sub("sub_1", "pro", { customer })), now = () => s.items.data[0].price.lookup_key; s.items.data[0].price = price("pro", "yearly"); s.items.data[0].id = "si_1";
  await event("customer.subscription.created", { customer }); assert.equal(W.members[ME].plan, "pro"); assert.equal(W.members[ME].yearly, true); assert.deepEqual(W.mails, ["started:pro yearly"]);
  await event("invoice.upcoming", { customer }); assert.equal(W.mails.at(-1), "renewing:pro"); s.cancel_at_period_end = true; await event("invoice.upcoming", { customer }); assert.equal(W.mails.length, 2, "not to someone who has cancelled"); s.cancel_at_period_end = false;
  W.members[ME].paid = "pro"; let p = (await mine()).plan; assert.equal(p.yearly, true); assert.deepEqual(p.prices_year, { plus: "RM149", pro: "RM299" });
  // An app that does not know about years: down to Plus stays yearly, and waits.
  assert.equal((await plan({ do: "change", plan: "plus" }))[0], 200); W.members[ME].paid = "pro"; p = (await mine()).plan; assert.deepEqual([p.next, p.next_yearly, now()], ["plus", true, "scamshield_pro_yearly"]); assert.equal(s.schedule.phases[1].duration.interval, "year"); await plan({ do: "keep" });
  assert.equal((await plan({ do: "change", plan: "pro", every: "month" }))[0], 200); W.members[ME].paid = "pro"; p = (await mine()).plan; assert.deepEqual([p.next, p.next_yearly, now()], ["pro", false, "scamshield_pro_yearly"]); assert.equal(s.schedule.phases[1].duration.interval, "month"); await plan({ do: "keep" });
  assert.equal((await plan({ do: "change", plan: "pro", every: "year" }))[0], 409);
  s.items.data[0].price = price("plus", "monthly"); assert.equal((await plan({ do: "price", plan: "plus", every: "year" }))[0], 200); assert.equal((await plan({ do: "price", plan: "plus", every: "month" }))[0], 400); assert.equal((await plan({ do: "change", plan: "plus", every: "year" }))[0], 200); assert.equal(now(), "scamshield_plus_yearly", "a longer time starts at once"); assert.equal(s.schedule, null);
  s.items.data[0].price = price("pro", "monthly"); await event("invoice.paid", { customer }); W.mails = []; await event("invoice.upcoming", { customer }); assert.deepEqual(W.mails, [], "a month is not announced");
  assert.equal((await plan({ do: "change", plan: "plus", every: "year" }))[0], 200); assert.equal(now(), "scamshield_pro_monthly", "a smaller plan waits, also when it is longer");
});
test("a new card is only used once Stripe has saved it, and only for its owner", async () => {
  paying("plus"); W.members[ME].paid = "plus"; W.subs.sub_1.schedule = { id: "sub_sched_1", phases: [] };
  const [, a] = await plan({ do: "card" }); assert.deepEqual([a.kind, a.secret], ["setup", "seti_12345678_secret_x"]);
  W.setups.seti_12345678.customer = "cus_other"; assert.equal((await plan({ do: "card_done", id: "seti_12345678" }))[0], 409); W.setups.seti_12345678.customer = "cus_me"; W.setups.seti_12345678.status = "requires_payment_method"; assert.equal((await plan({ do: "card_done", id: "seti_12345678" }))[0], 409);
  W.setups.seti_12345678.status = "succeeded"; assert.equal((await plan({ do: "card_done", id: "seti_12345678" }))[0], 200); assert.equal(W.subs.sub_1.default_payment_method, "pm_new"); assert.equal(W.subs.sub_1.schedule.default_settings.default_payment_method, "pm_new"); assert.equal((await plan({ do: "card_done", id: "../x" }))[0], 409);
  W.noCards = true; W.members[ME].paid = "plus"; assert.equal((await plan({ do: "card" }))[0], 503); assert.equal((await mine()).plan.card, null, "the page still opens when the key may not read cards");
});
test("username, password, phones and deleting from the app", async () => {
  assert.equal((await my({ do: "username", username: "a b" }))[0], 422); assert.equal((await my({ do: "username", username: "taken" }))[0], 409); assert.equal((await my({ do: "username", username: "aina_2" }))[0], 200); assert.deepEqual(W.changed, [{ username: "aina_2" }]);
  assert.equal((await my({ do: "password", now: "wrong", next: "three random words" }))[0], 403); assert.equal((await my({ do: "password", now: "the old password", next: "short" }))[0], 400); assert.equal(W.changed.length, 1);
  assert.equal((await my({ do: "password", now: "the old password", next: "three random words" }))[0], 200); assert.deepEqual(W.changed[1], { password: "three random words", signOutOfOtherSessions: true }); assert.equal(W.ended, 1);
  W.password = ""; assert.equal((await my({ do: "password", now: "x", next: "three random words" }))[0], 409); W.take = () => false; W.password = "p"; assert.equal((await my({ do: "password", now: "p", next: "three random words" }))[0], 429);
  assert.equal((await my({ do: "phones" }))[0], 200); assert.equal(W.ended, 2); assert.equal((await my({ do: "delete" }))[0], 400); paying(); assert.equal((await my({ do: "delete", confirm: "delete" }))[0], 200); assert.deepEqual(W.gone, [ME]); assert.equal(W.subs.sub_1.status, "canceled");
  W.me = null; assert.equal((await my({ do: "delete", confirm: "delete" }))[0], 401);
});
