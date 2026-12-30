"use client";
import { useCallback, useEffect, useRef, useState } from "react";
import type { Lang } from "@/components/lang";

/** Where mmBERT is: not asked for yet, offered first, on its way, reading, or not possible here. */
export type Stage = "" | "ask" | "loading" | "ready" | "failed" | "small";
const MB = 156, TRY = "mm-trying";
const T = {
  loading: { en: "The small model answered first. mmBERT, the stronger one, is on its way:", ms: "Model kecil menjawab dahulu. mmBERT, yang lebih kuat, sedang dimuat turun:" }, of: { en: `of ${MB} MB. This happens once.`, ms: `daripada ${MB} MB. Ini berlaku sekali sahaja.` }, start: { en: "mmBERT is starting.", ms: "mmBERT sedang dimulakan." }, stop: { en: "Stop", ms: "Hentikan" },
  ask: { en: `The small model gave this answer. mmBERT is stronger and also works in your browser, but it is a ${MB} MB download, once.`, ms: `Model kecil memberikan jawapan ini. mmBERT lebih kuat dan juga berfungsi dalam pelayar anda, tetapi ia muat turun ${MB} MB, sekali sahaja.` }, get: { en: "Use mmBERT", ms: "Guna mmBERT" },
  was: { en: "The small model had said", ms: "Model kecil memberi" }, ready: { en: "mmBERT read this on your device.", ms: "mmBERT membaca ini pada peranti anda." }, failed: { en: "mmBERT could not start here, so the small model answered.", ms: "mmBERT tidak dapat dimulakan di sini, jadi model kecil yang menjawab." }, again: { en: "Try again", ms: "Cuba lagi" },
  small: { en: "mmBERT needs more memory than this device gives a web page, so the small model answered.", ms: "mmBERT memerlukan lebih banyak memori daripada yang diberikan oleh peranti ini kepada laman web, jadi model kecil yang menjawab." },
};
const store = { get: () => { try { return localStorage.getItem(TRY); } catch { return null; } }, set: (on: boolean) => { try { if (on) localStorage.setItem(TRY, "1"); else localStorage.removeItem(TRY); } catch { /* private window */ } } };
/** Computers get mmBERT by themselves. Phones do on Wi-Fi, when the browser can tell; otherwise the person decides, because 156 MB can cost money. */
function plan(): "auto" | "ask" | "small" {
  const n = navigator as Navigator & { connection?: { saveData?: boolean; type?: string }; deviceMemory?: number }, c = n.connection, apple = /iPhone|iPad|iPod/.test(n.userAgent) || (/Macintosh/.test(n.userAgent) && n.maxTouchPoints > 1);
  if (apple || (n.deviceMemory ?? 8) < 4) return "small";   // iPhones and iPads close a page that takes this much memory
  if (store.get() || c?.saveData || c?.type === "cellular") return "ask";   // the last try never ended, so the page may have been closed by it
  const hand = /Android|Mobile/.test(n.userAgent) || matchMedia("(pointer: coarse)").matches;   // a phone that asks for the desktop site calls itself a computer
  return !hand || c?.type === "wifi" || c?.type === "ethernet" ? "auto" : "ask";
}
/** [engine] gives the worker that checks. [again] is called once mmBERT can read, to look at the shown message again. */
export function useStronger(engine: () => Worker, again: () => void) {
  const [stage, setStage] = useState<Stage>(""), [got, setGot] = useState(0), heard = useRef<Worker | null>(null), redo = useRef(again);
  useEffect(() => { redo.current = again; });
  const hear = useCallback(() => {
    const w = engine();
    if (heard.current === w) return w;
    heard.current = w;
    w.addEventListener("message", (e: MessageEvent) => {
      const b = e.data.big;
      if (b === "loading") setGot(e.data.got);
      else if (b === "ready") { store.set(false); setStage("ready"); redo.current(); }
      else if (b === "failed") { store.set(false); setStage("failed"); }
      else if (b === "stopped") { store.set(false); setStage("ask"); }
      else if (b === "kept" && e.data.yes) { store.set(true); setStage("loading"); w.postMessage({ big: "load" }); }
    });
    return w;
  }, [engine]);
  const load = useCallback(() => { const w = hear(); store.set(true); setGot(0); setStage("loading"); w.postMessage({ big: "load" }); }, [hear]);
  return {
    stage, got, load, stop: () => heard.current?.postMessage({ big: "stop" }),
    /** Someone is about to check something. A model that is already here costs nothing to start. */
    near: () => { const w = hear(); if (stage === "" && plan() !== "small" && !store.get()) w.postMessage({ big: "kept" }); },
    /** Someone checked words. */
    wanted: () => { if (stage !== "") return; const p = plan(); if (p === "auto") load(); else setStage(p); },
    /** The worker was closed, so mmBERT went with it. */
    lost: () => { heard.current = null; store.set(false); setStage("failed"); },
  };
}
/** [was] is the small model's score, when mmBERT came to another one for the same message. */
export function Stronger({ s, lang, used, was }: { s: ReturnType<typeof useStronger>; lang: Lang; used: boolean; was: number | null }) {
  const mb = Math.min(MB, Math.round(s.got / 1e6));
  if (s.stage === "loading") return <div className="stronger"><p className="fine">{s.got < 156e6 ? <>{T.loading[lang]} {mb} {T.of[lang]}</> : T.start[lang]}</p><progress max={MB} value={mb} aria-label="mmBERT" /><button type="button" onClick={s.stop} data-track="mmbert stop">{T.stop[lang]}</button></div>;
  if (s.stage === "ask") return <div className="stronger"><p className="fine">{T.ask[lang]}</p><button type="button" className="button" onClick={s.load} data-track="mmbert get">{T.get[lang]}</button></div>;
  if (s.stage === "failed") return <div className="stronger"><p className="fine">{T.failed[lang]}</p><button type="button" onClick={s.load} data-track="mmbert again">{T.again[lang]}</button></div>;
  if (s.stage === "small") return <p className="fine stronger">{T.small[lang]}</p>;
  return used ? <p className="fine stronger" aria-live="polite">{T.ready[lang]}{was !== null && ` ${T.was[lang]} ${was}.`}</p> : null;
}
