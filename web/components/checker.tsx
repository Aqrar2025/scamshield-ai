"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { type Lang, useLang } from "@/components/lang";
import { Shield } from "@/components/frame";
import { Detailed } from "@/components/detailed";
import { change, SaveOffer } from "@/components/save-offer";
import { Stronger, useStronger } from "@/components/stronger";
import type { View } from "@/lib/view";

type Say = { en: string; ms: string };
const PARTS: Record<string, Say> = {
  language: { en: "Wording", ms: "Ayat" }, rules: { en: "Warning signs", ms: "Tanda amaran" }, link: { en: "Link", ms: "Pautan" }, number: { en: "Number", ms: "Nombor" }, scamai: { en: "scam.ai", ms: "scam.ai" },
};
const T = {
  label: { en: "Message, link or phone number", ms: "Mesej, pautan atau nombor telefon" }, here: { en: "Paste it here", ms: "Tampal di sini" }, paste: { en: "Paste", ms: "Tampal" }, clear: { en: "Clear", ms: "Kosongkan" },
  check: { en: "Check it", ms: "Semak" }, checking: { en: "Checking", ms: "Sedang menyemak" }, local: { en: "It is checked inside your browser and is not sent to us.", ms: "Ia disemak dalam pelayar anda dan tidak dihantar kepada kami." }, tryOne: { en: "Or try one:", ms: "Atau cuba:" },
  empty: { en: "Paste a message, link or phone number first.", ms: "Tampal mesej, pautan atau nombor telefon dahulu." }, blocked: { en: "Your browser did not allow it. Press and hold the box, then choose Paste.", ms: "Pelayar anda tidak membenarkannya. Tekan lama pada kotak, kemudian pilih Tampal." },
  broken: { en: "The checker did not load. Check your connection, then try again.", ms: "Penyemak tidak dapat dimuatkan. Periksa sambungan anda, kemudian cuba lagi." },
  wallet: { en: "ScamShield cannot check crypto wallet addresses. Paste the message that came with it instead. Be careful: crypto that you send cannot be called back.", ms: "ScamShield tidak dapat menyemak alamat dompet kripto. Tampal mesej yang disertakan bersamanya. Berhati-hati: kripto yang telah dihantar tidak boleh ditarik balik." },
  email: { en: "ScamShield cannot check an email address on its own. Paste the text of the email instead.", ms: "ScamShield tidak dapat menyemak alamat e-mel semata-mata. Tampal kandungan e-mel itu." },
  yours: { en: "Your result", ms: "Keputusan anda" }, of: { en: "out of 100", ms: "daripada 100" },
  estimate: { en: "An estimate from patterns, not proof of a scam.", ms: "Anggaran daripada corak, bukan bukti penipuan." }, safe: { en: "Nothing stood out. That is not a promise that it is safe.", ms: "Tiada apa-apa yang mencurigakan dikesan. Ini bukan jaminan bahawa ia selamat." },
  why: { en: "Why", ms: "Sebab" }, todo: { en: "What to do", ms: "Apa yang perlu dibuat" }, more: { en: "more signs", ms: "tanda lagi" }, one: { en: "more sign", ms: "tanda lagi" }, sent: { en: "Already paid or shared a code? Call your bank, then 997.", ms: "Sudah membayar atau berkongsi kod? Hubungi bank anda, kemudian 997." },
  mule: { en: "Check it on Semak Mule", ms: "Semak di Semak Mule" }, muleNote: { en: "Semak Mule is the police list of reported numbers and accounts. It opens in a new tab.", ms: "Semak Mule ialah senarai polis bagi nombor dan akaun yang pernah dilaporkan. Ia dibuka dalam tab baharu." }, abroad: { en: "Semak Mule only holds Malaysian numbers, so it cannot help with this one.", ms: "Semak Mule hanya menyimpan nombor Malaysia, jadi ia tidak dapat membantu bagi nombor ini." }, noScore: { en: "No score is given", ms: "Tiada skor diberikan" },
  right: { en: "Was this right?", ms: "Adakah ini betul?" }, yes: { en: "Yes", ms: "Ya" }, high: { en: "Too high, it’s genuine", ms: "Terlalu tinggi, ia tulen" }, low: { en: "Too low, it’s a scam", ms: "Terlalu rendah, ia penipuan" },
  copy: { en: "Copy a summary", ms: "Salin ringkasan" }, copied: { en: "Copied. It leaves out the message itself, so no private details go with it.", ms: "Disalin. Mesej itu sendiri tidak disertakan, jadi tiada butiran peribadi yang turut dikongsi." }, noCopy: { en: "Your browser did not allow copying.", ms: "Pelayar anda tidak membenarkan teks disalin." },
  saved: { en: "The date, type and result are in your account. The text is not.", ms: "Tarikh, jenis dan keputusan ada dalam akaun anda. Teksnya tidak disimpan." }, see: { en: "See your account", ms: "Lihat akaun anda" },
  second: { en: "Want a second opinion?", ms: "Mahu pendapat kedua?" }, sends: { en: "This sends the text to our server and to scam.ai. Card, IC and account numbers and one-time codes are blanked before scam.ai sees them.", ms: "Teks ini akan dihantar ke pelayan kami dan ke scam.ai. Nombor kad, IC dan akaun serta kod sekali guna disembunyikan sebelum teks itu dilihat oleh scam.ai." },
  ask: { en: "Ask scam.ai", ms: "Tanya scam.ai" }, asking: { en: "Asking", ms: "Sedang bertanya" }, free: { en: "Create a free account", ms: "Buka akaun percuma" }, wait: { en: "Asking scam.ai. This can take up to a minute.", ms: "Sedang mendapatkan pendapat scam.ai. Ini mungkin mengambil masa sehingga seminit." }, failed: { en: "That did not work. Please try again.", ms: "Tidak berjaya. Sila cuba lagi." },
} satisfies Record<string, Say>;
const SAMPLES: [Say, string][] = [
  [{ en: "Bank link", ms: "Pautan bank" }, "Maybank2u: Akaun anda telah digantung. Sila sahkan maklumat anda dalam 24 jam di http://maybank2u-secure.top/login atau akaun akan ditutup."],
  [{ en: "Family emergency", ms: "Kecemasan keluarga" }, "Hi mum, this is my new number, my phone broke. I need to pay a bill urgently today, can you transfer RM1,500 to my friend's account? Please don't call, I'm in a meeting."],
  [{ en: "Ordinary message", ms: "Mesej biasa" }, "Hi, dinner at 7pm tomorrow at mum's place? I can bring the rice and fruit."],
];

