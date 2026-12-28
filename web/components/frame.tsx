"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";
import { LangSwitch, T } from "./lang";

export function Shield({ size = 34 }: { size?: number }) {
  return <svg width={size} height={size} viewBox="28 26 52 58" aria-hidden="true"><path fill="#2F6BFF" d="M54 29l23 7v18c0 14-9 22-23 27-14-5-23-13-23-27V36z" /><path fill="#4FDCF5" d="M54 29l23 7v18c0 14-9 22-23 27z" /><path fill="#071330" d="M42 47h24a2.5 2.5 0 0 1 0 5H42a2.5 2.5 0 0 1 0-5zM42 57h15a2.5 2.5 0 0 1 0 5H42a2.5 2.5 0 0 1 0-5z" /></svg>;
}
export function Header() {
  const { isSignedIn } = useAuth();
  return (
    <header className="top"><div className="wrap">
      <Link href="/" className="brand" aria-label="ScamShield AI" data-track="logo"><Shield /><span>ScamShield<i> AI</i></span></Link>
      <nav aria-label="Main">
        <Link href="/download" className="wide" data-track="nav app"><T en="Get the app" ms="Dapatkan aplikasi" /></Link>
        <Link href="/plans" className="wide" data-track="nav plans"><T en="Plans" ms="Pelan" /></Link>
        <LangSwitch />
        <Link href={isSignedIn ? "/account" : "/sign-in"} className="button quiet" data-track={isSignedIn ? "nav account" : "nav sign in"}>{isSignedIn ? <T en="Account" ms="Akaun" /> : <T en="Sign in" ms="Log masuk" />}</Link>
      </nav>
    </div></header>
  );
}
export function Footer({ address }: { address: string }) {
  return (
    <footer className="foot"><div className="wrap">
      <div><p><strong>ScamShield AI</strong><br /><T en="A prototype for the Global Innovation Hackathon Malaysia 2027. It is not run by the police, a bank or the government." ms="Prototaip untuk Global Innovation Hackathon Malaysia 2027. Ia tidak dikendalikan oleh polis, bank atau kerajaan." /></p>
        <p className="address"><T en="Our only address is " ms="Satu-satunya alamat kami ialah " /><b>{address}</b><br />© 2026 ScamShield AI</p></div>
      <nav aria-label="Footer">
        <Link href="/" data-track="footer checker"><T en="Checker" ms="Penyemak" /></Link><Link href="/download" data-track="footer app"><T en="Android app" ms="Aplikasi Android" /></Link><Link href="/plans" data-track="footer plans"><T en="Plans" ms="Pelan" /></Link><Link href="/contact" data-track="footer contact"><T en="Contact" ms="Hubungi kami" /></Link><Link href="/privacy" data-track="footer privacy"><T en="Privacy" ms="Privasi" /></Link><Link href="/terms" data-track="footer terms"><T en="Terms" ms="Terma" /></Link>
        <button type="button" onClick={() => window.dispatchEvent(new Event("ask-statistics"))}><T en="Statistics choice" ms="Pilihan statistik" /></button>
      </nav>
    </div></footer>
  );
}
