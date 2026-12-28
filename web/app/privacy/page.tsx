import type { Metadata } from "next";
import Link from "next/link";
import { Legal } from "@/components/legal";
export const metadata: Metadata = { title: "Privacy" };
export default function Page() {
  return <Legal title="Privacy" titleMs="Privasi" updated="29 December 2026" about="Version 2, a draft for a hackathon prototype, written with Malaysia’s Personal Data Protection Act 2010 in mind. A lawyer has not reviewed it yet. It covers this website. The Android app has its own policy, shown inside the app."
    sections={[
      { id: "checks", name: "What you check", body: <><p>Checks run inside your browser. The text is not sent to us, and we do not keep it.</p>
        <p>If you choose “Ask scam.ai”, the text goes to our server and from there to scam.ai, which may look at the link in it. Card, IC and account numbers and one-time codes are blanked before scam.ai sees them, and we ask it not to keep the check. Afterwards we keep only the date, the type of item, the score and the type of scam.</p>
        <p>If you tell us whether a result was right, we keep your answer with the score, the type of item, the type of scam and the date. We do not keep the text, or who answered.</p></> },
      { id: "account", name: "Your account", body: <p>Clerk handles sign-in and holds your name, email and sign-in details. Its script loads on every page so that the site knows whether you are signed in, and it sets the cookies that sign-in needs. Our database keeps your Clerk ID, your plan and how many second opinions you have used.</p> },
      { id: "payments", name: "Payments", body: <p>Stripe takes payments on its own page. We never see your card number. We keep Stripe’s reference numbers and the date your plan renews.</p> },
      { id: "email", name: "Email", body: <p>Resend delivers our emails: a welcome, changes to your plan, and replies. If you asked to hear when the app was ready, we store your address encrypted and use it once, for that message. Ask us on the <Link href="/contact">contact page</Link> to remove it.</p> },
      { id: "statistics", name: "Statistics", body: <p>Only if you say yes, PostHog counts which pages you open and the names of the buttons you press, such as “check”. PostHog stores this in the EU. We do not record your screen, what you type or paste, or your result, and we do not connect it to your account. You can change your mind with “Statistics choice” at the bottom of any page.</p> },
      { id: "browser", name: "Kept in your browser", body: <p>Your language and your statistics choice are saved in this browser, so we do not have to ask again.</p> },
      { id: "where", name: "Where it is kept", body: <p>The website runs on Vercel and the database is on Neon in Singapore. Like any web host, both keep short-lived technical records of requests, including IP addresses. To stop abuse, we also count requests under a scrambled form of your IP address, which is removed after about a day of further use.</p> },
      { id: "choices", name: "Your choices", body: <p>You can delete your account and history yourself on the account page. For anything else, including a copy of your data, use the <Link href="/contact">contact page</Link>.</p> },
    ]} />;
}