/** Each level has its own shape as well as its own colour and words. Low is an "i", never a tick, because low does not mean safe. */
function LevelIcon({ level }: { level: string }) {
  const shape = level === "low" ? <><circle cx="12" cy="12" r="10" /><path d="M12 11v6M12 7.2v.1" /></> : level === "caution" ? <><path d="M12 3 22 20.5H2z" /><path d="M12 10v4.5M12 17.4v.1" /></> : <><path d="M8 2h8l6 6v8l-6 6H8l-6-6V8z" /><path d="M12 7v6M12 16.8v.1" /></>;
  return <svg className="mark" width="30" height="30" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{shape}</svg>;
}
function Marked({ view }: { view: View }) {
  const { content, result } = view, out: React.ReactNode[] = [];
  let at = 0;
  for (const h of [...result.highlights].sort((a, b) => a.start - b.start || b.end - a.end)) {
    if (h.start < at) continue;
    let end = h.end;
    while (/[\p{L}\p{N}]/u.test(content[end - 1] ?? "") && /[\p{L}\p{N}]/u.test(content[end] ?? "")) end++;   // never stop in the middle of a word or number
    out.push(content.slice(at, h.start), <mark key={h.start}>{content.slice(h.start, end)}</mark>);
    at = end;
  }
  out.push(content.slice(at));
  return <p className="said" dir="auto" lang="und" tabIndex={0}>{out}</p>;
}

