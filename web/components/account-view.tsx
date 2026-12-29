"use client";
import Link from "next/link";
import { DeleteAccount, EndPhones, Go } from "./forms";
import { T, useLang } from "./lang";

export type AccountData = { plus: boolean; pastDue: boolean; justPaid: boolean; ending: boolean; until: string | null; hasCustomer: boolean; open: boolean; test: boolean; left: number; limit: number; price: string; phones: number; history: { kind: string; level: string; score: number; at: string }[] };
const KIND: Record<string, [string, string]> = { message: ["Message", "Mesej"], url: ["Link", "Pautan"], phone: ["Phone number", "Nombor telefon"] };
const LEVEL: Record<string, [string, string]> = { low: ["Low apparent risk", "Risiko kelihatan rendah"], caution: ["Caution", "Berhati-hati"], high: ["High risk", "Risiko tinggi"], critical: ["Critical risk", "Risiko kritikal"] };

export function AccountView({ a, children }: { a: AccountData; children?: React.ReactNode }) {
  const { lang } = useLang(), i = lang === "ms" ? 1 : 0;
  const day = (d: string) => new Date(d).toLocaleDateString(lang === "ms" ? "ms-MY" : "en-MY", { day: "numeric", month: "long", year: "numeric", timeZone: "Asia/Kuala_Lumpur" });
  return (
    <section className="page"><div className="wrap narrow">
      <div className="split"><h1><T en="Your account" ms="Akaun anda" /></h1>{children}</div>
      {a.justPaid && !a.plus && <p className="notice"><T en="Stripe is confirming your payment. Refresh this page in a moment." ms="Stripe sedang mengesahkan pembayaran anda. Muat semula halaman ini sebentar lagi." /></p>}
      {a.pastDue && <p className="notice bad"><T en="Your last payment did not go through. Please update your card to keep Plus." ms="Pembayaran terakhir anda tidak berjaya. Sila kemas kini kad anda untuk mengekalkan Plus." /></p>}
      <h2>{a.plus ? <T en="Plus plan" ms="Pelan Plus" /> : <T en="Free plan" ms="Pelan percuma" />}</h2>
      <p>{!a.plus ? <T en="Unlimited checks in your browser." ms="Semakan tanpa had dalam pelayar anda." /> : a.ending ? <T en={`You have cancelled. Plus stays on until ${a.until ? day(a.until) : "the end of the month you paid for"}.`} ms={`Anda telah membatalkan. Plus kekal aktif sehingga ${a.until ? day(a.until) : "akhir bulan yang telah dibayar"}.`} /> : <T en={`${a.price} a month.${a.until ? ` It renews on ${day(a.until)}.` : ""}`} ms={`${a.price} sebulan.${a.until ? ` Ia diperbaharui pada ${day(a.until)}.` : ""}`} />}{a.plus && a.test && <T en=" Test mode: no real card is charged." ms=" Mod ujian: tiada kad sebenar dicaj." />}</p>
      <p className="meter"><b>{a.left}</b> <T en={`of ${a.limit} second opinions left this month`} ms={`daripada ${a.limit} pendapat kedua berbaki bulan ini`} /></p>
      <div className="use" aria-hidden="true"><i style={{ width: `${(a.left / a.limit) * 100}%` }} /></div>
      <div className="pair">{a.hasCustomer && a.open && <Go to="/api/portal" track="manage plan" quiet>{a.plus ? <T en="Change card or cancel" ms="Tukar kad atau batalkan" /> : <T en="Past receipts" ms="Resit terdahulu" />}</Go>}{!a.plus && <Link className="button main" href="/plans" data-track="see plus"><T en="See Plus" ms="Lihat Plus" /></Link>}</div>
      <h2><T en="Second opinions" ms="Pendapat kedua" /></h2>
      {a.history.length ? <table className="history"><thead><tr><th scope="col"><T en="Date" ms="Tarikh" /></th><th scope="col"><T en="Checked" ms="Disemak" /></th><th scope="col"><T en="Result" ms="Keputusan" /></th></tr></thead><tbody>{a.history.map((h, n) => <tr key={n}><td>{day(h.at)}</td><td>{KIND[h.kind]?.[i]}</td><td>{LEVEL[h.level]?.[i]}, {h.score}</td></tr>)}</tbody></table>
        : <p><T en={<>None yet. <Link href="/" data-track="first check">Check something</Link>, then choose “Ask scam.ai”.</>} ms={<>Belum ada. <Link href="/" data-track="first check">Semak sesuatu</Link>, kemudian pilih “Tanya scam.ai”.</>} /></p>}
      <p className="fine">{a.history.length >= 20 && <T en="Showing the latest 20. " ms="Memaparkan 20 yang terkini. " />}<T en="We keep the date and result, but not what you checked." ms="Kami menyimpan tarikh dan keputusan, bukan apa yang anda semak." /></p>
      {a.phones > 0 && <><h2><T en="Android app" ms="Aplikasi Android" /></h2><p>{a.phones === 1 ? <T en="Signed in on 1 phone." ms="Dilog masuk pada 1 telefon." /> : <T en={`Signed in on ${a.phones} phones.`} ms={`Dilog masuk pada ${a.phones} telefon.`} />} <T en="If you lost one, sign the app out from here." ms="Jika telefon anda hilang, log keluar aplikasi dari sini." /></p><EndPhones /></>}
      <h2><T en="Delete account" ms="Padam akaun" /></h2>
      <DeleteAccount />
    </div></section>
  );
}
