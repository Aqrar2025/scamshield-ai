import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { PayForm } from "@/components/pay-form";
import { type Every, isPaid } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Pay", robots: { index: false } };

/** The payment page. The card form on it is Stripe's own frame, so card numbers never reach this site. */
export default async function Pay({ searchParams }: { searchParams: Promise<{ plan?: string | string[]; once?: string; every?: string; again?: string }> }) {
  const { plan, once, every: asked, again } = await searchParams, every: Every = once === "1" ? "once" : asked === "year" ? "year" : "month", { userId } = await auth.protect();
  if (!isPaid(plan) || !paymentsOn(userId)) redirect("/plans");
  return <PayForm key={every} plan={plan} every={every} again={again === "1"} publishableKey={process.env.STRIPE_PUBLISHABLE_KEY ?? ""} test={isTest()} />;
}
