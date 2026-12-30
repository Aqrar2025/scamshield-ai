"use client";
import { useEffect, useState } from "react";

const KEY = "scamshield-reloaded";
// A page left open while a new version went live asks for files that are gone. One reload fixes that.
const OLD = /ChunkLoadError|loading chunk|load chunk|dynamically imported module|importing a module script/i;

/** What someone sees when a page breaks in their browser: what to do next, and the reason to send us. Nothing is sent by itself. */
export function Trouble({ error }: { error: Error & { digest?: string } }) {
  const [ms, setMs] = useState(false), why = `${error?.name ?? "Error"}: ${error?.message ?? ""}`.slice(0, 300) + (error?.digest ? ` (${error.digest})` : "");
  useEffect(() => {
    try {
      setMs(localStorage.getItem("scamshield-language") === "ms");
      const last = Number(sessionStorage.getItem(KEY) ?? 0);
      if (OLD.test(why) && Date.now() - last > 60_000) { sessionStorage.setItem(KEY, String(Date.now())); location.reload(); }
    } catch { /* storage is off, so the buttons below do the work */ }
  }, [why]);
  return (
    <section className="page"><div className="wrap narrow" lang={ms ? "ms" : "en"} role="alert">
      <h1>{ms ? "Halaman ini berhenti berfungsi" : "This page stopped working"}</h1>
      <p>{ms ? "Muat semula untuk membuka versi terkini. Jika anda sedang mengubah sesuatu, semak sama ada ia telah disimpan." : "Reload it to get the newest version. If you were changing something, check that it was saved."}</p>
      <div className="pair"><button type="button" className="button main" onClick={() => location.reload()}>{ms ? "Muat semula" : "Reload"}</button><a className="button" href="/">{ms ? "Ke halaman utama" : "Go to the front page"}</a></div>
      <p className="fine">{ms ? "Jika ia berlaku lagi, hantar baris ini kepada kami:" : "If it happens again, send us this line:"} <code style={{ overflowWrap: "anywhere" }}>{why}</code></p>
    </div></section>
  );
}
