import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { readyToBuy } from "@/lib/buy";
import { body, say, SIGN_IN } from "@/lib/http";
import { isTest, paymentsOn, stripe } from "@/lib/stripe";

/** Whether the person who is signed in can buy now. */
export async function GET() {
  const { userId } = await auth();
  return NextResponse.json({ open: !!userId && paymentsOn(userId), test: isTest() }, { headers: { "Cache-Control": "no-store" } });
}
/** Starts a payment for the form on /checkout. Card details go from that form straight to Stripe and never reach this site. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  try {
    const b = await readyToBuy(userId, (await body(r))?.plan);
    if (b instanceof Response) return b;
    const page = await stripe().checkout.sessions.create({ mode: "subscription", ui_mode: "form", integration_identifier: "custom_embedded_web_0001", customer: b.customer,
      billing_address_collection: "auto", phone_number_collection: { enabled: false }, automatic_tax: { enabled: false }, payment_method_collection: "always", submit_type: "auto",
      name_collection: { individual: { enabled: true, optional: true } }, saved_payment_method_options: { payment_method_save: "enabled" },
      line_items: [{ price: b.price, quantity: 1 }], client_reference_id: userId, subscription_data: { billing_mode: { type: "flexible" }, metadata: { user_id: userId } }, return_url: `${process.env.SITE_URL}/account?paid=1` });
    return NextResponse.json({ client_secret: page.client_secret }, { headers: { "Cache-Control": "no-store" } });
  } catch (e) {
    console.error("Checkout failed:", (e as Error).name, (e as { code?: string }).code ?? "");
    return say(502, "Stripe did not answer. You have not been charged.", "Stripe tidak menjawab. Anda tidak dicaj.");
  }
}
