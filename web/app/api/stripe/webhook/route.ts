import { firstTime, undoEvent } from "@/lib/db";
import { mailMember } from "@/lib/mail";
import { paymentsOn, stripe, sync } from "@/lib/stripe";

/** Stripe tells us here when a plan starts, changes or ends. Only messages signed by Stripe are believed. */
export async function POST(r: Request) {
  if (!paymentsOn()) return new Response("Payments are off", { status: 503 });
  let e;
  try {
    e = stripe().webhooks.constructEvent(await r.text(), r.headers.get("stripe-signature") ?? "", process.env.STRIPE_WEBHOOK_SECRET!);
  } catch {
    return new Response("Bad signature", { status: 400 });
  }
  if (!(await firstTime(e.id))) return new Response("Seen before");
  try {
    if (e.type === "customer.subscription.created" || e.type === "customer.subscription.updated" || e.type === "customer.subscription.deleted") {
      const s = await sync(e.data.object.id);
      if (s && s.before !== s.now) await mailMember(s.userId, s.now === "free" ? "ended" : "started", e.id, null, s.now === "free" ? s.before : s.now);
      else if (s && s.now !== "free" && s.ending && e.type === "customer.subscription.updated" && ("cancel_at_period_end" in (e.data.previous_attributes ?? {}) || "cancel_at" in (e.data.previous_attributes ?? {}))) await mailMember(s.userId, "ending", e.id, null, s.now);
    } else if (e.type === "invoice.payment_failed") {
      const of = e.data.object.parent?.subscription_details?.subscription, s = of ? await sync(typeof of === "string" ? of : of.id) : null;
      if (s && s.now !== "free") await mailMember(s.userId, "failed", e.id, null, s.now);
    }
    return new Response("OK");
  } catch (x) {
    console.error("Webhook failed:", e.type, (x as Error).name);
    await undoEvent(e.id).catch(() => {});   // so that Stripe's next try is not ignored
    return new Response("Try again", { status: 500 });
  }
}
