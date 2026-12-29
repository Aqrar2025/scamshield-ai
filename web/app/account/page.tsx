import { UserButton } from "@clerk/nextjs";
import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { after } from "next/server";
import { AccountView } from "@/components/account-view";
import { dashboard } from "@/lib/activity";
import { member } from "@/lib/db";
import { mailMember } from "@/lib/mail";
import { PRICE } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Your account", robots: { index: false } };

export default async function Account({ searchParams }: { searchParams: Promise<{ paid?: string }> }) {
  const { userId } = await auth.protect();
  const m = await member(userId), first = await dashboard(userId);
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  return <AccountView first={first} b={{ pastDue: m.status === "past_due", justPaid: (await searchParams).paid === "1", ending: m.ends_at_period, until: m.paid_until && new Date(m.paid_until).toISOString(), hasCustomer: !!m.customer, open: paymentsOn(), test: isTest(), price: PRICE }}><UserButton showName /></AccountView>;
}
