"use client";
import Image from "next/image";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import { T, useLang } from "./lang";

type Item = { scam: boolean; text: { en: string; ms: string }; why: { en: string; ms: string } };
const ROUND = 8;
const mix = <X,>(a: X[]) => { const b = [...a]; for (let i = b.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [b[i], b[j]] = [b[j], b[i]]; } return b; };
/** Always four or five scams, so guessing the same answer every time does not work. */
const deal = (items: Item[]) => { const n = 4 + Math.round(Math.random()); return mix([...mix(items.filter((i) => i.scam)).slice(0, n), ...mix(items.filter((i) => !i.scam)).slice(0, ROUND - n)]); };

/** Runs in the browser only. Answers are not sent or stored anywhere. */
export function Practice({ items }: { items: Item[] }) {
  const { lang } = useLang(), [round, setRound] = useState<Item[]>([]), [at, setAt] = useState(0), [said, setSaid] = useState<boolean[]>([]), [shared, setShared] = useState(false);
  const head = useRef<HTMLHeadingElement>(null), now = round[at], answered = said.length > at, right = said.filter((s, i) => s === round[i]?.scam).length;
  useEffect(() => { if (round.length) head.current?.focus(); }, [at, answered, round]);
  const start = () => { setRound(deal(items)); setAt(0); setSaid([]); setShared(false); };
  const score = { en: `I spotted ${right} of ${round.length} in the ScamShield practice. Can you beat that?`, ms: `Saya mengenal pasti ${right} daripada ${round.length} dalam latihan ScamShield. Boleh awak lawan?` };
  async function share() {
    const text = `${score[lang]} ${location.origin}/practice`;
    try { if (navigator.share) await navigator.share({ text }); else { await navigator.clipboard.writeText(text); setShared(true); } } catch { /* closed without sharing */ }
  }
  return (
    <section className="page"><div className="wrap narrow practice">
      {!round.length ? <><Image src="/art/robot.webp" width={900} height={900} sizes="220px" alt="" preload />
        <h1><T en="Scam or not?" ms="Penipuan atau tidak?" /></h1><p className="intro"><T en="You get eight messages. Decide for each one, then see why. Nobody sees your answers." ms="Anda akan mendapat lapan mesej. Tentukan setiap satu, kemudian lihat sebabnya. Tiada sesiapa melihat jawapan anda." /></p>
        <div className="pair"><button type="button" className="button main" onClick={start} data-track="practice start"><T en="Start" ms="Mula" /></button></div></>
        : at >= round.length ? <><h1 ref={head} tabIndex={-1}><T en={`${right} of ${round.length} right`} ms={`${right} daripada ${round.length} betul`} /></h1>
          <p className="intro">{right === round.length ? <T en="Every one. Now show it to someone who gets a lot of strange messages." ms="Semuanya betul. Sekarang tunjukkan kepada seseorang yang kerap menerima mesej pelik." /> : <T en="Well done for trying. These are the ones to look at again:" ms="Syabas kerana mencuba. Ini mesej yang patut dilihat semula:" />}</p>
          <ul className="again">{round.map((r, i) => r.scam !== said[i] && <li key={i} className="glass"><p>{r.text[lang]}</p><p className="fine"><b>{r.scam ? <T en="It is a scam. " ms="Ia penipuan. " /> : <T en="It is genuine. " ms="Ia tulen. " />}</b>{r.why[lang]}</p></li>)}</ul>
          <div className="pair"><button type="button" className="button main" onClick={start} data-track="practice again"><T en="Play again" ms="Main lagi" /></button><button type="button" className="button" onClick={share} data-track="practice share"><T en="Challenge a friend" ms="Cabar kawan" /></button><Link className="button" href="/scams" data-track="guide from practice"><T en="Scam guide" ms="Panduan penipuan" /></Link></div>
          <p className="fine" aria-live="polite">{shared && <T en="Copied. Paste it in a chat." ms="Disalin. Tampal dalam sembang." />}</p></>
        : <><p className="count"><T en={`Message ${at + 1} of ${round.length}`} ms={`Mesej ${at + 1} daripada ${round.length}`} /></p><div className="use" aria-hidden="true"><i style={{ width: `${((at + (answered ? 1 : 0)) / round.length) * 100}%` }} /></div>
          <h1 ref={head} tabIndex={-1} className={answered ? "" : "ask-it"}>{!answered ? <T en="Scam or not?" ms="Penipuan atau tidak?" /> : said[at] === now.scam ? <T en="That’s right" ms="Betul" /> : <T en="Not this time" ms="Bukan kali ini" />}</h1>
          <p className="said">{now.text[lang]}</p>
          {!answered ? <div className="choose"><button type="button" className="button danger" onClick={() => setSaid([...said, true])} data-track="practice scam"><T en="Scam" ms="Penipuan" /></button><button type="button" className="button" onClick={() => setSaid([...said, false])} data-track="practice fine"><T en="Looks genuine" ms="Nampak tulen" /></button></div>
            : <><p className={`verdict-line ${now.scam ? "bad" : ""}`}><b>{now.scam ? <T en="It is a scam." ms="Ia penipuan." /> : <T en="It is genuine." ms="Ia tulen." />}</b> {now.why[lang]}</p><div className="pair"><button type="button" className="button main" onClick={() => setAt(at + 1)} data-track="practice next">{at + 1 < round.length ? <T en="Next message" ms="Mesej seterusnya" /> : <T en="See my result" ms="Lihat keputusan saya" />}</button></div></>}</>}
    </div></section>
  );
}
