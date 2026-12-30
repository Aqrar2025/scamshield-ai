import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { PayForm } from "@/components/pay-form";
import { isPaid } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Pay", robots: { index: false } };

/** The payment page. The card form on it is Stripe's own frame, so card numbers never reach this site. */
export default async function Pay({ searchParams }: { searchParams: Promise<{ plan?: string | string[]; once?: string; again?: string }> }) {
  const { plan, once, again } = await searchParams, { userId } = await auth.protect();
  if (!isPaid(plan) || !paymentsOn(userId)) redirect("/plans");
  return <PayForm key={once} plan={plan} once={once === "1"} again={again === "1"} publishableKey={process.env.STRIPE_PUBLISHABLE_KEY ?? ""} test={isTest()} />;
}
