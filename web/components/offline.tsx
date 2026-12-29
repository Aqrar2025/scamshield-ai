"use client";
import { useEffect, useState } from "react";
import { T } from "./lang";

/** Turns on offline use after the page has loaded, and says so when the internet is gone. */
export function Offline() {
  const [off, setOff] = useState(false);
  useEffect(() => {
    const see = () => setOff(!navigator.onLine); see(); addEventListener("online", see); addEventListener("offline", see);
    if ("serviceWorker" in navigator && isSecureContext && process.env.NODE_ENV === "production") navigator.serviceWorker.register("/sw.js").catch(() => { /* the site works the same without it */ });
    return () => { removeEventListener("online", see); removeEventListener("offline", see); };
  }, []);
  return off ? <p className="offline" role="status"><T en="No internet. Checking, the scam guide and practice still work." ms="Tiada internet. Semakan, panduan penipuan dan latihan masih berfungsi." /></p> : null;
}
