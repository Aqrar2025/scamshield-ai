"use client";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import { type Every, NAME, OPINIONS, type Paid, PRICE, PRICE_YEAR } from "@/lib/plans";
import { T, useLang } from "./lang";

// Stripe asks that its script always comes from its own address. This is the release that goes with the Stripe version on our server.
const SCRIPT = "https://js.stripe.com/endive/stripe.js";
// Chosen in Stripe's Checkout Studio.
const APPEARANCE = { theme: "stripe", labels: "auto", inputs: "spaced", variables: { borderRadius: "4px", colorBackground: "#ffffff", colorDanger: "#df1b41", colorPrimary: "#0570de", colorSuccess: "#00c853", colorText: "#30313d", fontFamily: "default", fontSizeBase: "16px", spacingUnit: "4px" } };

type Actions = { type: "success"; actions: { getSession(): { total?: { total?: { amount?: string } } }; confirm(o: { formConfirmEvent: unknown }): Promise<unknown> } } | { type: "error"; error: { message: string } };
type Form = { mount(where: HTMLElement): void; destroy?(): void; on(event: string, then: (e: unknown) => void): void };
type StripeJs = (key: string, o: { locale: string }) => { initCheckoutFormSdk(o: { clientSecret: string; appearance: typeof APPEARANCE }): { createForm(o: { layout: string }): Form; loadActions(): Promise<Actions> } };
type Words = { en: string; ms: string; have?: boolean };

const BLOCKED = { en: "Stripe’s card form did not load. A blocker in your browser may have stopped it. Allow js.stripe.com for this site, then try again. You have not been charged.", ms: "Borang kad Stripe tidak dimuatkan. Penyekat dalam pelayar anda mungkin menghalangnya. Benarkan js.stripe.com untuk laman ini, kemudian cuba lagi. Anda tidak dicaj." };
const OFFLINE = { en: "That did not work. Check your connection, then try again.", ms: "Tidak berjaya. Periksa sambungan anda, kemudian cuba lagi." };
const NOT_READY = { en: "The payment form is not set up yet.", ms: "Borang pembayaran belum disediakan." };
const FAILED = { en: "The payment did not go through. Check the form, then try again.", ms: "Pembayaran tidak berjaya. Semak borang itu, kemudian cuba lagi." };

let loading: Promise<StripeJs> | undefined;
const stripeJs = () => (loading ??= new Promise<StripeJs>((ok, no) => {
  const s = document.createElement("script"), fail = () => { loading = undefined; s.remove(); no(BLOCKED); };
  s.src = SCRIPT; s.onerror = fail; s.onload = () => { const S = (window as unknown as { Stripe?: StripeJs }).Stripe; if (S) ok(S); else fail(); };
  document.head.append(s);
}));

