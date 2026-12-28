import { UserButton } from "@clerk/nextjs";
import { auth } from "@clerk/nextjs/server";
import type { Metadata } from "next";
import Link from "next/link";
import { after } from "next/server";
import { DeleteAccount, Go } from "@/components/forms";
import { member, opinions } from "@/lib/db";
import { mailMember } from "@/lib/mail";
import { OPINIONS, PRICE } from "@/lib/plans";
import { isTest, paymentsOn } from "@/lib/stripe";

export const metadata: Metadata = { title: "Your account", robots: { index: false } };
const day = (d: string) => new Date(d).toLocaleDateString("en-MY", { day: "numeric", month: "long", year: "numeric", timeZone: "Asia/Kuala_Lumpur" });
const KIND: Record<string, string> = { message: "Message", url: "Link", phone: "Phone number" };
const LEVEL: Record<string, string> = { low: "Low apparent risk", caution: "Caution", high: "High risk", critical: "Critical risk" };

export default async function Account({ searchParams }: { searchParams: Promise<{ paid?: string }> }) {
  const { userId } = await auth.protect();
  const m = await member(userId), history = await opinions(userId), limit = OPINIONS[m.plan], left = Math.max(limit - m.used, 0), plus = m.plan === "plus";
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  const justPaid = (await searchParams).paid === "1";
  return (
    <section className="page"><div className="wrap narrow">
      <div className="split"><h1>Your account</h1><UserButton showName /></div>
      {justPaid && !plus && <p className="notice">Stripe is confirming your payment. Refresh this page in a moment.</p>}
      {m.status === "past_due" && <p className="notice bad">Your last payment did not go through. Please update your card to keep Plus.</p>}
      <h2>{plus ? "Plus" : "Free"} plan</h2>
      <p>{plus ? (m.ends_at_period ? `You have cancelled. Plus stays on until ${m.paid_until ? day(m.paid_until) : "the end of the month you paid for"}.` : `${PRICE} a month.${m.paid_until ? ` It renews on ${day(m.paid_until)}.` : ""}`) : "Unlimited checks in your browser."}{plus && isTest() ? " Test mode: no real card is charged." : ""}</p>
      <p className="meter"><b>{left}</b> of {limit} second opinions left this month</p>
      <div className="use" aria-hidden="true"><i style={{ width: `${(left / limit) * 100}%` }} /></div>
      <div className="pair">{m.customer && paymentsOn() ? <Go to="/api/portal" track="manage plan" quiet>{plus ? "Change card or cancel" : "Past receipts"}</Go> : null}{!plus && <Link className="button main" href="/plans" data-track="see plus">See Plus</Link>}</div>
      <h2>Second opinions</h2>
      {history.length ? <table className="history"><thead><tr><th scope="col">Date</th><th scope="col">Checked</th><th scope="col">Result</th></tr></thead><tbody>{history.map((h, i) => <tr key={i}><td>{day(h.checked_at)}</td><td>{KIND[h.kind]}</td><td>{LEVEL[h.level]}, {h.score}</td></tr>)}</tbody></table>
        : <p>None yet. <Link href="/" data-track="first check">Check something</Link>, then choose “Ask scam.ai”.</p>}
      <p className="fine">We keep the date and result, but not what you checked.</p>
      <h2>Delete account</h2>
      <DeleteAccount />
    </div></section>
  );
}
