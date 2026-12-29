"use client";
import Link from "next/link";
import { useEffect, useState } from "react";
import { T, useLang } from "./lang";

/** The app's own link. Android gives it to ScamShield, and the code in it is useless to anyone but the phone that asked. */
const back = (code: string) => `com.scamshield.ai://signed-in?code=${code}`;

export function ConnectView({ challenge, who, malay, children }: { challenge: string | null; who: string; malay: boolean; children?: React.ReactNode }) {
  const { lang, setLang } = useLang(), [link, setLink] = useState(""), [no, setNo] = useState(false), [note, setNote] = useState<{ en: string; ms: string } | null>(null), [busy, setBusy] = useState(false);
  // The app says which language it is in. A choice made on this site before still wins.
  useEffect(() => { try { if (malay && !localStorage.getItem("scamshield-language")) setLang("ms"); } catch { /* stays as it is */ } }, []);   // eslint-disable-line react-hooks/exhaustive-deps
  async function yes() {
    setBusy(true); setNote(null);
    try {
      const r = await fetch("/api/connect", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ challenge }) }), d = await r.json();
      if (r.ok) { setLink(back(d.code)); location.href = back(d.code); } else setNote({ en: d.message, ms: d.ms });
    } catch { setNote({ en: "That did not work. Check your connection, then try again.", ms: "Tidak berjaya. Periksa sambungan anda, kemudian cuba lagi." }); }
    setBusy(false);
  }
  return (
    <section className="page"><div className="wrap narrow words connect">
      {!challenge ? <><h1><T en="Start from the app" ms="Mulakan dari aplikasi" /></h1><p><T en="This page only works when the ScamShield app opens it. In the app, tap “Sign in”." ms="Halaman ini hanya berfungsi apabila dibuka oleh aplikasi ScamShield. Dalam aplikasi, ketik “Log masuk”." /></p><p><Link href="/download"><T en="Get the Android app" ms="Dapatkan aplikasi Android" /></Link></p></>
        : no ? <><h1><T en="Nothing was shared" ms="Tiada apa-apa dikongsi" /></h1><p><T en="The app was not signed in. You can close this page." ms="Aplikasi tidak dilog masuk. Anda boleh menutup halaman ini." /></p></>
        : link ? <><h1><T en="Go back to the app" ms="Kembali ke aplikasi" /></h1><p><T en="If the app did not open by itself, press the button. It works for two minutes." ms="Jika aplikasi tidak terbuka sendiri, tekan butang ini. Ia berfungsi selama dua minit." /></p><p><a className="button main" href={link}><T en="Open ScamShield" ms="Buka ScamShield" /></a></p></>
        : <><div className="split"><h1><T en="Sign in to the ScamShield app?" ms="Log masuk ke aplikasi ScamShield?" /></h1>{children}</div>
          <p><T en={<>You are signed in here as <b>{who}</b>. The app on this phone will be able to see your name, email address and plan, and use your second opinions.</>} ms={<>Anda telah log masuk di sini sebagai <b>{who}</b>. Aplikasi di telefon ini boleh melihat nama, alamat e-mel dan pelan anda, serta menggunakan pendapat kedua anda.</>} /></p>
          <p className="notice"><T en="Only say yes if you just tapped “Sign in” in the app yourself. If someone sent you this link, or is telling you what to press, choose No." ms="Tekan Ya hanya jika anda sendiri baru sahaja mengetik “Log masuk” dalam aplikasi. Jika seseorang menghantar pautan ini kepada anda, atau memberitahu anda apa yang perlu ditekan, pilih Tidak." /></p>
          <div className="pair"><button type="button" className="button main" disabled={busy} onClick={yes} data-track="connect yes">{busy ? <T en="Signing in" ms="Sedang log masuk" /> : <T en="Yes, sign in" ms="Ya, log masuk" />}</button><button type="button" className="button" onClick={() => setNo(true)} data-track="connect no"><T en="No" ms="Tidak" /></button></div>
          <p className="problem" aria-live="polite">{note?.[lang]}</p></>}
    </div></section>
  );
}
