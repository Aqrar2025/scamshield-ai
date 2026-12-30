"use client";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import names from "@/generated/names.json";
import type { Dashboard } from "@/lib/activity";
import { DAYS, NAME, type Paid, priced } from "@/lib/plans";
import { DeleteAccount, EndPhones, Go } from "./forms";
import { Icon } from "./icons";
import { T, useLang } from "./lang";
import { change, SaveOffer } from "./save-offer";

export type Billing = { pastDue: boolean; justPaid: boolean; ending: boolean; yearly: boolean; until: string | null; hasCustomer: boolean; open: boolean; test: boolean };
type Two = [string, string];
export const KIND: Record<string, Two> = { message: ["Message", "Mesej"], url: ["Link", "Pautan"], phone: ["Phone number", "Nombor telefon"], qr: ["QR code", "Kod QR"] }, KIND_ICON = { message: "message", url: "link", phone: "phone", qr: "qr" } as const;
export const LEVEL: Record<string, Two> = { critical: ["Critical risk", "Risiko kritikal"], high: ["High risk", "Risiko tinggi"], caution: ["Caution", "Berhati-hati"], low: ["Low apparent risk", "Risiko kelihatan rendah"] };
const EVERY = 30_000;

/** Bars with their names and numbers beside them, so that nothing depends on length or colour alone. */
function Bars({ rows, tint }: { rows: { id: string; name: string; n: number }[]; tint?: boolean }) {
  const max = Math.max(1, ...rows.map((r) => r.n));
  return <ul className="bars">{rows.map((r) => <li key={r.id} className={tint ? r.id : undefined}><span>{r.name}</span><b>{r.n}</b><i aria-hidden="true"><em style={{ width: `${(r.n / max) * 100}%` }} /></i></li>)}</ul>;
}

