"use client";
import { createContext, useContext, useEffect, useState } from "react";

export type Lang = "en" | "ms";
const KEY = "scamshield-language";
const Ctx = createContext<{ lang: Lang; setLang: (l: Lang) => void }>({ lang: "en", setLang: () => {} });
export const useLang = () => useContext(Ctx);

/** One choice for the whole site, remembered in this browser only. */
export function LangProvider({ children }: { children: React.ReactNode }) {
  const [lang, set] = useState<Lang>("en");
  useEffect(() => { try { if (localStorage.getItem(KEY) === "ms") set("ms"); } catch { /* stays English */ } }, []);
  useEffect(() => { document.documentElement.lang = lang; }, [lang]);
  const setLang = (l: Lang) => { set(l); try { localStorage.setItem(KEY, l); } catch { /* lasts until the page closes */ } };
  return <Ctx.Provider value={{ lang, setLang }}>{children}</Ctx.Provider>;
}
/** Shows the text in the chosen language. */
export function T({ en, ms }: { en: React.ReactNode; ms: React.ReactNode }) {
  return <>{useLang().lang === "ms" ? ms : en}</>;
}
export function LangSwitch() {
  const { lang, setLang } = useLang();
  return <div className="langs" role="group" aria-label="Language, bahasa">{(["en", "ms"] as const).map((l) => <button key={l} type="button" lang={l} aria-label={l === "en" ? "English" : "Bahasa Melayu"} aria-pressed={lang === l} data-track={`language ${l}`} onClick={() => setLang(l)}>{l === "en" ? "EN" : "BM"}</button>)}</div>;
}
