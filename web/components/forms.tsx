"use client";
import { useState } from "react";
import { T, useLang } from "./lang";

type Answer = { ok: boolean; en: string; ms: string; url?: string };
async function call(path: string, body: object, method = "POST"): Promise<Answer> {
  try {
    const r = await fetch(path, { method, headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) }), d = await r.json();
    return { ok: r.ok, en: d.message ?? "", ms: d.ms ?? d.message ?? "", url: d.url };
  } catch { return { ok: false, en: "That did not work. Check your connection, then try again.", ms: "Tidak berjaya. Periksa sambungan anda, kemudian cuba lagi." }; }
}
const NO_EMAIL = { en: "Enter your full email address, such as aina@example.com.", ms: "Masukkan alamat e-mel penuh, seperti aina@example.com." }, NO_MESSAGE = { en: "Write your message first.", ms: "Tulis mesej anda dahulu." };

export function Contact() {
  const { lang } = useLang(), [s, set] = useState<Answer | null>(null), [busy, setBusy] = useState(false), [bad, setBad] = useState<{ email?: boolean; message?: boolean }>({});
  if (s?.ok) return <p className="done" role="status">{s[lang]}</p>;
  return (
    <form className="stack" noValidate onSubmit={async (e) => {
      e.preventDefault(); const form = e.currentTarget, f = new FormData(form), wrong = { email: !/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(String(f.get("email")).trim()), message: !String(f.get("message")).trim() };
      setBad(wrong); set(null);
      if (wrong.email || wrong.message) { (form.elements.namedItem(wrong.email ? "email" : "message") as HTMLElement).focus(); return; }
      setBusy(true); set(await call("/api/contact", { email: f.get("email"), message: f.get("message"), website: f.get("website") })); setBusy(false);
    }}>
      <label htmlFor="email"><T en="Your email" ms="E-mel anda" /></label><input id="email" name="email" type="email" autoComplete="email" inputMode="email" aria-invalid={!!bad.email} aria-describedby="email-note" onChange={() => setBad((b) => ({ ...b, email: false }))} /><p id="email-note" className="problem">{bad.email && NO_EMAIL[lang]}</p>
      <label htmlFor="message"><T en="Message" ms="Mesej" /></label><textarea id="message" name="message" rows={7} maxLength={4000} aria-invalid={!!bad.message} aria-describedby="message-note" onChange={() => setBad((b) => ({ ...b, message: false }))} /><p id="message-note" className="problem">{bad.message && NO_MESSAGE[lang]}</p>
      <input className="trap" name="website" tabIndex={-1} autoComplete="off" aria-hidden="true" />
      <p className="problem" aria-live="polite">{s?.[lang]}</p>
      <button className="button main" disabled={busy} data-track="send message">{busy ? <T en="Sending" ms="Sedang menghantar" /> : <T en="Send message" ms="Hantar mesej" />}</button>
    </form>
  );
}
export function Go({ to, send = {}, children, track, quiet }: { to: "/api/checkout" | "/api/portal"; send?: { plan?: "plus" | "pro" }; children: React.ReactNode; track: string; quiet?: boolean }) {
  const { lang } = useLang(), [note, setNote] = useState<Answer | null>(null), [busy, setBusy] = useState(false);
  return <div><button type="button" className={`button ${quiet ? "" : "main"}`} disabled={busy} data-track={track} onClick={async () => { setBusy(true); const r = await call(to, send); if (r.ok && r.url) location.assign(r.url); else { setNote(r); setBusy(false); } }}>{busy ? <T en="Opening Stripe" ms="Membuka Stripe" /> : children}</button><p className="problem" aria-live="polite">{note?.[lang]}</p></div>;
}
export function DeleteAccount() {
  const { lang } = useLang(), [sure, setSure] = useState(false), [note, setNote] = useState<Answer | null>(null), [busy, setBusy] = useState(false);
  if (!sure) return <button type="button" className="button" onClick={() => setSure(true)} data-track="delete account"><T en="Delete my account" ms="Padam akaun saya" /></button>;
  return <div><p><T en="This removes your account, history and any subscription at once. It cannot be undone, and unused time is not refunded." ms="Tindakan ini memadam akaun, sejarah dan sebarang langganan anda serta-merta. Ia tidak boleh dibuat asal, dan baki tempoh yang tidak digunakan tidak akan dibayar balik." /></p>
    <div className="pair"><button type="button" className="button danger" disabled={busy} onClick={async () => { setBusy(true); const r = await call("/api/account", { confirm: "delete" }, "DELETE"); if (r.ok) location.assign("/"); else { setNote(r); setBusy(false); } }}>{busy ? <T en="Deleting" ms="Sedang memadam" /> : <T en="Delete for good" ms="Padam buat selama-lamanya" />}</button><button type="button" className="button" onClick={() => setSure(false)}><T en="Keep it" ms="Jangan padam" /></button></div>
    <p className="problem" aria-live="polite">{note?.[lang]}</p></div>;
}
export function EndPhones() {
  const { lang } = useLang(), [note, setNote] = useState<Answer | null>(null), [busy, setBusy] = useState(false);
  if (note?.ok) return <p className="done" role="status">{note[lang]}</p>;
  return <div><button type="button" className="button" disabled={busy} data-track="end app sign-in" onClick={async () => { setBusy(true); setNote(await call("/api/connect", {}, "DELETE")); setBusy(false); }}>{busy ? <T en="Signing out" ms="Sedang log keluar" /> : <T en="Sign out of the app everywhere" ms="Log keluar aplikasi di semua telefon" />}</button><p className="problem" aria-live="polite">{note?.[lang]}</p></div>;
}