export function PayForm({ plan, every, again, publishableKey, test }: { plan: Paid; every: Every; again: boolean; publishableKey: string; test: boolean }) {
  const once = every === "once", yearly = every === "year", { lang } = useLang(), box = useRef<HTMLDivElement>(null), busy = useRef(false), form = useRef<Form | null>(null);
  const [state, setState] = useState<"loading" | "ready" | "stopped">("loading"), [note, setNote] = useState<Words | null>(null), [total, setTotal] = useState("");
  const open = useCallback(async () => {
    if (busy.current) return;
    busy.current = true; setState("loading"); setNote(null); form.current?.destroy?.(); form.current = null;
    const stop = (w: Words) => { setNote(w); setState("stopped"); };
    try {
      if (!publishableKey) throw NOT_READY;
      const Stripe = await stripeJs();
      const r = await fetch("/api/checkout", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ plan, every }) }).catch(() => { throw OFFLINE; }), d = await r.json().catch(() => { throw OFFLINE; });
      if (!r.ok || !d.client_secret) throw { en: d.message ?? OFFLINE.en, ms: d.ms ?? OFFLINE.ms, have: r.status === 409 };
      let locale = "en"; try { if (localStorage.getItem("scamshield-language") === "ms") locale = "ms"; } catch { /* English */ }
      const checkout = Stripe(publishableKey, { locale }).initCheckoutFormSdk({ clientSecret: d.client_secret, appearance: APPEARANCE }), f = (form.current = checkout.createForm({ layout: "expanded" }));
      f.on("ready", () => setState("ready")); f.on("loaderror", () => stop(BLOCKED));
      f.mount(box.current!);
      const a = await checkout.loadActions();
      if (a.type === "error") throw { en: a.error.message, ms: a.error.message };
      setTotal(a.actions.getSession().total?.total?.amount ?? "");
      // Stripe shows what is wrong inside the form itself. This only catches what stops it from trying at all. A good payment goes on to the account page.
      f.on("confirm", async (event) => { setNote(null); try { await a.actions.confirm({ formConfirmEvent: event }); } catch { setNote(FAILED); } });
    } catch (e) { stop((e as Partial<Words>)?.en ? (e as Words) : OFFLINE); }
    finally { busy.current = false; }
  }, [plan, every, publishableKey]);
  useEffect(() => { open(); }, [open]);

  return (
    <section className="page"><div className="wrap pay">
      <div className="summary">
        <h1><T en={`Get ${NAME[plan]}`} ms={`Dapatkan ${NAME[plan]}`} /></h1>
        <p className="price"><b>{total || (yearly ? PRICE_YEAR : PRICE)[plan]}</b> {yearly ? <T en="a year" ms="setahun" /> : once ? <T en="for one month" ms="untuk sebulan" /> : <T en="a month" ms="sebulan" />}</p>
        {/* Plain links on purpose: each choice starts a new payment, and this page has its own security rules. */}
        <div className="pay-how" role="group" aria-label={lang === "ms" ? "Cara membayar" : "How to pay"}>{([["month", "", "Every month", "Setiap bulan", "Card, Google Pay or Apple Pay", "Kad, Google Pay atau Apple Pay"], ["year", "&every=year", "Every year", "Setiap tahun", `${PRICE_YEAR[plan]}, two months free`, `${PRICE_YEAR[plan]}, dua bulan percuma`], ["once", "&once=1", "One month only", "Sebulan sahaja", "Also with GrabPay", "Boleh juga dengan GrabPay"]] as const).map(([is, q, en, ms, sub, subMs]) => <a key={q} href={`/checkout?plan=${plan}${q}`} aria-current={is === every ? "true" : undefined} data-track={`pay ${is}`}><b><T en={en} ms={ms} /></b><span><T en={sub} ms={subMs} /></span></a>)}</div>
        {again && <p className="notice"><T en="That payment was not finished, and you were not charged. You can try again." ms="Pembayaran itu tidak selesai, dan anda tidak dicaj. Anda boleh mencuba lagi." /></p>}
        <p><T en={`${OPINIONS[plan]} second opinions a month, detailed analysis and your check history${plan === "pro" ? ", with monthly reports and first priority" : ""}.`} ms={`${OPINIONS[plan]} pendapat kedua sebulan, analisis terperinci dan sejarah semakan anda${plan === "pro" ? ", serta laporan bulanan dan keutamaan pertama" : ""}.`} /></p>
        <p className="fine">{once ? <T en={<>You pay once. It does not renew, and {NAME[plan]} stops by itself after a month. Read the <Link href="/terms#plus">terms</Link> and <Link href="/terms#refunds">refunds</Link>.</>} ms={<>Anda membayar sekali sahaja. Ia tidak diperbaharui, dan {NAME[plan]} tamat sendiri selepas sebulan. Baca <Link href="/terms#plus">terma</Link> dan <Link href="/terms#refunds">bayaran balik</Link>.</>} /> : <T en={<>It renews every {yearly ? "year" : "month"} until you cancel, which you can do on your account page. Read the <Link href="/terms#plus">terms</Link> and <Link href="/terms#refunds">refunds</Link>.</>} ms={<>Ia diperbaharui setiap {yearly ? "tahun" : "bulan"} sehingga anda membatalkannya di halaman akaun. Baca <Link href="/terms#plus">terma</Link> dan <Link href="/terms#refunds">bayaran balik</Link>.</>} />}</p>
        <p className="fine"><T en="Google Pay shows in Chrome when a card is saved in your Google account, and Apple Pay in Safari on an Apple device." ms="Google Pay dipaparkan dalam Chrome apabila ada kad disimpan dalam akaun Google anda, dan Apple Pay dalam Safari pada peranti Apple." /></p>
        <p className="fine"><T en="The card form belongs to Stripe. We never see your card number." ms="Borang kad ini milik Stripe. Kami tidak pernah melihat nombor kad anda." /></p>
        {test && <p className="notice"><T en="Test mode: use a test card, not a real one. No money moves." ms="Mod ujian: gunakan kad ujian, bukan kad sebenar. Tiada wang bergerak." /></p>}
        <p><Link href="/plans"><T en="Back to the plans" ms="Kembali ke pelan" /></Link></p>
      </div>
      <div className="card-form">
        <p role="status" className={state === "loading" ? undefined : "hidden"}>{state === "loading" ? <T en="Loading Stripe’s secure form" ms="Memuatkan borang selamat Stripe" /> : null}</p>
        <div ref={box} id="checkout-form" hidden={state === "stopped"} />
        <p className="wrong" role="alert">{note?.[lang]}</p>
        {state === "stopped" && (note?.have ? <a className="button main" href="/account"><T en="Open your account" ms="Buka akaun anda" /></a> : <button type="button" className="button main" onClick={open}><T en="Try again" ms="Cuba lagi" /></button>)}
      </div>
    </div></section>
  );
}
