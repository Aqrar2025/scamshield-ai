import type { Metadata } from "next";
import Link from "next/link";
import { Icon } from "@/components/icons";
import { T } from "@/components/lang";
import SCAMS from "@/generated/guide.json";

export const metadata: Metadata = { title: "Scam guide", description: "Ten common scams in Malaysia, in English and Malay: how each one sounds, how it works and what to do.", alternates: { canonical: "/scams" } };

export default function Scams() {
  return (
    <section className="page"><div className="wrap">
      <h1><T en="Ten scams, and how to stop them" ms="Sepuluh penipuan, dan cara menghentikannya" /></h1>
      <p className="intro"><T en="These messages are examples we wrote. Real ones change their words, but the trick stays the same." ms="Mesej di bawah ialah contoh yang kami tulis. Mesej sebenar bertukar ayat, tetapi helahnya tetap sama." /></p>
      <nav className="jump" aria-label="Scams, penipuan">{SCAMS.map((s) => <a key={s.id} href={`#${s.id}`}><T en={s.name.en} ms={s.name.ms} /></a>)}</nav>
      <div className="guide">{SCAMS.map((s) => (
        <article key={s.id} id={s.id} className="glass">
          <h2><T en={s.name.en} ms={s.name.ms} /></h2>
          <p className="said"><T en={s.says.en} ms={s.says.ms} /></p>
          <p><T en={s.how.en} ms={s.how.ms} /></p>
          <p className="act"><Icon name="shield" size={24} /><span><T en={s.act.en} ms={s.act.ms} /></span></p>
        </article>))}</div>
      <aside className="last glass"><div><h2><T en="Three questions for any message" ms="Tiga soalan untuk setiap mesej" /></h2>
        <ol><li><T en="Is someone rushing or frightening me?" ms="Adakah seseorang mendesak atau menakutkan saya?" /></li><li><T en="Do they want money, a code, a card or an app installed?" ms="Adakah mereka mahu wang, kod, kad atau supaya saya memasang aplikasi?" /></li><li><T en="Can I check it another way, with a number I found myself?" ms="Bolehkah saya menyemaknya dengan cara lain, melalui nombor yang saya cari sendiri?" /></li></ol></div>
        <div className="pair"><Link className="button main" href="/practice" data-track="practice from guide"><T en="Try the practice" ms="Cuba latihan" /></Link><Link className="button" href="/#paste" data-track="checker from guide"><T en="Check a message" ms="Semak mesej" /></Link></div></aside>
    </div></section>
  );
}
