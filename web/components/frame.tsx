"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useState } from "react";
import { Icon } from "./icons";
import { LangSwitch, T, ThemeSwitch, useLang } from "./lang";

export function Shield({ size = 34 }: { size?: number }) {
  return <svg width={size} height={size * 1.16} viewBox="0 0 100 116" aria-hidden="true">
    <defs><linearGradient id="sf" x1="0" y1="0" x2=".5" y2="1"><stop offset="0" stopColor="#CFE0FF" /><stop offset=".45" stopColor="#4C8BFF" /><stop offset="1" stopColor="#0B5FFF" /></linearGradient><linearGradient id="sp" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#1A3FD6" /><stop offset="1" stopColor="#0A1C8C" /></linearGradient><linearGradient id="sl" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stopColor="#FFFFFF" /><stop offset="1" stopColor="#9CC0FF" /></linearGradient></defs>
    <path fill="url(#sf)" d="M50 2C64 13 80 20 97 22c3 40-12 72-47 92C15 94 0 62 3 22 20 20 36 13 50 2z" /><path fill="url(#sp)" d="M50 15c11 8 23 13 36 15.500 1 30-10 54-36 70.500C24 84.500 13 60.500 14 30.500 27 28 39 23 50 15z" />
    <path fill="none" stroke="url(#sl)" strokeWidth="7.500" d="M38 54v-9a12 12 0 0 1 24 0v9" /><rect x="30" y="52" width="40" height="32" rx="6" fill="url(#sl)" /><path fill="#0A1C8C" d="M50 61a5 5 0 0 1 2.600 9.300l1.400 7.200h-8l1.400-7.200A5 5 0 0 1 50 61z" />
  </svg>;
}
const LINKS = [["/", "Checker", "Penyemak"], ["/scams", "Scam guide", "Panduan penipuan"], ["/practice", "Practice", "Latihan"], ["/download", "Get the app", "Dapatkan aplikasi"], ["/plans", "Plans", "Pelan"], ["/contact", "Contact", "Hubungi kami"]] as const;

export function Header() {
  const { isSignedIn } = useAuth(), path = usePathname(), { lang } = useLang(), [open, setOpen] = useState(false);
  useEffect(() => setOpen(false), [path]);
  useEffect(() => { if (!open) return; const esc = (e: KeyboardEvent) => e.key === "Escape" && setOpen(false); addEventListener("keydown", esc); return () => removeEventListener("keydown", esc); }, [open]);
  return (
    <header className="top"><div className="wrap">
      <Link href="/" className="brand" aria-label="ScamShield AI" data-track="logo"><Shield size={30} /><span>ScamShield<i> AI</i></span></Link>
      <nav id="menu" aria-label={lang === "ms" ? "Utama" : "Main"} className={open ? "open" : ""}>
        {LINKS.map(([to, en, ms]) => <Link key={to} href={to} aria-current={path === to ? "page" : undefined} onClick={() => setOpen(false)} data-track={`nav ${en.toLowerCase()}`}><T en={en} ms={ms} /></Link>)}
        <div className="menu-theme"><T en="Light or dark" ms="Cerah atau gelap" /><ThemeSwitch /></div>
      </nav>
      <div className="tools"><LangSwitch /><ThemeSwitch />
        <Link href={isSignedIn ? "/account" : "/sign-in"} className="button main" data-track={isSignedIn ? "nav account" : "nav sign in"}>{isSignedIn ? <T en="Account" ms="Akaun" /> : <T en="Sign in" ms="Log masuk" />}</Link>
        <button type="button" className="burger" aria-expanded={open} aria-controls="menu" aria-label={lang === "ms" ? "Menu" : "Menu"} onClick={() => setOpen(!open)} data-track="menu"><Icon name={open ? "close" : "menu"} /></button></div>
    </div></header>
  );
}
export function Footer({ address }: { address: string }) {
  return (
    <footer className="foot"><div className="wrap">
      <div><p className="brand"><Shield size={30} /><span>ScamShield<i> AI</i></span></p><p><T en="A prototype for the Global Innovation Hackathon Malaysia 2027. It is not run by the police, a bank or the government." ms="Prototaip untuk Global Innovation Hackathon Malaysia 2027. Ia tidak dikendalikan oleh polis, bank atau kerajaan." /></p>
        <p className="address"><T en="Our only address is " ms="Satu-satunya alamat kami ialah " /><b>{address}</b><br />© 2026 ScamShield AI</p></div>
      <nav aria-label="Footer">
        <Link href="/" data-track="footer checker"><T en="Checker" ms="Penyemak" /></Link><Link href="/scams" data-track="footer guide"><T en="Scam guide" ms="Panduan penipuan" /></Link><Link href="/practice" data-track="footer practice"><T en="Practice" ms="Latihan" /></Link><Link href="/download" data-track="footer app"><T en="Android app" ms="Aplikasi Android" /></Link><Link href="/plans" data-track="footer plans"><T en="Plans" ms="Pelan" /></Link><Link href="/contact" data-track="footer contact"><T en="Contact" ms="Hubungi kami" /></Link><Link href="/privacy" data-track="footer privacy"><T en="Privacy" ms="Privasi" /></Link><Link href="/terms" data-track="footer terms"><T en="Terms" ms="Terma" /></Link>
        <button type="button" onClick={() => window.dispatchEvent(new Event("ask-statistics"))}><T en="Statistics choice" ms="Pilihan statistik" /></button>
      </nav>
    </div></footer>
  );
}
