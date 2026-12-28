import type { Metadata } from "next";
import Link from "next/link";
import { OPINIONS, PRICE } from "@/lib/plans";
export const metadata: Metadata = { title: "Terms" };
export default function Page() {
  return (
    <section className="page"><article className="wrap narrow words">
      <h1>Terms</h1>
      <p className="fine">Version 1, 28 December 2026. This is a draft for a hackathon prototype. A lawyer has not reviewed it yet.</p>
      <h2>What the result means</h2>
      <p>ScamShield gives an estimate from patterns. It misses some scams and sometimes warns about honest messages. A low score never means that something is safe, and a high score is not proof that someone is a criminal. Decide for yourself, and check with your bank or the company on a number you already trust.</p>
      <h2>Who we are not</h2>
      <p>We are not the police, a bank, or the National Scam Response Centre, and we cannot stop or return a payment. In an emergency, call your bank and 997.</p>
      <h2>Fair use</h2>
      <p>Only check things you have received or have a right to share. Do not use the site to test how to get a scam past it, to overload it, or to accuse people in public.</p>
      <h2>Plus</h2>
      <p>Plus costs {PRICE} a month and includes up to {OPINIONS.plus} second opinions a month. Second opinions depend on scam.ai and on a daily limit shared by everyone, so they may sometimes be unavailable. The plan renews each month until you cancel on the account page, and stays on until the end of the month you paid for. If something went wrong with a payment, write to us on the <Link href="/contact">contact page</Link>. Nothing here takes away rights you have under Malaysian consumer law.</p>
      <h2>Changes</h2>
      <p>This is a prototype, so it may change or close. If Plus closes, we will stop charging you first.</p>
    </article></section>
  );
}
