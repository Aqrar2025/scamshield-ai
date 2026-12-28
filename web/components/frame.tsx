"use client";
import { useAuth } from "@clerk/nextjs";
import Link from "next/link";

export function Shield({ size = 34 }: { size?: number }) {
  return <svg width={size} height={size} viewBox="28 26 52 58" aria-hidden="true"><path fill="#2F6BFF" d="M54 29l23 7v18c0 14-9 22-23 27-14-5-23-13-23-27V36z" /><path fill="#4FDCF5" d="M54 29l23 7v18c0 14-9 22-23 27z" /><path fill="#071330" d="M42 47h24a2.5 2.5 0 0 1 0 5H42a2.5 2.5 0 0 1 0-5zM42 57h15a2.5 2.5 0 0 1 0 5H42a2.5 2.5 0 0 1 0-5z" /></svg>;
}
export function Header() {
  const { isSignedIn } = useAuth();
  return (
    <header className="top"><div className="wrap">
      <Link href="/" className="brand" data-track="logo"><Shield /><span>ScamShield AI</span></Link>
      <nav aria-label="Main">
        <Link href="/download" className="wide" data-track="nav app">Get the app</Link>
        <Link href="/plans" data-track="nav plans">Plans</Link>
        <Link href={isSignedIn ? "/account" : "/sign-in"} className="button quiet" data-track={isSignedIn ? "nav account" : "nav sign in"}>{isSignedIn ? "Account" : "Sign in"}</Link>
      </nav>
    </div></header>
  );
}
export function Footer() {
  return (
    <footer className="foot"><div className="wrap">
      <p><strong>ScamShield AI</strong><br />A prototype for the Global Innovation Hackathon Malaysia 2027. It is not run by the police, a bank or the government.</p>
      <nav aria-label="Footer">
        <Link href="/download" data-track="footer app">Android app</Link><Link href="/contact" data-track="footer contact">Contact</Link><Link href="/privacy" data-track="footer privacy">Privacy</Link><Link href="/terms" data-track="footer terms">Terms</Link>
        <button type="button" onClick={() => window.dispatchEvent(new Event("ask-statistics"))}>Statistics choice</button>
      </nav>
    </div></footer>
  );
}
