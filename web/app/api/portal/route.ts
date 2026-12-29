import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { member } from "@/lib/db";
import { body, NOT_OURS, say, SIGN_IN } from "@/lib/http";
import { paymentsOn, stripe } from "@/lib/stripe";

/** Stripe's page for changing a card, reading receipts or cancelling. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  if (!(await body(r))) return say(400, ...NOT_OURS);
  const m = await member(userId);
  if (!m.customer || !paymentsOn(userId)) return say(404, "There is no subscription to manage.", "Tiada langganan untuk diurus.");
  try {
    return NextResponse.json({ url: (await stripe().billingPortal.sessions.create({ customer: m.customer, return_url: `${process.env.SITE_URL}/account` })).url });
  } catch (e) {
    console.error("Portal failed:", (e as Error).name);
    return say(502, "Stripe did not answer. Please try again.", "Stripe tidak menjawab. Sila cuba lagi.");
  }
}
