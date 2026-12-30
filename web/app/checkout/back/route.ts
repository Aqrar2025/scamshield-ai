import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { member } from "@/lib/db";
import { isPaid } from "@/lib/plans";
import { idOf, monthPaid, stripe, stripeReady } from "@/lib/stripe";

/** The way back from GrabPay. It leads here whether the person paid, gave up or was refused, so Stripe is asked which one it was. */
export async function GET(r: Request) {
  const to = (path: string) => NextResponse.redirect(new URL(path, process.env.SITE_URL ?? r.url), 303);
  const { userId } = await auth(), id = new URL(r.url).searchParams.get("s") ?? "";
  if (!userId || !stripeReady() || !/^cs_[A-Za-z0-9_]{10,200}$/.test(id)) return to("/account");
  try {
    const s = await stripe().checkout.sessions.retrieve(id), plan = s.metadata?.month;
    if (!idOf(s.customer) || idOf(s.customer) !== (await member(userId)).customer) return to("/account");
    if (s.status === "complete") { await monthPaid(s); return to("/account?paid=1"); }
    return to(isPaid(plan) ? `/checkout?plan=${plan}&once=1&again=1` : "/plans");
  } catch (e) { console.error("Way back failed:", (e as Error).name); return to("/account?paid=1"); }
}
