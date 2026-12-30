import type Stripe from "stripe";
import { endMonth, markEvent, seenEvent } from "@/lib/db";
import { mailMember, mailOwner } from "@/lib/mail";
import { endPlanPaidBy, idOf, intentOf, monthPaid, stripe, stripeReady, sync } from "@/lib/stripe";

/** A payment went back. It was for a single month, or for a plan that renews. Gives the customer whose plan has to be read again. */
async function takenBack(intent: string | null, once: string, newestOnly: boolean) {
  const m = intent ? await endMonth(intent) : null;
  if (m) { await mailMember(m.userId, "ended", once, null, m.plan); return null; }
  return endPlanPaidBy(intent, newestOnly);
}
/** Handles one event. Doing it twice changes nothing: the plan is read from Stripe again, and each email carries the event's number so that it is sent once. */
async function handle(e: Stripe.Event) {
  let customer: string | null = null;
  switch (e.type) {
    case "customer.subscription.created": case "customer.subscription.updated": case "customer.subscription.deleted":
    case "invoice.paid": case "invoice.payment_failed": case "invoice.upcoming":
      customer = idOf(e.data.object.customer); break;
    case "checkout.session.completed": case "checkout.session.async_payment_succeeded":
      if (e.data.object.mode === "payment") return void await monthPaid(e.data.object, new Date(e.created * 1000));
      customer = idOf(e.data.object.customer); break;
    case "charge.refunded":
      if (e.data.object.refunded) customer = await takenBack(await intentOf(e.data.object), e.id, true);   // part of a payment given back leaves the plan on
      break;
    case "charge.dispute.created": case "radar.early_fraud_warning.created":
      customer = await takenBack(await intentOf(e.data.object), e.id, false);
      await mailOwner(e.type === "charge.dispute.created" ? "dispute" : "fraud", e.id);
  }
  const s = customer ? await sync(customer) : null;
  if (!s) return;
  if (s.before !== s.now) return void await mailMember(s.userId, s.now === "free" ? "ended" : "started", e.id, null, s.now === "free" ? s.before : s.now, s.yearly);
  if (s.now === "free") return;
  // Nobody should be surprised by a payment for a whole year. Stripe says this some days before.
  if (e.type === "invoice.upcoming" && s.yearly && !s.ending) await mailMember(s.userId, "renewing", e.id, null, s.now);
  // A failed payment for moving up leaves the old plan as it was, so there is nothing to warn about.
  if (e.type === "invoice.payment_failed" && e.data.object.billing_reason !== "subscription_update") await mailMember(s.userId, "failed", e.id, null, s.now);
  const was = e.type === "customer.subscription.updated" ? e.data.previous_attributes ?? {} : {};
  if (s.ending && ("cancel_at_period_end" in was || "cancel_at" in was)) await mailMember(s.userId, "ending", e.id, null, s.now);
}

/** Stripe tells us here when a plan starts, changes or ends, and when a payment is refunded or disputed. Only messages signed by Stripe are believed. */
export async function POST(r: Request) {
  if (!stripeReady()) return new Response("Payments are off", { status: 503 });
  let e: Stripe.Event;
  try {
    e = stripe().webhooks.constructEvent(await r.text(), r.headers.get("stripe-signature") ?? "", process.env.STRIPE_WEBHOOK_SECRET!);
  } catch {
    return new Response("Bad signature", { status: 400 });
  }
  try {
    if (await seenEvent(e.id)) return new Response("Seen before");
    await handle(e);
    await markEvent(e.id);   // only once it is done, so that a try that broke off is tried again
    return new Response("OK");
  } catch (x) {
    console.error("Webhook failed:", e.type, (x as Error).name);
    return new Response("Try again", { status: 500 });
  }
}
