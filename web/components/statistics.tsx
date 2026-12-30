"use client";
import { usePathname } from "next/navigation";
import type { PostHog } from "posthog-js";
import { useEffect, useRef, useState } from "react";
import { T } from "./lang";

const KEY = "scamshield-statistics", TOKEN = process.env.NEXT_PUBLIC_POSTHOG_KEY;
const saved = () => { try { return localStorage.getItem(KEY); } catch { return null; } };

/**
 * PostHog, only after someone says yes. We send which page was opened and the name of the button pressed (its data-track name).
 * Automatic capture and recordings are off, so nothing typed, pasted or shown in a result can be picked up by accident.
 The question sits in the page, under everything else, so it never covers a result.
 */
export function Statistics() {
  const [ask, setAsk] = useState(false), [on, setOn] = useState(false);
  const hog = useRef<PostHog | null>(null), box = useRef<HTMLElement>(null), path = usePathname();

  useEffect(() => {
    if (!TOKEN) return;
    const s = saved();
    setOn(s === "yes"); setAsk(s === null);
    const again = () => { setAsk(true); requestAnimationFrame(() => box.current?.scrollIntoView({ block: "center" })); };
    window.addEventListener("ask-statistics", again);
    return () => window.removeEventListener("ask-statistics", again);
  }, []);
  useEffect(() => {
    if (!on) return;
    let live = true;
    const click = (e: MouseEvent) => { const name = (e.target as Element | null)?.closest?.("[data-track]")?.getAttribute("data-track"); if (name) hog.current?.capture("clicked", { name }); };
    import("posthog-js").then(({ default: p }) => {
      if (!live) return;
      p.init(TOKEN!, { api_host: "https://eu.i.posthog.com", ui_host: "https://eu.posthog.com", autocapture: false, capture_pageview: false, capture_pageleave: false, disable_session_recording: true, disable_surveys: true, capture_heatmaps: false, capture_dead_clicks: false, capture_exceptions: false, capture_performance: false, advanced_disable_flags: true, person_profiles: "never", persistence: "localStorage",
        before_send: (e) => { if (e) for (const k of ["$current_url", "$referrer", "$initial_current_url", "$session_entry_url", "$session_entry_referrer"]) { const v = e.properties?.[k]; if (typeof v === "string") e.properties[k] = v.split(/[?#]/)[0]; } return e; } });
      p.opt_in_capturing({ captureEventName: null });
      hog.current = p;
      p.capture("$pageview");
      document.addEventListener("click", click, true);
    });
    return () => { live = false; document.removeEventListener("click", click, true); };
  }, [on]);
  useEffect(() => { hog.current?.capture("$pageview"); }, [path]);

  const choose = (yes: boolean) => {
    try { localStorage.setItem(KEY, yes ? "yes" : "no"); } catch { /* asked again next time */ }
    if (!yes && hog.current) { hog.current.opt_out_capturing(); hog.current.reset(); hog.current = null; }
    setOn(yes); setAsk(false);
  };
  if (!ask) return null;
  return (
    <section ref={box} className="ask" aria-label="Statistics"><div className="wrap">
      <p><T en="May we count which pages and buttons people use? We never see what you paste." ms="Bolehkah kami mengira halaman dan butang yang digunakan orang? Kami tidak pernah melihat apa yang anda tampal." /> <a href="/privacy#statistics"><T en="Details" ms="Butiran" /></a></p>
      <div><button type="button" className="button small" onClick={() => choose(false)}><T en="No, thanks" ms="Tidak, terima kasih" /></button><button type="button" className="button small" onClick={() => choose(true)}><T en="Yes, that’s fine" ms="Ya, boleh" /></button></div>
    </div></section>
  );
}
