"use client";
import { useRouter } from "next/navigation";
import { useState } from "react";

async function call(path: string, body: object, method = "POST"): Promise<{ ok: boolean; message: string; url?: string }> {
  try {
    const r = await fetch(path, { method, headers: { "Content-Type": "application/json" }, body: JSON.stringify(body) }), d = await r.json();
    return { ok: r.ok, message: d.message ?? "", url: d.url };
  } catch { return { ok: false, message: "That did not work. Check your connection, then try again." }; }
}
const Trap = () => <input className="trap" name="website" tabIndex={-1} autoComplete="off" aria-hidden="true" />;

export function Interest() {
  const [s, set] = useState<{ ok: boolean; message: string } | null>(null), [busy, setBusy] = useState(false);
  if (s?.ok) return <p className="done" role="status">{s.message}</p>;
  return (
    <form className="line" noValidate onSubmit={async (e) => { e.preventDefault(); const f = new FormData(e.currentTarget); setBusy(true); set(await call("/api/interest", { email: f.get("email"), website: f.get("website") })); setBusy(false); }}>
      <label htmlFor="interest">Your email</label>
      <div><input id="interest" name="email" type="email" autoComplete="email" inputMode="email" aria-describedby="interest-note" /><Trap /><button className="button main" disabled={busy} data-track="tell me when ready">Tell me when it’s ready</button></div>
      <p id="interest-note" className="problem" aria-live="polite">{s?.message}</p>
    </form>
  );
}
export function Contact() {
  const [s, set] = useState<{ ok: boolean; message: string } | null>(null), [busy, setBusy] = useState(false);
  if (s?.ok) return <p className="done" role="status">{s.message}</p>;
  return (
    <form className="stack" noValidate onSubmit={async (e) => { e.preventDefault(); const f = new FormData(e.currentTarget); setBusy(true); set(await call("/api/contact", { email: f.get("email"), message: f.get("message"), website: f.get("website") })); setBusy(false); }}>
      <label htmlFor="email">Your email</label><input id="email" name="email" type="email" autoComplete="email" inputMode="email" />
      <label htmlFor="message">Message</label><textarea id="message" name="message" rows={7} maxLength={4000} aria-describedby="contact-note" /><Trap />
      <p id="contact-note" className="problem" aria-live="polite">{s?.message}</p>
      <button className="button main" disabled={busy} data-track="send message">{busy ? "Sending" : "Send message"}</button>
    </form>
  );
}
export function Go({ to, children, track, quiet }: { to: "/api/checkout" | "/api/portal"; children: React.ReactNode; track: string; quiet?: boolean }) {
  const [note, setNote] = useState(""), [busy, setBusy] = useState(false);
  return <div><button type="button" className={`button ${quiet ? "" : "main"}`} disabled={busy} data-track={track} onClick={async () => { setBusy(true); const r = await call(to, {}); if (r.ok && r.url) location.assign(r.url); else { setNote(r.message); setBusy(false); } }}>{busy ? "Opening Stripe" : children}</button><p className="problem" aria-live="polite">{note}</p></div>;
}
export function DeleteAccount() {
  const [sure, setSure] = useState(false), [note, setNote] = useState(""), [busy, setBusy] = useState(false), router = useRouter();
  if (!sure) return <button type="button" className="button" onClick={() => setSure(true)} data-track="delete account">Delete my account</button>;
  return <div><p>This removes your account, history and any subscription at once. It cannot be undone, and unused time is not refunded.</p>
    <div className="pair"><button type="button" className="button danger" disabled={busy} onClick={async () => { setBusy(true); const r = await call("/api/account", { confirm: "delete" }, "DELETE"); if (r.ok) { router.push("/"); setTimeout(() => location.assign("/"), 300); } else { setNote(r.message); setBusy(false); } }}>{busy ? "Deleting" : "Delete for good"}</button><button type="button" className="button" onClick={() => setSure(false)}>Keep it</button></div>
    <p className="problem" aria-live="polite">{note}</p></div>;
}
