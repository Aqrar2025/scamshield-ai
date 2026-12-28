import Image from "next/image";
import Link from "next/link";
import { Checker } from "@/components/checker";
import { T } from "@/components/lang";
import example from "@/generated/example.json";
import { APP } from "@/lib/app";
import type { View } from "@/lib/view";

const FAQ = [
  { q: "Does a low score mean it’s safe?", qms: "Adakah skor rendah bermaksud ia selamat?", a: "No. It means nothing stood out. New scams can look ordinary, so check with someone you trust before you pay or share a code.", ams: "Tidak. Ia hanya bermaksud tiada apa-apa yang mencurigakan dikesan. Penipuan baharu boleh kelihatan biasa, jadi semak dengan orang yang anda percayai sebelum membayar atau berkongsi kod." },
  { q: "Where does my message go?", qms: "Ke mana mesej saya dihantar?", a: "Nowhere, unless you ask. The checker is downloaded to your browser and runs there. Only a second opinion sends the text to our server and to scam.ai, and we do not store it.", ams: "Tidak ke mana-mana, melainkan anda meminta. Penyemak dimuat turun ke pelayar anda dan berjalan di situ. Hanya pendapat kedua menghantar teks ke pelayan kami dan ke scam.ai, dan kami tidak menyimpannya." },
  { q: "Does it open the link I paste?", qms: "Adakah ia membuka pautan yang saya tampal?", a: "No. It reads the address without visiting it. If you ask scam.ai, it may look at the page in its own closed browser.", ams: "Tidak. Ia membaca alamat pautan tanpa membukanya. Jika anda meminta pendapat scam.ai, scam.ai mungkin melihat laman itu dalam pelayar tertutupnya sendiri." },
  { q: "Which languages does it know?", qms: "Bahasa apa yang ia faham?", a: "English and Malay, including messages that mix the two.", ams: "Bahasa Inggeris dan Melayu, termasuk mesej yang mencampurkan kedua-duanya." },
];

