"use client";
import { useEffect, useState } from "react";
import { Icon } from "./icons";
import { useLang } from "./lang";

const KEY = "scamshield-notice";
/** A notice from the owner, at the top of every page until it ends or is closed. */
export function Notice() {
  const { lang } = useLang(), [n, setN] = useState<{ id: string; en: string; ms: string } | null>(null);
  useEffect(() => { fetch("/api/notice").then((r) => r.json()).then((d) => { try { if (d.notice && localStorage.getItem(KEY) === String(d.notice.id)) return; } catch { /* shown */ } setN(d.notice ?? null); }).catch(() => {}); }, []);
  if (!n) return null;
  return <aside className="from-us" aria-label={lang === "ms" ? "Notis" : "Notice"}><div className="wrap"><p>{n[lang]}</p>
    <button type="button" aria-label={lang === "ms" ? "Tutup notis" : "Close the notice"} onClick={() => { try { localStorage.setItem(KEY, String(n.id)); } catch { /* back on the next page */ } setN(null); }}><Icon name="close" /></button></div></aside>;
}