export function AccountView({ first, b, children }: { first: Dashboard; b: Billing; children?: React.ReactNode }) {
  const { lang } = useLang(), i = lang === "ms" ? 1 : 0, place = lang === "ms" ? "ms-MY" : "en-MY", zone = { timeZone: "Asia/Kuala_Lumpur" } as const;
  const [a, setA] = useState(first), [seen, setSeen] = useState<Date | null>(null), [old, setOld] = useState(false), [busy, setBusy] = useState(false), [sure, setSure] = useState(false);
  const day = (d: string) => new Date(d).toLocaleDateString(place, { day: "numeric", month: "long", year: "numeric", ...zone }), short = (d: string) => new Date(d).toLocaleDateString(place, { day: "numeric", month: "short", ...zone });
  const time = (d: Date) => d.toLocaleTimeString(place, { hour: "numeric", minute: "2-digit", ...zone });
  const load = useCallback(async () => {
    setBusy(true);
    try { const r = await fetch("/api/dashboard", { cache: "no-store" }); if (!r.ok) throw 0; setA(await r.json()); setSeen(new Date()); setOld(false); } catch { setOld(true); }
    setBusy(false);
  }, []);
  // Asks again when the person comes back to this page and while it stays open, so a check on the phone appears here by itself.
  useEffect(() => {
    setSeen(new Date());
    const look = () => { if (document.visibilityState === "visible") load(); }, t = setInterval(look, EVERY);
    document.addEventListener("visibilitychange", look); addEventListener("focus", look); addEventListener("online", look);
    return () => { clearInterval(t); document.removeEventListener("visibilitychange", look); removeEventListener("focus", look); removeEventListener("online", look); };
  }, [load]);
  const send = async (c: Parameters<typeof change>[0]) => { if (await change(c)) await load(); else setOld(true); };

  const plan = NAME[a.plan], week = a.may.days < 14, days = week ? a.days.slice(-a.may.days) : a.days, top = Math.max(1, ...days.map((d) => d.n)), lastDay = days.length - 1, some = a.total > 0, used = a.limit - a.left;
  return (
    <section className="page"><div className="wrap dash">
      <div className="split"><h1><T en="Your account" ms="Akaun anda" /></h1>{children}</div>
      <p className="fresh"><span role="status">{old ? <T en="Could not update. Showing the last numbers we got." ms="Tidak dapat dikemas kini. Memaparkan angka terakhir yang diterima." /> : seen && <T en={`Up to date at ${time(seen)}`} ms={`Terkini pada ${time(seen)}`} />}</span> <button type="button" onClick={load} disabled={busy} data-track="refresh account"><T en="Update now" ms="Kemas kini" /></button></p>
      {b.justPaid && a.paid === "free" && !a.single && <p className="notice"><T en="Stripe is confirming your payment. This page will change by itself in a moment." ms="Stripe sedang mengesahkan pembayaran anda. Halaman ini akan berubah sendiri sebentar lagi." /></p>}
      {a.blocked && <p className="notice bad"><T en={<>This account is blocked, so second opinions, saving and buying are off. The checker still works. <Link href="/contact">Write to us</Link> if you think that is a mistake.</>} ms={<>Akaun ini disekat, jadi pendapat kedua, penyimpanan dan pembelian dimatikan. Penyemak masih berfungsi. <Link href="/contact">Hubungi kami</Link> jika anda rasa ini satu kesilapan.</>} /></p>}
      {b.pastDue && <p className="notice bad"><T en={`Your last payment did not go through. Please update your card to keep ${plan}.`} ms={`Pembayaran terakhir anda tidak berjaya. Sila kemas kini kad anda untuk mengekalkan ${plan}.`} /></p>}
      {a.sync === null && <SaveOffer onAnswer={load} />}

      <div className="tiles">
        <div className="tile"><h2><T en="Second opinions" ms="Pendapat kedua" /></h2>
          {a.admin ? <><p className="big-number"><b>{used}</b> <T en="used this month, no limit" ms="digunakan bulan ini, tanpa had" /></p><p className="fine"><T en="Each one still uses scam.ai credit, and everyone shares one daily limit." ms="Setiap satu masih menggunakan kredit scam.ai, dan semua orang berkongsi satu had harian." /></p></> : <>
          <p className="big-number"><b>{a.left}</b> <T en={`of ${a.limit} left this month`} ms={`daripada ${a.limit} berbaki bulan ini`} /></p>
          <div className="use" aria-hidden="true"><i style={{ width: `${(a.left / a.limit) * 100}%` }} /></div>
          <p className="fine"><T en={`${used} used. You get ${a.limit} again on ${day(a.resets)}.`} ms={`${used} digunakan. Anda mendapat ${a.limit} semula pada ${day(a.resets)}.`} /></p></>}</div>
        <div className="tile"><h2><T en="Your checks" ms="Semakan anda" /></h2>
          <p className="big-number"><b>{week ? a.total : a.month}</b> {week ? <T en={`in the last ${a.may.days} days`} ms={`dalam ${a.may.days} hari lepas`} /> : <T en="this month" ms="bulan ini" />}</p>
          <dl><div><dt><T en="Looked risky" ms="Kelihatan berisiko" /></dt><dd>{a.risky}</dd></div><div><dt><T en="In the app" ms="Dalam aplikasi" /></dt><dd>{a.app}</dd></div><div><dt><T en="On this website" ms="Di laman web ini" /></dt><dd>{a.web}</dd></div><div><dt><T en="All saved checks" ms="Semua semakan disimpan" /></dt><dd>{a.total}</dd></div></dl></div>
        <div className="tile"><h2>{a.admin ? <T en="Super admin" ms="Pentadbir utama" /> : a.plus ? <T en={`${plan} plan`} ms={`Pelan ${plan}`} /> : <T en="Free plan" ms="Pelan percuma" />}</h2>
          {a.admin && <p><T en="Everything in Pro, with no monthly limit and nothing to pay." ms="Semua yang ada dalam Pro, tanpa had bulanan dan tanpa bayaran." /></p>}
          {!a.admin && a.gift && a.gift.plan === a.plan && a.paid !== a.plan && <p>{a.gift.until ? <T en={`A gift from us until ${day(a.gift.until)}. Nothing to pay.`} ms={`Hadiah daripada kami sehingga ${day(a.gift.until)}. Tiada bayaran.`} /> : <T en="A gift from us. Nothing to pay." ms="Hadiah daripada kami. Tiada bayaran." />}</p>}
          {!a.admin && a.single && <p><T en={`You paid for one month of ${NAME[a.single.plan]}. It ends on ${day(a.single.until)} and does not renew.`} ms={`Anda membayar ${NAME[a.single.plan]} untuk sebulan. Ia tamat pada ${day(a.single.until)} dan tidak diperbaharui.`} /></p>}
          <p>{a.paid === "free" ? !a.plus && <T en="Unlimited checks in your browser and in the app." ms="Semakan tanpa had dalam pelayar dan aplikasi." /> : b.ending ? <T en={`You have cancelled. ${NAME[a.paid]} stays on until ${b.until ? day(b.until) : "the end of the time you paid for"}.`} ms={`Anda telah membatalkan. ${NAME[a.paid]} kekal aktif sehingga ${b.until ? day(b.until) : "akhir tempoh yang telah dibayar"}.`} /> : <T en={`${a.paid === a.plan && !a.admin ? "" : `You also pay for ${NAME[a.paid]}. `}${priced(a.paid as Paid, b.yearly)} a ${b.yearly ? "year" : "month"}.${b.until ? ` It renews on ${day(b.until)}.` : ""}`} ms={`${a.paid === a.plan && !a.admin ? "" : `Anda juga membayar untuk ${NAME[a.paid]}. `}${priced(a.paid as Paid, b.yearly)} ${b.yearly ? "setahun" : "sebulan"}.${b.until ? ` Ia diperbaharui pada ${day(b.until)}.` : ""}`} />}{a.paid !== "free" && b.test && <T en=" Test mode: no real card is charged." ms=" Mod ujian: tiada kad sebenar dicaj." />}</p>
          <p className="fine"><T en={`Member since ${day(a.since)}.`} ms={`Ahli sejak ${day(a.since)}.`} /></p>
          <div className="pair">{a.admin && <Link className="button main" href="/admin"><T en="Open the admin page" ms="Buka halaman pentadbir" /></Link>}{b.hasCustomer && b.open && <Go to="/api/portal" track="manage plan" quiet>{a.paid !== "free" ? <T en="Change plan, card or cancel" ms="Tukar pelan, kad atau batalkan" /> : <T en="Past receipts" ms="Resit terdahulu" />}</Go>}{!a.admin && a.single && b.open && <a className="button" href={`/checkout?plan=${a.single.plan}&once=1`} data-track="another month"><T en="Add another month" ms="Tambah sebulan lagi" /></a>}{a.paid === "free" && b.open && b.test && (["plus", "pro"] as const).map((p) => <a key={p} className="button" href={`/checkout?plan=${p}`} data-track={`test ${p}`}><T en={`Test buying ${NAME[p]}`} ms={`Uji pembelian ${NAME[p]}`} /></a>)}{!a.plus && <Link className="button" href="/plans" data-track="see plans"><T en="See the plans" ms="Lihat pelan" /></Link>}</div></div>
      </div>

      {some && <>
        <div className="tile"><h2>{week ? <T en={`Checks in the last ${a.may.days} days`} ms={`Semakan dalam ${a.may.days} hari lepas`} /> : <T en="Checks in the last 14 days" ms="Semakan dalam 14 hari lepas" />}</h2>
          <ol className="days" style={{ gridTemplateColumns: `repeat(${days.length}, minmax(0, 1fr))` }}>{days.map((d, n) => <li key={d.day} className={d.n === top || n === lastDay ? "say" : undefined}>
            <span className="tip"><b>{short(d.day)}</b><span className="hidden">: </span> <T en={`${d.n} ${d.n === 1 ? "check" : "checks"}, ${d.risky} risky`} ms={`${d.n} semakan, ${d.risky} berisiko`} /></span>
            <i aria-hidden="true">{d.n > 0 && <><b>{d.n}</b><em style={{ height: `${(d.n / top) * 100}%` }} /></>}</i><small aria-hidden="true">{n === 0 || n === days.length >> 1 || n === lastDay ? short(d.day) : ""}</small></li>)}</ol></div>
        <div className="tiles two">
          <div className="tile"><h2><T en="How risky they looked" ms="Tahap risikonya" /></h2><Bars tint rows={Object.keys(LEVEL).map((l) => ({ id: l, name: LEVEL[l][i], n: a.levels[l] ?? 0 }))} /></div>
          <div className="tile"><h2><T en="What you checked" ms="Apa yang anda semak" /></h2><Bars rows={Object.keys(KIND).map((k) => ({ id: k, name: KIND[k][i], n: a.kinds[k] ?? 0 }))} /></div>
          {a.types.length > 0 && <div className="tile"><h2><T en="Scam types you met most" ms="Jenis penipuan paling kerap ditemui" /></h2><Bars rows={a.types.map((x) => ({ ...x, name: (names as Record<string, { en: string; ms: string }>)[x.id]?.[lang] ?? x.id }))} /></div>}
        </div></>}

      <div className="tile"><h2><T en="Recent activity" ms="Aktiviti terkini" /></h2>
        {a.recent.length ? <ul className="feed">{a.recent.map((r) => <li key={r.id} className={r.level ?? ""}><Icon name={KIND_ICON[r.kind as keyof typeof KIND_ICON] ?? "message"} />
          <div><strong>{r.what === "opinion" ? <T en={`Second opinion: ${KIND[r.kind]?.[0].toLowerCase()}`} ms={`Pendapat kedua: ${KIND[r.kind]?.[1].toLowerCase()}`} /> : KIND[r.kind]?.[i]}</strong><span>{short(r.at)}, {time(new Date(r.at))}, {r.source === "app" ? <T en="app" ms="aplikasi" /> : <T en="website" ms="laman web" />}</span></div>
          <p>{r.kind === "phone" && r.level === "low" ? <span><T en="No record found" ms="Tiada rekod ditemui" /></span> : r.level ? <><b>{r.score}</b><span>{LEVEL[r.level]?.[i]}</span></> : <span><T en="No answer, not counted" ms="Tiada jawapan, tidak dikira" /></span>}</p></li>)}</ul>
          : <p><T en={<>Nothing yet. <Link href="/" data-track="first check">Check something</Link> to start.</>} ms={<>Belum ada. <Link href="/" data-track="first check">Semak sesuatu</Link> untuk bermula.</>} /></p>}
        {week && <p className="fine"><T en={<>Free shows the last {DAYS.free} days. <Link href="/plans">Plus and Pro</Link> show up to a year.</>} ms={<>Pelan Percuma memaparkan {DAYS.free} hari terakhir. <Link href="/plans">Plus dan Pro</Link> memaparkannya sehingga setahun.</>} /></p>}
        <p className="fine">{a.recent.length >= 25 && <T en="Showing the latest 25. " ms="Memaparkan 25 yang terkini. " />}<T en="We keep the date, type and result, but not what you checked." ms="Kami menyimpan tarikh, jenis dan keputusan, bukan apa yang anda semak." /></p></div>

      {a.may.reports && <div className="tile"><h2><T en="Monthly report" ms="Laporan bulanan" /></h2><p><T en="How the month compares with the one before, which scams you met and what to do about each. Save it as a PDF or open it in a spreadsheet." ms="Perbandingan bulan ini dengan bulan sebelumnya, jenis penipuan yang ditemui dan apa yang perlu dibuat. Simpan sebagai PDF atau buka dalam hamparan." /></p>
        <div className="pair"><Link className="button" href="/account/report" data-track="open report"><T en="Open the report" ms="Buka laporan" /></Link></div>{a.plan !== "pro" && <p className="fine"><T en="Part of Pro. You can try it until Pro goes on sale." ms="Sebahagian daripada Pro. Anda boleh mencubanya sehingga Pro mula dijual." /></p>}</div>}

      <div className="tiles two">
        {a.sync !== null && <div className="tile"><h2><T en="Saving your checks" ms="Penyimpanan semakan" /></h2>
          <p>{a.sync ? <T en="On. New checks from this website and every phone where you are signed in are added here." ms="Dihidupkan. Semakan baharu daripada laman web ini dan setiap telefon yang dilog masuk ditambah di sini." /> : <T en="Off. Only second opinions are listed." ms="Dimatikan. Hanya pendapat kedua disenaraikan." />}</p>
          <div className="pair"><button type="button" className="button" onClick={() => send({ sync: !a.sync })} data-track="toggle saving">{a.sync ? <T en="Stop saving" ms="Berhenti menyimpan" /> : <T en="Save my checks" ms="Simpan semakan saya" />}</button>
            {(a.recent.length > 0 || week) && !sure && <button type="button" className="button" onClick={() => setSure(true)} data-track="clear history"><T en="Clear the list" ms="Kosongkan senarai" /></button>}</div>
          {sure && <><p><T en="This removes every check and second opinion listed here. Second opinions you have used stay counted. It cannot be undone." ms="Tindakan ini membuang setiap semakan dan pendapat kedua yang disenaraikan di sini. Pendapat kedua yang telah digunakan tetap dikira. Ia tidak boleh dibuat asal." /></p>
            <div className="pair"><button type="button" className="button danger" onClick={async () => { await send({ clear: true }); setSure(false); }}><T en="Clear it" ms="Kosongkan" /></button><button type="button" className="button" onClick={() => setSure(false)}><T en="Keep it" ms="Jangan padam" /></button></div></>}</div>}
        <div className="tile"><h2><T en="Android app" ms="Aplikasi Android" /></h2>{a.phones > 0 ? <><p>{a.phones === 1 ? <T en="Signed in on 1 phone." ms="Dilog masuk pada 1 telefon." /> : <T en={`Signed in on ${a.phones} phones.`} ms={`Dilog masuk pada ${a.phones} telefon.`} />} <T en="If you lost one, sign the app out from here." ms="Jika telefon anda hilang, log keluar aplikasi dari sini." /></p><EndPhones /></>
          : <><p><T en="Not signed in on any phone." ms="Tidak dilog masuk pada mana-mana telefon." /></p><div className="pair"><Link className="button" href="/download" data-track="account app"><T en="Get the app" ms="Dapatkan aplikasi" /></Link></div></>}</div>
        <div className="tile"><h2><T en="Delete account" ms="Padam akaun" /></h2><DeleteAccount /></div>
      </div>
    </div></section>
  );
}
