import type { Metadata } from "next";
import Link from "next/link";
import { Contact } from "@/components/forms";
import { T } from "@/components/lang";
export const metadata: Metadata = { title: "Contact" };
export default function Page() {
  return (
    <section className="page"><div className="wrap narrow">
      <h1><T en="Contact us" ms="Hubungi kami" /></h1>
      <div className="notice bad"><p><T en={<>Just lost money? Call your bank and <a href="tel:997">997</a> now. We cannot stop a transfer.</>} ms={<>Baru kehilangan wang? Hubungi bank anda dan <a href="tel:997">997</a> sekarang. Kami tidak dapat menghentikan pindahan.</>} /></p></div>
      <h2><T en="Quicker than writing to us" ms="Lebih cepat daripada menulis kepada kami" /></h2>
      <ul className="links">
        <li><T en={<>A result looks wrong: use the buttons under it. Go to the <Link href="/">checker</Link>.</>} ms={<>Jika keputusan nampak salah, gunakan butang di bawahnya. Pergi ke <Link href="/">penyemak</Link>.</>} /></li>
        <li><T en={<>Check a bank account or phone number with the police: <a href="https://semakmule.rmp.gov.my" rel="noreferrer">semakmule.rmp.gov.my</a></>} ms={<>Semak akaun bank atau nombor telefon dengan polis: <a href="https://semakmule.rmp.gov.my" rel="noreferrer">semakmule.rmp.gov.my</a></>} /></li>
        <li><T en={<>Delete your account and history: <Link href="/account">your account page</Link></>} ms={<>Padam akaun dan sejarah anda: <Link href="/account">halaman akaun anda</Link></>} /></li>
      </ul>
      <h2><T en="Send a message" ms="Hantar mesej" /></h2>
      {process.env.CONTACT_EMAIL ? <><p><T en="We are a small team and read these ourselves, so a reply may take a few days." ms="Kami pasukan kecil dan membaca setiap mesej sendiri, jadi balasan mungkin mengambil masa beberapa hari." /></p><Contact /></>
        : <p className="notice"><T en="Our contact form is not open yet. Please come back soon." ms="Borang hubungan kami belum dibuka. Sila kembali tidak lama lagi." /></p>}
    </div></section>
  );
}
