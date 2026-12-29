import { UserButton } from "@clerk/nextjs";
import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import { after } from "next/server";
import { AccountView } from "@/components/account-view";
import { member, opinions, phones } from "@/lib/db";
import { mailMember } from "@/lib/mail";
import { OPINIONS, PRICE } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Your account", robots: { index: false } };

export default async function Account({ searchParams }: { searchParams: Promise<{ paid?: string }> }) {
  const { userId } = await auth.protect();
  const m = await member(userId), history = await opinions(userId), onPhones = await phones(userId), limit = OPINIONS[m.plan], date = (d: string | null) => d && new Date(d).toISOString();
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  return <AccountView a={{ plus: m.plan === "plus", pastDue: m.status === "past_due", justPaid: (await searchParams).paid === "1", ending: m.ends_at_period, until: date(m.paid_until), hasCustomer: !!m.customer, open: paymentsOn(), test: isTest(), left: Math.max(limit - m.used, 0), limit, price: PRICE, phones: onPhones, history: history.map((h) => ({ kind: h.kind, level: h.level, score: h.score, at: date(h.checked_at)! })) }}><UserButton showName /></AccountView>;
}
