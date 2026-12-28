import type { Metadata } from "next";
import Link from "next/link";
import { Legal } from "@/components/legal";
import { OPINIONS, PRICE } from "@/lib/plans";
export const metadata: Metadata = { title: "Terms" };
export default function Page() {
  return <Legal title="Terms" titleMs="Terma" updated="29 December 2026" about="Version 2, a draft for a hackathon prototype. A lawyer has not reviewed it yet."
    sections={[
      { id: "result", name: "What the result means", body: <p>ScamShield gives an estimate from patterns. It misses some scams and sometimes warns about honest messages. A low score never means that something is safe, and a high score is not proof that someone is a criminal. Decide for yourself, and check with your bank or the company on a number you already trust.</p> },
      { id: "who", name: "Who we are not", body: <p>We are not the police, a bank, or the National Scam Response Centre, and we cannot stop or return a payment. In an emergency, call your bank and 997.</p> },
      { id: "use", name: "Fair use", body: <p>Only check things you have received or have a right to share. Do not use the site to test how to get a scam past it, to overload it, or to accuse people in public.</p> },
      { id: "plus", name: "Plus", body: <><p>Plus costs {PRICE} a month and includes up to {OPINIONS.plus} second opinions a month. Second opinions depend on scam.ai and on a daily limit shared by everyone, so they may sometimes be unavailable.</p><p>The plan renews each month until you cancel on the account page, and stays on until the end of the month you paid for. If something went wrong with a payment, write to us on the <Link href="/contact">contact page</Link>.</p></> },
      { id: "law", name: "Which law applies", body: <p>These terms follow the law of Malaysia. Nothing here takes away rights you have under Malaysian consumer law.</p> },
      { id: "changes", name: "Changes", body: <p>This is a prototype, so it may change or close. If Plus closes, we will stop charging you first.</p> },
    ]} />;
}
