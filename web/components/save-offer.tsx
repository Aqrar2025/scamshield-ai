"use client";
import { useState } from "react";
import { T, useLang } from "./lang";

export type Change = { sync?: boolean; clear?: boolean; add?: { id: string; kind: string; level: string; score: number; category: string; at: number }[] };
/** Sends a change to the account. The answer says whether checks are being saved: null when the person has not been asked. */
export async function change(b: Change): Promise<{ sync: boolean | null; detailed?: boolean } | null> {
  try { const r = await fetch("/api/activity", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(b) }); return r.ok ? await r.json() : null; } catch { return null; }
}
/** Asked once for the whole account, here or in the app. Nothing is saved before a yes. */
export function SaveOffer({ onAnswer }: { onAnswer: (yes: boolean) => void }) {
  const { lang } = useLang(), [busy, setBusy] = useState(false), [bad, setBad] = useState(false);
  const answer = async (yes: boolean) => { setBusy(true); setBad(false); const r = await change({ sync: yes }); setBusy(false); if (r) onAnswer(yes); else setBad(true); };
  return (
    <div className="offer"><h2><T en="See all your checks in one place" ms="Lihat semua semakan anda di satu tempat" /></h2>
      <p><T en="Save the date, type and result of each check, from the app and this website, to your account. What you checked is never saved there." ms="Simpan tarikh, jenis dan keputusan setiap semakan, daripada aplikasi dan laman web ini, ke akaun anda. Perkara yang anda semak tidak disimpan di situ." /></p>
      <div className="pair"><button type="button" className="button main" disabled={busy} onClick={() => answer(true)} data-track="save checks yes"><T en="Save my checks" ms="Simpan semakan saya" /></button><button type="button" className="button" disabled={busy} onClick={() => answer(false)} data-track="save checks no"><T en="No, thanks" ms="Tidak, terima kasih" /></button></div>
      <p className="problem" aria-live="polite">{bad && (lang === "ms" ? "Tidak dapat disimpan. Sila cuba lagi." : "That was not saved. Please try again.")}</p></div>
  );
}
