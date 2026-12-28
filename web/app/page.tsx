import Image from "next/image";
import Link from "next/link";
import { Checker } from "@/components/checker";
import { APP } from "@/lib/app";
import type { View } from "@/lib/view";
import example from "@/generated/example.json";

const FAQ: [string, string][] = [
  ["Does a low score mean it’s safe?", "No. It means nothing stood out. New scams can look ordinary, so check with someone you trust before you pay or share a code."],
  ["Where does my message go?", "Nowhere, unless you ask. The checker is downloaded to your browser and runs there. Only a second opinion sends the text to our server and to scam.ai, and we do not store it."],
  ["Does it open the link I paste?", "No. It reads the address without visiting it."],
  ["Which languages does it know?", "English and Malay, including messages that mix the two."],
];

export default function Home() {
  return (
    <>
      <section className="hero"><div className="wrap">
        <Checker example={example as unknown as View}>
          <h1>Check it before you believe it.</h1>
          <p>Paste a message, link or phone number. ScamShield shows which words gave it away, and what to do next.</p>
        </Checker>
      </div></section>

      <section className="help"><div className="wrap">
        <h2>Already sent money or shared a code?</h2>
        <ol><li>Call your bank on the number behind your card. Ask them to freeze the account.</li><li>Call the National Scam Response Centre on 997. It is open 24 hours.</li><li>Keep the chat, number and receipt, then make a police report.</li></ol>
        <a className="button danger" href="tel:997" data-track="call 997 section">Call 997</a>
      </div></section>

      <section className="phone" id="app"><div className="wrap">
        <div>
          <h2>On Android, it can watch for you</h2>
          <p>The ScamShield app does the same check on your phone, even without internet. If you allow it, it also warns you as things happen.</p>
          <dl>
            <dt>New messages</dt><dd>Checks WhatsApp, Telegram, SMS and email notifications as they arrive.</dd>
            <dt>New apps</dt><dd>Points out apps that came from outside an app store and ask for risky access.</dd>
            <dt>Wi-Fi</dt><dd>Warns you when a network has no password.</dd>
          </dl>
          <p className="get"><Link className="button main" href="/download" data-track="get the app">Get the Android app</Link><span>Free, {APP.size}, {APP.android}</span></p>
        </div>
        <div className="screens">
          <Image src="/app/result.webp" width={600} height={1333} sizes="(max-width: 700px) 45vw, 280px" alt="The app’s result screen: critical risk, prize scam, 100 out of 100, with a button to call 997" />
          <Image src="/app/protect.webp" width={600} height={1333} sizes="(max-width: 700px) 45vw, 280px" alt="The app’s protection screen, with live protection on and a warning that the Wi-Fi has no password" />
        </div>
      </div></section>

      <section className="numbers"><div className="wrap">
        <h2>It misses some scams. Here is how many.</h2>
        <p>We kept these messages away from the detector while building it, then counted what it caught.</p>
        <table>
          <thead><tr><th scope="col">Test</th><th scope="col">Scams caught</th><th scope="col">False alarms</th></tr></thead>
          <tbody>
            <tr><th scope="row">Hard test<span>48 messages we wrote about scams in Malaysia</span></th><td><b>15 of 24</b></td><td><b>2 of 24</b></td></tr>
            <tr><th scope="row">Familiar messages<span>1,527 messages like the ones it learned from</span></th><td><b>84.0%</b></td><td><b>1.2%</b></td></tr>
          </tbody>
        </table>
        <p className="fine">Version lr-ngram-2.1.0 with 39 written rules, without scam.ai. Real messages will differ.</p>
      </div></section>

      <section className="faq"><div className="wrap">
        <h2>Questions</h2>
        <div>{FAQ.map(([q, a]) => <details key={q}><summary data-track={`question ${q}`}>{q}</summary><p>{a}</p></details>)}</div>
        <p><Link href="/plans" data-track="plans from questions">See what the free and Plus plans include</Link></p>
      </div></section>
    </>
  );
}
