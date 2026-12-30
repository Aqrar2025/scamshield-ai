import Image from "next/image";
import Link from "next/link";
import { Checker, Phone } from "@/components/checker";
import { Icon } from "@/components/icons";
import { T } from "@/components/lang";
import about from "@/generated/about.json";
import example from "@/generated/example.json";
import { APP } from "@/lib/app";
import type { View } from "@/lib/view";

const FAQ = [
  { q: "Does a low score mean it’s safe?", qms: "Adakah skor rendah bermaksud ia selamat?", a: "No. It means nothing stood out. New scams can look ordinary, so check with someone you trust before you pay or share a code.", ams: "Tidak. Ia hanya bermaksud tiada apa-apa yang mencurigakan dikesan. Penipuan baharu boleh kelihatan biasa, jadi semak dengan orang yang anda percayai sebelum membayar atau berkongsi kod." },
  { q: "Where does my message go?", qms: "Ke mana mesej saya dihantar?", a: "Nowhere, unless you ask. The checker is downloaded to your browser and runs there. Only a second opinion sends the text to our server and to scam.ai, and we do not store it.", ams: "Tidak ke mana-mana, melainkan anda meminta. Penyemak dimuat turun ke pelayar anda dan berjalan di situ. Hanya pendapat kedua menghantar teks ke pelayan kami dan ke scam.ai, dan kami tidak menyimpannya." },
  { q: "Does it open the link I paste?", qms: "Adakah ia membuka pautan yang saya tampal?", a: "No. It reads the address without visiting it. If you ask scam.ai, it may look at the page in its own closed browser.", ams: "Tidak. Ia membaca alamat pautan tanpa membukanya. Jika anda meminta pendapat scam.ai, scam.ai mungkin melihat laman itu dalam pelayar tertutupnya sendiri." },
  { q: "Which languages does it know?", qms: "Bahasa apa yang ia faham?", a: "English and Malay, including messages that mix the two.", ams: "Bahasa Inggeris dan Melayu, termasuk mesej yang mencampurkan kedua-duanya." },
];

const HERE = [
  ["message", "Messages", "Mesej", "SMS, WhatsApp, Telegram or email", "SMS, WhatsApp, Telegram atau e-mel"],
  ["link", "Links", "Pautan", "Read, never opened", "Dibaca, tidak dibuka"],
  ["phone", "Phone numbers", "Nombor telefon", "From any country", "Dari mana-mana negara"],
] as const;
const APP_TOO = [
  ["qr", "QR codes", "Kod QR", "See who a code pays first", "Lihat dahulu siapa yang dibayar"],
  ["app", "New apps", "Aplikasi baharu", "Where they came from", "Dari mana ia datang"],
  ["wifi", "Open Wi-Fi", "Wi-Fi terbuka", "Networks with no password", "Rangkaian tanpa kata laluan"],
] as const;
const STEPS = [
  ["search", 240, 260, "Reads the wording", "Membaca ayat", "A model trained on scam messages weighs every word.", "Model yang dilatih dengan mesej penipuan menimbang setiap perkataan."],
  ["alert", 240, 214, `Looks for ${about.signs} signs`, `Mencari ${about.signs} tanda`, "Such as rushing you, asking for a code or hiding a link.", "Seperti mendesak anda, meminta kod atau menyembunyikan pautan."],
  ["bars", 240, 298, "Adds up a score", "Mengira skor", "You see what each part added, out of 100.", "Anda nampak sumbangan setiap bahagian, daripada 100."],
  ["shield", 420, 522, "Tells you what to do", "Memberitahu tindakan", "Clear next steps, and who to call if money has gone.", "Langkah yang jelas, dan siapa perlu dihubungi jika wang sudah hilang."],
] as const;
const card = ([icon, en, ms, den, dms]: (typeof HERE)[number] | (typeof APP_TOO)[number]) => <li key={en} className="glass"><Icon name={icon} size={30} /><div><strong><T en={en} ms={ms} /></strong><span><T en={den} ms={dms} /></span></div></li>;