function Result({ view, lang, top, children }: { view: View; lang: Lang; top?: React.ReactNode; children?: React.ReactNode }) {
  const { result: r } = view, score = Math.round(r.score);
  const parts = Object.entries(r.contributions).filter(([, v]) => v >= .5);
  const signs = r.indicators.filter((i) => i.status !== "info" || r.level === "low"), first = signs.slice(0, 4), rest = signs.slice(4);
  const sign = (i: (typeof signs)[number]) => <li key={i.id}><strong>{i.title[lang]}</strong><span>{i.why[lang]}</span></li>;
  return (
    <div className={`result ${r.level}`}>
      <div className="verdict">
        <p className="score"><b>{score}</b> <span>{T.of[lang]}</span></p>
        <div className="named"><LevelIcon level={r.level} /><div><p className="level">{view.level[lang]}</p>{r.level !== "low" && <p>{r.category !== "none" ? `${view.category[lang]}, ${view.confidence[lang].toLowerCase()}` : view.confidence[lang]}</p>}</div></div>
      </div>
      {parts.length > 0 && <>
        <div className="bar" aria-hidden="true"><div style={{ width: `${Math.max(score, 1)}%` }}>{parts.map(([k, v]) => <i key={k} className={k} style={{ flexGrow: v }} />)}</div></div>
        <ul className="parts">{parts.map(([k, v]) => <li key={k} className={k}>{PARTS[k]?.[lang] ?? k} <b>{Math.round(v)}</b></li>)}</ul>
      </>}
      {top}
      <Marked view={view} />
      {view.actions.length > 0 && <><h2>{T.todo[lang]}</h2><ul className="todo">{view.actions.slice(0, 4).map((a) => <li key={a.en}>{a[lang]}</li>)}</ul></>}
      {(r.level === "critical" || r.level === "high") && <p className="urgent"><a href="tel:997" data-track="call 997">{T.sent[lang]}</a></p>}
      {first.length > 0 && <><h2>{T.why[lang]}</h2><ul className="signs">{first.map(sign)}</ul>
        {rest.length > 0 && <details><summary data-track="more signs">{rest.length} {(rest.length === 1 ? T.one : T.more)[lang]}</summary><ul className="signs">{rest.map(sign)}</ul></details>}</>}
      <p className="fine">{r.level === "low" ? T.safe[lang] : T.estimate[lang]}</p>
      {children}
    </div>
  );
}

/** For what we cannot judge: another language, or a number nobody has listed. Words in place of a number that would look like good news. */
function Told({ view, lang, top, children }: { view: View; lang: Lang; top?: React.ReactNode; children?: React.ReactNode }) {
  const v = view.verdict!, d = view.result.details, home = ["MY", "", undefined].includes(d.region), signs = view.result.indicators.filter((i) => i.id !== "unknown_number" && i.id !== "official_line");
  return (
    <div className="result told">
      <div className="named"><LevelIcon level="low" /><div><p className="level">{v.title[lang]}</p><p>{v.body[lang]}</p></div></div>
      {v.id === "no_record" && (home ? <p className="mule"><a className="button main" href="https://semakmule.rmp.gov.my" target="_blank" rel="noreferrer" data-track="semak mule">{T.mule[lang]}</a><span>{T.muleNote[lang]}</span></p> : <p>{T.abroad[lang]}</p>)}
      {top}
      <Marked view={view} />
      <h2>{T.todo[lang]}</h2><ul className="todo">{view.actions.map((a) => <li key={a.en}>{a[lang]}</li>)}</ul>
      {signs.length > 0 && <><h2>{T.why[lang]}</h2><ul className="signs">{signs.map((i) => <li key={i.id}><strong>{i.title[lang]}</strong><span>{i.why[lang]}</span></li>)}</ul></>}
      {children}
    </div>
  );
}

/** What a person can do with their own result: say it was wrong, or copy it without the message. */
function After({ view, lang }: { view: View; lang: Lang }) {
  const [thanks, setThanks] = useState<Say | null>(null), [copied, setCopied] = useState<Say | null>(null), r = view.result;
  async function answer(a: string) {
    try {
      const x = await fetch("/api/feedback", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ kind: view.kind, level: r.level, score: Math.round(r.score), category: r.category, model: r.model_version, answer: a }) }), d = await x.json();
      setThanks({ en: d.message, ms: d.ms });
    } catch { setThanks(T.failed); }
  }
  async function copy() {
    const lines = [view.verdict ? `ScamShield AI: ${view.verdict.title[lang]}` : `ScamShield AI: ${Math.round(r.score)} ${T.of[lang]}, ${view.level[lang]}${r.category !== "none" ? `, ${view.category[lang]}` : ""}`, ...r.indicators.filter((i) => i.status !== "info").slice(0, 6).map((i) => `- ${i.title[lang]}`), view.verdict ? view.verdict.body[lang] : r.level === "low" ? T.safe[lang] : T.estimate[lang], location.origin];
    try { await navigator.clipboard.writeText(lines.join("\n")); setCopied(T.copied); } catch { setCopied(T.noCopy); }
  }
  return (
    <div className="after">
      {view.verdict ? null : thanks ? <p>{thanks[lang]}</p> : <div className="ask-right"><p>{T.right[lang]}</p><div className="pair">
        <button type="button" className="button small" onClick={() => answer("right")} data-track="result right">{T.yes[lang]}</button>
        {r.level !== "low" && <button type="button" className="button small" onClick={() => answer("too_high")} data-track="result too high">{T.high[lang]}</button>}
        {r.level !== "critical" && <button type="button" className="button small" onClick={() => answer("too_low")} data-track="result too low">{T.low[lang]}</button>}
      </div></div>}
      <button type="button" className="button small" onClick={copy} data-track="copy summary">{T.copy[lang]}</button>
      <p className="fine" aria-live="polite">{copied?.[lang]}</p>
    </div>
  );
}