export default function Home() {
  return (
    <>
      <section className="hero"><div className="wrap">
        <Checker example={example as unknown as View}>
          <h1><T en="Check it before you believe it." ms="Semak sebelum percaya." /></h1>
          <p><T en="Paste a message, link or phone number. ScamShield shows which words gave it away, and what to do next." ms="Tampal mesej, pautan atau nombor telefon. ScamShield menunjukkan perkataan yang mencurigakan dan apa yang perlu dibuat seterusnya." /></p>
        </Checker>
      </div></section>

      <section className="help"><div className="wrap">
        <h2><T en="Already sent money or shared a code?" ms="Sudah menghantar wang atau berkongsi kod?" /></h2>
        <ol><li><T en="Call your bank on the number behind your card. Ask them to freeze the account." ms="Hubungi bank anda melalui nombor di belakang kad. Minta bank membekukan akaun." /></li><li><T en="Call the National Scam Response Centre on 997. It is open 24 hours." ms="Hubungi Pusat Respons Penipuan Kebangsaan (NSRC) di talian 997. Talian ini dibuka 24 jam." /></li><li><T en="Keep the chat, number and receipt, then make a police report." ms="Simpan perbualan, nombor dan resit, kemudian buat laporan polis." /></li></ol>
        <a className="button danger" href="tel:997" data-track="call 997 section"><T en="Call 997" ms="Hubungi 997" /></a>
      </div></section>

      <section className="phone" id="app"><div className="wrap">
        <div>
          <h2><T en="On Android, it can watch for you" ms="Di Android, ia boleh berjaga untuk anda" /></h2>
          <p><T en="The ScamShield app does the same check on your phone, even without internet. If you allow it, it also warns you as things happen." ms="Aplikasi ScamShield membuat semakan yang sama di telefon anda, walaupun tanpa internet. Jika anda membenarkannya, ia juga memberi amaran sebaik sahaja sesuatu berlaku." /></p>
          <dl>
            <dt><T en="New messages" ms="Mesej baharu" /></dt><dd><T en="Checks WhatsApp, Telegram, SMS and email notifications as they arrive." ms="Menyemak pemberitahuan WhatsApp, Telegram, SMS dan e-mel sebaik sahaja diterima." /></dd>
            <dt><T en="New apps" ms="Aplikasi baharu" /></dt><dd><T en="Points out apps that came from outside an app store and ask for risky access." ms="Mengenal pasti aplikasi yang dipasang dari luar gedung aplikasi dan meminta akses berisiko." /></dd>
            <dt>Wi-Fi</dt><dd><T en="Warns you when a network has no password." ms="Memberi amaran apabila sesuatu rangkaian tiada kata laluan." /></dd>
          </dl>
          <p className="get"><Link className="button main" href="/download" data-track="get the app"><T en="Get the Android app" ms="Dapatkan aplikasi Android" /></Link><span><T en={`Free, ${APP.size}, ${APP.android}`} ms={`Percuma, ${APP.size}, ${APP.androidMs}`} /></span></p>
        </div>
        <div className="screens">
          <Image src="/app/result.webp" width={600} height={1333} sizes="(max-width: 700px) 45vw, 280px" alt="The app’s result screen: critical risk, prize scam, 100 out of 100, with a button to call 997" />
          <Image src="/app/protect.webp" width={600} height={1333} sizes="(max-width: 700px) 45vw, 280px" alt="The app’s protection screen, with live protection on and a warning that the Wi-Fi has no password" />
        </div>
      </div></section>

      <section className="numbers"><div className="wrap">
        <h2><T en="It misses some scams. Here is how many." ms="Ada penipuan yang terlepas. Inilah bilangannya." /></h2>
        <p><T en="We kept these messages away from the detector while building it, then counted what it caught." ms="Kami mengasingkan mesej-mesej ini semasa membina pengesan, kemudian mengira berapa banyak yang berjaya dikesan." /></p>
        <table>
          <thead><tr><th scope="col"><T en="Test" ms="Ujian" /></th><th scope="col"><T en="Scams caught" ms="Penipuan dikesan" /></th><th scope="col"><T en="False alarms" ms="Amaran palsu" /></th></tr></thead>
          <tbody>
            <tr><th scope="row"><T en="Hard test" ms="Ujian sukar" /><span><T en="48 messages we wrote about scams in Malaysia" ms="48 mesej yang kami tulis tentang penipuan di Malaysia" /></span></th><td><b><T en="15 of 24" ms="15 / 24" /></b></td><td><b><T en="2 of 24" ms="2 / 24" /></b></td></tr>
            <tr><th scope="row"><T en="Familiar messages" ms="Mesej lazim" /><span><T en="1,527 messages like the ones it learned from" ms="1,527 mesej seperti yang digunakan untuk melatihnya" /></span></th><td><b>84.0%</b></td><td><b>1.2%</b></td></tr>
          </tbody>
        </table>
        <p className="fine"><T en="Version lr-ngram-2.1.0 with 39 written rules, without scam.ai. Real messages will differ." ms="Versi lr-ngram-2.1.0 dengan 39 peraturan bertulis, tanpa scam.ai. Mesej sebenar akan berbeza." /></p>
      </div></section>

      <section className="faq"><div className="wrap">
        <h2><T en="Questions" ms="Soalan" /></h2>
        <div>{FAQ.map((f) => <details key={f.q}><summary data-track={`question ${f.q}`}><T en={f.q} ms={f.qms} /></summary><p><T en={f.a} ms={f.ams} /></p></details>)}</div>
        <p><Link href="/plans" data-track="plans from questions"><T en="See what the free and Plus plans include" ms="Lihat apa yang ada dalam pelan percuma dan Plus" /></Link></p>
      </div></section>
    </>
  );
}