export default function Home() {
  return (
    <>
      <section className="hero"><Image className="land" src="/art/map.webp" width={1500} height={542} alt="" preload sizes="(max-width: 900px) 100vw, 60vw" /><Image className="skyline" src="/art/city.webp" width={2200} height={762} alt="" preload sizes="(max-width: 900px) 200vw, 100vw" /><div className="wrap">
        <Checker blank={example as unknown as View} art={<Image className="float" src="/art/hero.webp" width={1100} height={880} alt="" preload sizes="(max-width: 900px) 90vw, 620px" />}>
          <h1>ScamShield <em>AI</em></h1>
          <p className="tag"><T en="Detect. Prevent. Stay safe." ms="Kesan. Cegah. Kekal selamat." /></p>
          <p><T en="Paste a message, link or phone number. ScamShield shows which words gave it away, and what to do next." ms="Tampal mesej, pautan atau nombor telefon. ScamShield menunjukkan perkataan yang mencurigakan dan apa yang perlu dibuat seterusnya." /></p>
        </Checker>
        <ul className="facts-row">
          <li><Icon name="flag" size={30} /><div><strong><T en={`${about.signs} warning signs`} ms={`${about.signs} tanda amaran`} /></strong><span><T en="each one explained" ms="setiap satunya dijelaskan" /></span></div></li>
          <li><Icon name="browser" size={30} /><div><strong><T en="In your browser" ms="Dalam pelayar anda" /></strong><span><T en="what you paste is not sent to us" ms="apa yang anda tampal tidak dihantar" /></span></div></li>
          <li><Icon name="speech" size={30} /><div><strong><T en="English and Malay" ms="Melayu dan Inggeris" /></strong><span><T en="and messages that mix them" ms="dan mesej yang mencampurkannya" /></span></div></li>
        </ul>
      </div></section>

      <section className="help"><div className="wrap">
        <h2><T en="Already sent money or shared a code?" ms="Sudah menghantar wang atau berkongsi kod?" /></h2>
        <ol><li><T en="Call your bank on the number behind your card. Ask them to freeze the account." ms="Hubungi bank anda melalui nombor di belakang kad. Minta bank membekukan akaun." /></li><li><T en="Call the National Scam Response Centre on 997. It is open 24 hours." ms="Hubungi Pusat Respons Penipuan Kebangsaan (NSRC) di talian 997. Talian ini dibuka 24 jam." /></li><li><T en="Keep the chat, number and receipt, then make a police report." ms="Simpan perbualan, nombor dan resit, kemudian buat laporan polis." /></li></ol>
        <a className="button danger" href="tel:997" data-track="call 997 section"><T en="Call 997" ms="Hubungi 997" /></a>
      </div></section>

      <section className="around" id="features"><div className="wrap">
        <h2><T en={<>Six things it can <em>check</em></>} ms={<>Enam perkara yang boleh <em>disemak</em></>} /></h2>
        <div className="ring">
          <div><h3><T en="Here on the website" ms="Di laman web ini" /></h3><ul>{HERE.map(card)}</ul></div>
          <Image src="/art/podium.webp" width={900} height={900} sizes="(max-width: 900px) 80vw, 460px" alt="" />
          <div><h3><T en="Also in the Android app" ms="Juga dalam aplikasi Android" /></h3><ul>{APP_TOO.map(card)}</ul></div>
        </div>
      </div></section>

      <section className="why"><div className="wrap">
        <Phone view={example as unknown as View} />
        <div>
          <h2><T en={<>See why, <em>not just a score</em></>} ms={<>Lihat sebabnya, <em>bukan sekadar skor</em></>} /></h2>
          <ol className="steps">{STEPS.map(([art, w, h, en, ms, den, dms]) => <li key={art}><Image src={`/art/${art}.webp`} width={w} height={h} sizes="88px" alt="" /><div><h3><T en={en} ms={ms} /></h3><p><T en={den} ms={dms} /></p></div></li>)}</ol>
        </div>
      </div></section>

      <section className="learn"><div className="wrap">
        <h2><T en={<>Know the tricks <em>before they reach you</em></>} ms={<>Kenali helahnya <em>sebelum ia sampai kepada anda</em></>} /></h2>
        <div>
          <Link href="/scams" className="glass" data-track="guide from home"><Image src="/art/search.webp" width={240} height={260} sizes="110px" alt="" /><div><h3><T en="Scam guide" ms="Panduan penipuan" /></h3><p><T en="Ten common scams in Malaysia: how they sound, and what to do." ms="Sepuluh penipuan lazim di Malaysia: bunyinya, dan apa yang perlu dibuat." /></p></div></Link>
          <Link href="/practice" className="glass" data-track="practice from home"><Image src="/art/robot.webp" width={900} height={900} sizes="110px" alt="" /><div><h3><T en="Practice" ms="Latihan" /></h3><p><T en="Eight messages. Can you tell which ones are scams?" ms="Lapan mesej. Bolehkah anda mengenal pasti yang mana satu penipuan?" /></p></div></Link>
        </div>
      </div></section>

      <section className="phone" id="app"><div className="wrap">
        <div>
          <h2><T en={<>On Android, it can <em>watch for you</em></>} ms={<>Di Android, ia boleh <em>berjaga untuk anda</em></>} /></h2>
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
        <Image className="brain" src="/art/brain.webp" width={820} height={680} sizes="(max-width: 900px) 60vw, 440px" alt="" />
        <div>
        <h2><T en={<>It misses some scams. <em>Here is how many.</em></>} ms={<>Ada penipuan yang terlepas. <em>Inilah bilangannya.</em></>} /></h2>
        <p><T en="We kept these messages away from the detector while building it, then counted what it caught." ms="Kami mengasingkan mesej-mesej ini semasa membina pengesan, kemudian mengira berapa banyak yang berjaya dikesan." /></p>
        <table>
          <thead><tr><th scope="col"><T en="Test" ms="Ujian" /></th><th scope="col"><T en="Scams caught" ms="Penipuan dikesan" /></th><th scope="col"><T en="False alarms" ms="Amaran palsu" /></th></tr></thead>
          <tbody>
            <tr><th scope="row"><T en="Hard test" ms="Ujian sukar" /><span><T en="48 messages we wrote about scams in Malaysia" ms="48 mesej yang kami tulis tentang penipuan di Malaysia" /></span></th><td><b><T en="24 of 24" ms="24 / 24" /></b></td><td><b><T en="2 of 24" ms="2 / 24" /></b></td></tr>
            <tr><th scope="row"><T en="Familiar messages" ms="Mesej lazim" /><span><T en="1,527 messages like the ones it learned from" ms="1,527 mesej seperti yang digunakan untuk melatihnya" /></span></th><td><b>96%</b></td><td><b>1.0%</b></td></tr>
          </tbody>
        </table>
        <p className="fine"><T en={`This is mmBERT, the larger language model, with ${about.signs} written rules and without scam.ai. We wrote the hard test ourselves, so expect real messages to be harder.`} ms={`Ini mmBERT, model bahasa yang lebih besar, dengan ${about.signs} peraturan bertulis dan tanpa scam.ai. Kami menulis ujian sukar itu sendiri, jadi jangkakan mesej sebenar lebih sukar.`} /></p>
        <p className="fine"><T en="A small model answers while mmBERT loads, and on devices that cannot run it. It caught 18 of 24 with 1 false alarm on the hard test, and 88.1% with 1.6% on familiar messages." ms="Model kecil menjawab sementara mmBERT dimuatkan, dan pada peranti yang tidak dapat menjalankannya. Ia mengesan 18 / 24 dengan 1 amaran palsu dalam ujian sukar, dan 88.1% dengan 1.6% bagi mesej lazim." /></p>
        </div>
      </div></section>

      <section className="faq" id="questions"><div className="wrap narrow">
        <h2><T en="Questions" ms="Soalan" /></h2>
        <div>{FAQ.map((f) => <details key={f.q} className="glass"><summary data-track={`question ${f.q}`}><T en={f.q} ms={f.qms} /></summary><p><T en={f.a} ms={f.ams} /></p></details>)}</div>
        <p><Link href="/plans" data-track="plans from questions"><T en="See what Free, Plus and Pro include" ms="Lihat apa yang ada dalam Percuma, Plus dan Pro" /></Link></p>
      </div></section>

      <section className="together"><Image className="skyline" src="/art/city.webp" width={2200} height={762} alt="" sizes="(max-width: 900px) 200vw, 100vw" /><div className="wrap">
        <h2><T en={<>A safer Malaysia, <em>together</em></>} ms={<>Malaysia lebih selamat, <em>bersama-sama</em></>} /></h2>
        <p><T en="Know someone who gets strange messages? Show them this page." ms="Kenal seseorang yang kerap menerima mesej pelik? Tunjukkan halaman ini kepadanya." /></p>
        <div className="pair"><a className="button main" href="#paste" data-track="check from end"><T en="Check a message" ms="Semak mesej" /></a><Link className="button" href="/download" data-track="app from end"><T en="Get the Android app" ms="Dapatkan aplikasi Android" /></Link></div>
      </div></section>
    </>
  );
}
