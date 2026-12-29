import { auth, clerkClient } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { member, setCustomer, take } from "@/lib/db";
import { body, NOT_OURS, say, SIGN_IN } from "@/lib/http";
import { isPaid, NAME } from "@/lib/plans";
import { closeOpen, paymentsOn, priceId, stripe, sync } from "@/lib/stripe";

/** Whether the person who is signed in can buy now. */
export async function GET() {
  const { userId } = await auth();
  return NextResponse.json({ open: !!userId && paymentsOn(userId) }, { headers: { "Cache-Control": "no-store" } });
}
/** Opens Stripe's own payment page. Card details never reach this site. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  const plan = (await body(r))?.plan;
  if (!isPaid(plan)) return say(400, ...NOT_OURS);
  if (!paymentsOn(userId)) return say(503, "Payments are not open yet.", "Pembayaran belum dibuka.");
  if (!(await take("c", userId, 10, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  if (!(await take("b", userId, 1, 5))) return say(429, "Please wait a few seconds, then try again.", "Sila tunggu beberapa saat, kemudian cuba lagi.");
  try {
    const m = await member(userId), site = process.env.SITE_URL!;
    // Stripe is asked, not our copy: a payment made a moment ago may not have reached us yet.
    const s = m.customer ? await sync(m.customer) : null, has = s?.now ?? "free";
    if (has === plan) return say(409, `You already have ${NAME[plan]}.`, `Anda sudah ada ${NAME[plan]}.`);
    // A second subscription would charge twice. Stripe's own page switches the one there is.
    if (has !== "free" || s?.open) return say(409, "Change your plan on your account page.", "Tukar pelan anda di halaman akaun.");
    const price = await priceId(plan);   // before a customer is made, so that keys from the wrong Stripe account leave nothing behind
    let customer = s?.customer ?? null;
    if (customer) await closeOpen(customer);
    else {
      const email = (await (await clerkClient()).users.getUser(userId)).primaryEmailAddress?.emailAddress;
      customer = (await stripe().customers.create({ email, metadata: { user_id: userId } }, { idempotencyKey: `customer-${userId}-${m.customer ?? "first"}` })).id;
      await setCustomer(userId, customer);
    }
    const page = await stripe().checkout.sessions.create({ mode: "subscription", ui_mode: "hosted_page", origin_context: "web", integration_identifier: "hosted_web_0001", customer, line_items: [{ price, quantity: 1 }], client_reference_id: userId, subscription_data: { billing_mode: { type: "flexible" }, metadata: { user_id: userId } }, success_url: `${site}/account?paid=1`, cancel_url: `${site}/plans` });
    return NextResponse.json({ url: page.url });
  } catch (e) {
    console.error("Checkout failed:", (e as Error).name, (e as { code?: string }).code ?? "");
    return say(502, "Stripe did not answer. You have not been charged.", "Stripe tidak menjawab. Anda tidak dicaj.");
  }
}
