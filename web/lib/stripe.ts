import "server-only";
import Stripe from "stripe";
import { setPlan } from "./db";
import { type Paid, type Plan, PRICE_KEY, which } from "./plans";

export { paymentsOn } from "./on";
export const isTest = () => /^(?:sk|rk)_test_/.test(process.env.STRIPE_SECRET_KEY ?? "");
let client: Stripe | undefined;
export const stripe = () => (client ??= new Stripe(process.env.STRIPE_SECRET_KEY!));

export async function priceId(plan: Paid): Promise<string> {
  const p = await stripe().prices.list({ lookup_keys: [PRICE_KEY[plan]], active: true, limit: 1 });
  if (!p.data[0]) throw new Error(`The ${plan} price does not exist in Stripe yet`);
  return p.data[0].id;
}
/** Copies what Stripe says now, not what an event said, so late or repeated events cannot bring back an old state. */
export async function sync(subscription: string): Promise<{ userId: string; before: Plan; now: Plan; ending: boolean } | null> {
  const s = await stripe().subscriptions.retrieve(subscription), userId = s.metadata.user_id;
  if (!userId) return null;
  const item = s.items.data[0], bought = which(item?.price.lookup_key), good = ["active", "trialing", "past_due"].includes(s.status);
  const ending = s.cancel_at_period_end || !!s.cancel_at;
  const now: Plan = good && bought ? bought : "free";
  const before = await setPlan(userId, { plan: now, status: s.status, customer: typeof s.customer === "string" ? s.customer : s.customer.id, subscription: s.id, paidUntil: item?.current_period_end ? new Date(item.current_period_end * 1000) : null, endsAtPeriod: ending });
  return { userId, before, now, ending };
}
