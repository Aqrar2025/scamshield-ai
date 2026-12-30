import "server-only";
import Stripe from "stripe";
import { addMonth, memberOf, setPlan } from "./db";
import { mailMember } from "./mail";
import { type Every, isPaid, isYearly, type Paid, type Plan, PRICE_KEY, which } from "./plans";

export { isTest, paymentsOn, stripeReady } from "./on";
let client: Stripe | undefined;
export const stripe = () => (client ??= new Stripe(process.env.STRIPE_SECRET_KEY!, { maxNetworkRetries: 2, timeout: 20_000 }));
type Ref = string | { id: string } | null | undefined;
export const idOf = (v: Ref) => (typeof v === "string" ? v : v?.id ?? null);
/** Not in this Stripe account, for example a customer from test mode once the live keys are in use. */
const missing = (e: unknown) => (e as { code?: string }).code === "resource_missing";
const GOOD = ["active", "trialing", "past_due"], OVER = ["canceled", "incomplete", "incomplete_expired"];

export async function priceId(plan: Paid, every: Every = "month"): Promise<string> {
  const p = await stripe().prices.list({ lookup_keys: [PRICE_KEY[every][plan]], active: true, limit: 1 });
  if (!p.data[0]) throw new Error(`The ${plan} price does not exist in Stripe yet`);
  return p.data[0].id;
}

const planOf = (s: Stripe.Subscription) => (GOOD.includes(s.status) ? which(s.items.data[0]?.price.lookup_key) : null);
/** What Stripe says about this customer now. A plan that works counts before one that has ended, so late news about an old plan cannot end a new one. */
async function look(customer: string) {
  let all: Stripe.Subscription[];
  try {
    const c = await stripe().customers.retrieve(customer);
    if (c.deleted) throw { code: "resource_missing" };
    all = (await stripe().subscriptions.list({ customer, status: "all", limit: 100 })).data;
  } catch (e) { if (missing(e)) return { customer: null, plan: "free" as Plan, status: "none", subscription: null, paidUntil: null, endsAtPeriod: false, yearly: false, open: false }; throw e; }
  const s = all.find((x) => planOf(x) === "pro") ?? all.find((x) => planOf(x)) ?? all.find((x) => !OVER.includes(x.status)) ?? all[0], end = s?.items.data[0]?.current_period_end;
  return { customer, plan: ((s && planOf(s)) ?? "free") as Plan, status: s?.status ?? "none", subscription: s?.id ?? null, paidUntil: end ? new Date(end * 1000) : null, endsAtPeriod: !!s && (s.cancel_at_period_end || !!s.cancel_at), yearly: !!s && isYearly(s.items.data[0]?.price.lookup_key), open: all.some((x) => !OVER.includes(x.status)) };
}
export type Synced = { userId: string; before: Plan; now: Plan; ending: boolean; yearly: boolean; open: boolean; customer: string | null };
/** Copies what Stripe says now, not what an event said, so late or repeated events cannot bring back an old state. Null when no member has this customer, such as after an account is deleted. */
export async function sync(customer: string): Promise<Synced | null> {
  const userId = await memberOf(customer);
  if (!userId) return null;
  let now = await look(customer);
  const before = await setPlan(userId, now);
  // Two events can arrive together. If Stripe changed while this one was being saved, save once more.
  const again = await look(customer);
  if (JSON.stringify(again) !== JSON.stringify(now)) await setPlan(userId, (now = again));
  return { userId, before, now: now.plan, ending: now.endsAtPeriod, yearly: now.yearly, open: now.open, customer: now.customer };
}

/** The same, for when the website or the app asks. Whoever saves a change also sends the email about it, so there is only one. */
export async function syncAndTell(customer: string): Promise<Synced | null> {
  const s = await sync(customer);
  if (s && s.before !== s.now) await mailMember(s.userId, s.now === "free" ? "ended" : "started", undefined, null, s.now === "free" ? s.before : s.now, s.yearly);
  return s;
}

/** Puts a month that was paid once on the account. Stripe's message and the person's own way back from GrabPay both come here, and whoever is first sends the email. */
export async function monthPaid(s: Stripe.Checkout.Session, at = new Date()): Promise<boolean> {
  const plan = s.metadata?.month, payment = idOf(s.payment_intent), customer = idOf(s.customer);
  if (s.mode !== "payment" || s.payment_status !== "paid" || !isPaid(plan) || !payment || !customer) return false;
  const userId = await addMonth(customer, payment, plan, at);
  if (userId) await mailMember(userId, "month", payment, null, plan);
  return true;
}

/** Closes payments that were started and not finished, on the website or in the app, so that two of them cannot start two plans. */
export async function closeOpen(customer: string) {
  for await (const s of stripe().checkout.sessions.list({ customer, status: "open", limit: 100 })) await stripe().checkout.sessions.expire(s.id).catch((e) => { if (!missing(e) && (e as { type?: string }).type !== "StripeInvalidRequestError") throw e; });
  for await (const s of stripe().subscriptions.list({ customer, status: "incomplete", limit: 100 })) await stripe().subscriptions.cancel(s.id).catch((e) => { if (!missing(e)) throw e; });
}
/** Before an account is deleted: nothing may charge this person again. */
export async function endAll(customer: string) {
  try {
    await closeOpen(customer);
    for await (const s of stripe().subscriptions.list({ customer, limit: 100 })) await stripe().subscriptions.cancel(s.id);
  } catch (e) { if (!missing(e)) throw e; }
}
/** The payment behind a charge, a dispute or a warning. */
export const intentOf = async (p: { payment_intent?: Ref; charge?: Ref }) => idOf(p.payment_intent) ?? (p.charge ? idOf((await stripe().charges.retrieve(idOf(p.charge)!)).payment_intent) : null);
/** Ends the plan that a payment was for. A refund only ends it when it was for the newest bill, so giving back an old month changes nothing. */
export async function endPlanPaidBy(intent: string | null, newestOnly: boolean): Promise<string | null> {
  let customer: string | null = null;
  if (intent) for await (const p of stripe().invoicePayments.list({ payment: { type: "payment_intent", payment_intent: intent }, status: "paid" })) {
    const bill = await stripe().invoices.retrieve(idOf(p.invoice)!), of = idOf(bill.parent?.subscription_details?.subscription);
    if (!of) continue;
    const s = await stripe().subscriptions.retrieve(of), who = idOf(s.customer)!;
    if (!(await memberOf(who)) || (newestOnly && idOf(s.latest_invoice) !== bill.id)) continue;
    if (s.status !== "canceled" && s.status !== "incomplete_expired") await stripe().subscriptions.cancel(s.id);
    customer = who;
  }
  return customer;
}
