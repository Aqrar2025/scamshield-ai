import { auth, clerkClient } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { member, setCustomer, take } from "@/lib/db";
import { body, NOT_OURS, say, SIGN_IN } from "@/lib/http";
import { isPaid, NAME } from "@/lib/plans";
import { paymentsOn, priceId, stripe } from "@/lib/stripe";

/** Opens Stripe's own payment page. Card details never reach this site. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  const plan = (await body(r))?.plan;
  if (!isPaid(plan)) return say(400, ...NOT_OURS);
  if (!paymentsOn()) return say(503, "Payments are not open yet.", "Pembayaran belum dibuka.");
  if (!(await take("c", userId, 10, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  try {
    const m = await member(userId), site = process.env.SITE_URL!;
    if (m.plan === plan) return say(409, `You already have ${NAME[plan]}.`, `Anda sudah ada ${NAME[plan]}.`);
    // A second subscription would charge twice. Stripe's own page switches the one there is.
    if (m.plan !== "free") return say(409, "Change your plan on your account page.", "Tukar pelan anda di halaman akaun.");
    let customer = m.customer;
    if (!customer) {
      const email = (await (await clerkClient()).users.getUser(userId)).primaryEmailAddress?.emailAddress;
      customer = (await stripe().customers.create({ email, metadata: { user_id: userId } }, { idempotencyKey: `customer-${userId}` })).id;
      await setCustomer(userId, customer);
    }
    const s = await stripe().checkout.sessions.create({ mode: "subscription", customer, line_items: [{ price: await priceId(plan), quantity: 1 }], client_reference_id: userId, subscription_data: { metadata: { user_id: userId } }, success_url: `${site}/account?paid=1`, cancel_url: `${site}/plans` });
    return NextResponse.json({ url: s.url });
  } catch (e) {
    console.error("Checkout failed:", (e as Error).name);
    return say(502, "Stripe did not answer. You have not been charged.", "Stripe tidak menjawab. Anda tidak dicaj.");
  }
}
