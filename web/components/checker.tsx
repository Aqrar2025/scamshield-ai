"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";
import type { View } from "@/lib/view";

type Lang = "en" | "ms";
const PARTS: Record<string, { en: string; ms: string }> = {
  language: { en: "Wording", ms: "Ayat" }, rules: { en: "Warning signs", ms: "Tanda amaran" }, link: { en: "Link", ms: "Pautan" }, number: { en: "Number", ms: "Nombor" }, scamai: { en: "scam.ai", ms: "scam.ai" },
};
const T = {
  estimate: { en: "An estimate from patterns, not proof of a scam.", ms: "Anggaran daripada corak, bukan bukti penipuan." },
  safe: { en: "Nothing stood out. That is not a promise that it is safe.", ms: "Tiada yang ketara. Ini bukan jaminan ia selamat." },
  why: { en: "Why", ms: "Sebab" }, todo: { en: "What to do", ms: "Apa perlu dibuat" }, of: { en: "out of 100", ms: "daripada 100" },
  sent: { en: "Already paid or shared a code? Call your bank, then 997.", ms: "Sudah bayar atau kongsi kod? Hubungi bank anda, kemudian 997." },
  more: { en: "more signs", ms: "tanda lagi" },
};
const SAMPLES: [string, string][] = [
  ["Bank link", "Maybank2u: Akaun anda telah digantung. Sila sahkan maklumat anda dalam 24 jam di http://maybank2u-secure.top/login atau akaun akan ditutup."],
  ["Family emergency", "Hi mum, this is my new number, my phone broke. I need to pay a bill urgently today, can you transfer RM1,500 to my friend's account? Please don't call, I'm in a meeting."],
  ["Ordinary message", "Hi, dinner at 7pm tomorrow at mum's place? I can bring the rice and fruit."],
];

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
  return <p className="said" dir="auto">{out}</p>;
}

function Result({ view, lang, setLang, children }: { view: View; lang: Lang; setLang: (l: Lang) => void; children?: React.ReactNode }) {
  const { result: r } = view, score = Math.round(r.score);
  const parts = Object.entries(r.contributions).filter(([, v]) => v >= .5);
  const signs = r.indicators.filter((i) => i.status !== "info" || r.level === "low"), first = signs.slice(0, 4), rest = signs.slice(4);
  const sign = (i: (typeof signs)[number]) => <li key={i.id}><strong>{i.title[lang]}</strong><span>{i.why[lang]}</span></li>;
  return (
    <div className={`result ${r.level}`} lang={lang}>
      <div className="verdict">
        <p className="score"><b>{score}</b> <span>{T.of[lang]}</span></p>
        <div><p className="level">{view.level[lang]}</p>{r.category !== "none" && <p>{view.category[lang]}</p>}</div>
        <div className="langs" role="group" aria-label="Language of the result">
          {(["en", "ms"] as const).map((l) => <button key={l} type="button" aria-pressed={lang === l} onClick={() => setLang(l)}>{l === "en" ? "English" : "Melayu"}</button>)}
        </div>
      </div>
      {parts.length > 0 && <>
        <div className="bar" aria-hidden="true"><div style={{ width: `${Math.max(score, 1)}%` }}>{parts.map(([k, v]) => <i key={k} className={k} style={{ flexGrow: v }} />)}</div></div>
        <ul className="parts">{parts.map(([k, v]) => <li key={k} className={k}>{PARTS[k]?.[lang] ?? k} <b>{Math.round(v)}</b></li>)}</ul>
      </>}
      <Marked view={view} />
      {first.length > 0 && <><h3>{T.why[lang]}</h3><ul className="signs">{first.map(sign)}</ul>
        {rest.length > 0 && <details><summary data-track="more signs">{rest.length} {T.more[lang]}</summary><ul className="signs">{rest.map(sign)}</ul></details>}</>}
      {view.actions.length > 0 && <><h3>{T.todo[lang]}</h3><ul className="todo">{view.actions.slice(0, 4).map((a) => <li key={a.en}>{a[lang]}</li>)}</ul></>}
      {(r.level === "critical" || r.level === "high") && <p className="urgent"><a href="tel:997" data-track="call 997">{T.sent[lang]}</a></p>}
      <p className="fine">{r.level === "low" ? T.safe[lang] : T.estimate[lang]}</p>
      {children}
    </div>
  );
}