/** The example, as it looks on a phone. */
export function Phone({ view }: { view: View }) {
  const { lang } = useLang(), r = view.result, parts = Object.entries(r.contributions).filter(([, v]) => v >= .5);
  return (
    <div className="device"><div className="screen">
      <p className="brand"><Shield size={24} /><span>ScamShield<i> AI</i></span></p>
      <div className="glass verdict-card critical"><LevelIcon level={r.level} /><p className="level">{view.level[lang]}</p><p>{view.category[lang]}</p></div>
      <dl className="glass">{parts.map(([k, v]) => <div key={k}><dt><i className={k} />{PARTS[k]?.[lang] ?? k}</dt><dd>+{Math.round(v)}</dd></div>)}<div className="total"><dt>{lang === "ms" ? "Skor risiko" : "Risk score"}</dt><dd>{Math.round(r.score)}<small> / 100</small></dd></div></dl>
    </div></div>
  );
}

export function Checker({ blank, children, art }: { blank: View; children: React.ReactNode; art: React.ReactNode }) {
  const { isSignedIn } = useAuth(), { lang } = useLang();
  const [text, setText] = useState(""), [view, setView] = useState<View>(blank), [mine, setMine] = useState(0), [canPaste, setCanPaste] = useState(false);
  const [busy, setBusy] = useState<"" | "check" | "opinion">(""), [note, setNote] = useState<Say | null>(null), [opinion, setOpinion] = useState<Say | null>(null);
  const [detailed, setDetailed] = useState(false), [saving, setSaving] = useState<"" | "offer" | "saved">(""), current = useRef<{ id: string; at: number } | null>(null);
  const worker = useRef<Worker | null>(null), turn = useRef(0), box = useRef<HTMLTextAreaElement>(null), out = useRef<HTMLDivElement>(null);
  useEffect(() => { setCanPaste(!!navigator.clipboard?.readText); return () => worker.current?.terminate(); }, []);

  const engine = useCallback(() => (worker.current ??= new Worker("/engine.js", { type: "module" })), []);
  // Once mmBERT can read, the message on the screen is read again, unless scam.ai has already had its say on it.
  const [was, setWas] = useState<number | null>(null);
  const strong = useStronger(engine, () => { if (mine && view.kind === "message" && !view.result.indicators.some((i) => i.source === "scamai")) void run({ content: view.content }).then((a) => { if (a.view) { const now = Math.round(a.view.result.score), old = Math.round(view.result.score); setWas(now !== old && !view.verdict ? old : null); setView(a.view); void keep(a.view, false); } }).catch(() => {}); });
  const run = (message: Record<string, unknown>) => new Promise<{ view: View; unknown?: "wallet" | "email" }>((ok, no) => {
    const id = ++turn.current, w = engine();
    const done = () => { clearTimeout(t); w.removeEventListener("message", hear); w.removeEventListener("error", bad); };
    const bad = () => { done(); worker.current = null; w.terminate(); if (strong.stage === "ready" || strong.stage === "loading") strong.lost(); no(new Error("engine")); };
    const hear = (e: MessageEvent) => { if (e.data.id !== id) return; done(); if (e.data.failed) no(new Error("engine")); else ok(e.data); };
    const t = setTimeout(bad, 60_000);
    w.addEventListener("message", hear); w.addEventListener("error", bad); w.postMessage({ id, ...message });
  });
  /** For members: adds the outcome to their account, if they have said yes to that. Until then only the question is asked, and nothing about the check is sent. */
  async function keep(v: View, fresh: boolean) {
    if (!isSignedIn) return;
    if (v.verdict?.id === "unread") { current.current = null; setSaving(""); return; }   // nothing was found out, so there is nothing to list
    if (fresh) { current.current = { id: crypto.randomUUID(), at: Date.now() }; setSaving(""); }
    const c = current.current, s = await change({});
    if (s) setDetailed(s.detailed === true);
    if (!c || !s) return;
    if (s.sync === null) { setSaving("offer"); return; }
    const r = s.sync ? await change({ add: [{ ...c, kind: v.kind, level: v.result.level, score: Math.round(v.result.score), category: v.result.category }] }) : null;
    if (r?.sync && current.current === c) setSaving("saved");
  }
  async function check(content: string) {
    if (busy) return;
    if (!content.trim()) { setNote(T.empty); box.current?.focus(); return; }
    setBusy("check"); setNote(null); setOpinion(null); setWas(null);
    try {
      const a = await run({ content });
      if (a.unknown) setNote(T[a.unknown]);
      else {
        setView(a.view); setMine((n) => n + 1); void keep(a.view, true); if (a.view.kind === "message") strong.wanted();
        requestAnimationFrame(() => { if (out.current && out.current.getBoundingClientRect().top > innerHeight * .6) out.current.scrollIntoView({ block: "start", behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" }); });
      }
    } catch { setNote(T.broken); }
    setBusy("");
  }
  async function paste() {
    strong.near();
    try { const t = (await navigator.clipboard.readText()).slice(0, 10_000); setText(t); setNote(t.trim() ? null : T.empty); box.current?.focus(); } catch { setNote(T.blocked); }
  }
  async function second() {
    setBusy("opinion"); setOpinion(T.wait);
    try {
      const a = await fetch("/api/opinion", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ kind: view.kind, content: view.content, language: lang }) }), d = await a.json();
      if (!a.ok) setOpinion(d.message ? { en: d.message, ms: d.ms } : T.failed);
      else { const v = (await run({ content: view.content, kind: view.kind, result: d.result })).view; setView(v); void keep(v, false); setOpinion({ en: `scam.ai has answered. You have ${d.left} second ${d.left === 1 ? "opinion" : "opinions"} left this month.`, ms: `scam.ai telah menjawab. Baki pendapat kedua anda bulan ini: ${d.left}.` }); }
    } catch { setOpinion(T.failed); }
    setBusy("");
  }
  const Card = view.verdict ? Told : Result, asked = view.result.indicators.some((i) => i.source === "scamai");
  return (
    <div className="checker">
      <div className="ask-side"><div className="lead">{children}</div>
        <form onSubmit={(e) => { e.preventDefault(); check(text); }}>
          <div className="over"><label htmlFor="paste">{T.label[lang]}</label>
            {text ? <button type="button" onClick={() => { setText(""); setNote(null); box.current?.focus(); }} data-track="clear">{T.clear[lang]}</button> : canPaste && <button type="button" onClick={paste} data-track="paste">{T.paste[lang]}</button>}</div>
          <textarea id="paste" ref={box} value={text} maxLength={10_000} rows={5} placeholder={T.here[lang]} aria-describedby="paste-note paste-private" onFocus={strong.near} onChange={(e) => { setText(e.target.value); setNote(null); }} />
          <p id="paste-note" className="problem" aria-live="polite">{note?.[lang]}</p>
          <button className="button main" data-track="check">{busy === "check" ? T.checking[lang] : T.check[lang]}</button>
          <p id="paste-private" className="fine">{T.local[lang]}</p>
          <div className="samples"><span>{T.tryOne[lang]}</span>{SAMPLES.map(([name, s]) => <button key={name.en} type="button" data-track={`sample ${name.en.toLowerCase()}`} onClick={() => { setText(s); check(s); }}>{name[lang]}</button>)}</div>
        </form></div>
      <div ref={out} className="show">{!mine ? art : <div className="sheet" aria-busy={busy === "check"}>
        <p className="which" aria-live="polite">{T.yours[lang]}<span className="hidden">: {view.verdict ? `${view.verdict.title[lang]}. ${T.noScore[lang]}` : `${view.level[lang]}, ${Math.round(view.result.score)} ${T.of[lang]}`}</span></p>
        <Card view={view} lang={lang} top={view.kind === "message" && !asked && <Stronger s={strong} lang={lang} was={was} used={!view.verdict && view.result.model_version.startsWith("mmbert")} />}>
          {isSignedIn && detailed && !view.verdict && <Detailed key={`d${mine}`} view={view} />}
          <After key={mine} view={view} lang={lang} />
          {view.kind !== "qr" && !asked && <div className="second">
            <p><strong>{T.second[lang]}</strong> {T.sends[lang]}</p>
            {isSignedIn ? <button type="button" className="button" onClick={second} disabled={busy !== ""} data-track="second opinion">{busy === "opinion" ? T.asking[lang] : T.ask[lang]}</button> : <Link className="button" href="/sign-up" data-track="second opinion sign up">{T.free[lang]}</Link>}
          </div>}
          <p className="fine" aria-live="polite">{opinion?.[lang]}</p>
          {saving === "offer" && <SaveOffer onAnswer={(yes) => { setSaving(""); if (yes) void keep(view, false); }} />}
          {saving === "saved" && <p className="fine">{T.saved[lang]} <Link href="/account" data-track="see account">{T.see[lang]}</Link></p>}
        </Card>
      </div>}</div>
    </div>
  );
}
