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

/** Dark is the default. The choice is remembered in this browser only; a small script in the page head applies it before anything is drawn. */
export function ThemeSwitch() {
  const { lang } = useLang(), [light, setLight] = useState(false);
  useEffect(() => setLight(document.documentElement.dataset.theme === "light"), []);
  const flip = () => { const l = !light; setLight(l); document.documentElement.dataset.theme = l ? "light" : "dark"; try { localStorage.setItem("scamshield-theme", l ? "light" : "dark"); } catch { /* lasts until the page closes */ } };
  return <button type="button" className="theme" role="switch" aria-checked={light} aria-label={lang === "ms" ? "Tema cerah" : "Light theme"} onClick={flip} data-track="theme">
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">{light ? <><circle cx="12" cy="12" r="4" /><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" /></> : <path d="M20.5 14.2A8.5 8.5 0 1 1 9.8 3.5a7 7 0 0 0 10.7 10.7z" />}</svg>
  </button>;
}