export function Checker({ example, children }: { example: View; children: React.ReactNode }) {
  const { isSignedIn } = useAuth();
  const [text, setText] = useState(""), [view, setView] = useState<View>(example), [mine, setMine] = useState(false), [lang, setLang] = useState<Lang>("en");
  const [busy, setBusy] = useState<"" | "check" | "opinion">(""), [note, setNote] = useState(""), [opinion, setOpinion] = useState("");
  const worker = useRef<Worker | null>(null), turn = useRef(0), box = useRef<HTMLTextAreaElement>(null), out = useRef<HTMLDivElement>(null);
  useEffect(() => () => worker.current?.terminate(), []);

  const engine = () => (worker.current ??= new Worker("/engine.js", { type: "module" }));
  const run = (message: Record<string, unknown>) => new Promise<View>((ok, no) => {
    const id = ++turn.current, w = engine();
    const done = () => { clearTimeout(t); w.removeEventListener("message", hear); w.removeEventListener("error", bad); };
    const bad = () => { done(); worker.current = null; w.terminate(); no(new Error("engine")); };
    const hear = (e: MessageEvent) => { if (e.data.id !== id) return; done(); if (e.data.failed) no(new Error("engine")); else ok(e.data.view); };
    const t = setTimeout(bad, 30_000);
    w.addEventListener("message", hear); w.addEventListener("error", bad); w.postMessage({ id, ...message });
  });
  async function check(content: string) {
    if (busy) return;
    if (!content.trim()) { setNote("Paste a message, link or phone number first."); box.current?.focus(); return; }
    setBusy("check"); setNote(""); setOpinion("");
    try {
      setView(await run({ content })); setMine(true);
      requestAnimationFrame(() => { if (out.current && out.current.getBoundingClientRect().top > innerHeight * .6) out.current.scrollIntoView({ block: "start", behavior: matchMedia("(prefers-reduced-motion: reduce)").matches ? "auto" : "smooth" }); });
    } catch { setNote("The checker did not load. Check your connection, then try again."); }
    setBusy("");
  }
  async function second() {
    setBusy("opinion"); setOpinion("Asking scam.ai. This can take up to a minute.");
    try {
      const a = await fetch("/api/opinion", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ kind: view.kind, content: view.content, language: lang }) }), d = await a.json();
      if (!a.ok) setOpinion(d.message ?? "That did not work. Please try again.");
      else { setView(await run({ content: view.content, kind: view.kind, result: d.result })); setOpinion(`scam.ai has answered. You have ${d.left} second ${d.left === 1 ? "opinion" : "opinions"} left this month.`); }
    } catch { setOpinion("That did not work. Please try again."); }
    setBusy("");
  }
  const asked = view.result.indicators.some((i) => i.source === "scamai");
  return (
    <div className="checker">
      <div className="ask-side"><div className="lead">{children}</div>
      <form onSubmit={(e) => { e.preventDefault(); check(text); }}>
        <label htmlFor="paste">Message, link or phone number</label>
        <textarea id="paste" ref={box} value={text} maxLength={10_000} rows={5} placeholder="Paste it here" aria-describedby="paste-note paste-private" onFocus={engine} onChange={(e) => { setText(e.target.value); setNote(""); }} />
        <p id="paste-note" className="problem" aria-live="polite">{note}</p>
        <button className="button main" data-track="check">{busy === "check" ? "Checking" : "Check it"}</button>
        <p id="paste-private" className="fine">It is checked inside your browser and is not sent to us.</p>
        <div className="samples"><span>Or try one:</span>{SAMPLES.map(([name, s]) => <button key={name} type="button" data-track={`sample ${name.toLowerCase()}`} onClick={() => { setText(s); check(s); }}>{name}</button>)}</div>
      </form></div>
      <div ref={out} className="sheet" aria-busy={busy === "check"}>
        <p className="which" aria-live="polite">{mine ? <>Your result<span className="hidden">: {view.level.en}, {Math.round(view.result.score)} out of 100</span></> : "Example: a prize message in Malay"}</p>
        <Result view={view} lang={lang} setLang={setLang}>
          {mine && view.kind !== "qr" && !asked && <div className="second">
            <p><strong>Want a second opinion?</strong> This sends the text to our server and to scam.ai. Card, IC and account numbers and one-time codes are blanked before scam.ai sees them.</p>
            {isSignedIn ? <button type="button" className="button" onClick={second} disabled={busy !== ""} data-track="second opinion">{busy === "opinion" ? "Asking" : "Ask scam.ai"}</button> : <Link className="button" href="/sign-up" data-track="second opinion sign up">Create a free account</Link>}
          </div>}
          <p className="fine" aria-live="polite">{opinion}</p>
        </Result>
      </div>
    </div>
  );
}
