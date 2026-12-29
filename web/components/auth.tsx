"use client";
import { SignIn, SignUp, useAuth, useSignIn, useSignUp } from "@clerk/nextjs";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect, useRef, useState } from "react";
import { EMAIL, ERR, explain, goal, NAME, type Say, SHORTEST, type Why } from "@/lib/auth";
import { AuthArt } from "./auth-art";
import { Icon } from "./icons";
import { T, useLang } from "./lang";

export type Step = "in" | "up" | "code" | "new";
const HEAD: Record<Step, [Say, Say]> = {
  in: [{ en: "Good to see you again", ms: "Selamat kembali" }, { en: "Sign in for second opinions.", ms: "Log masuk untuk pendapat kedua." }],
  up: [{ en: "Create your account", ms: "Buka akaun anda" }, { en: "It is free, and one minute is enough.", ms: "Ia percuma, dan hanya mengambil masa seminit." }],
  code: [{ en: "Check your email", ms: "Semak e‑mel anda" }, { en: "We sent you a 6-digit code.", ms: "Kami telah menghantar kod 6 digit." }],
  new: [{ en: "Choose a new password", ms: "Pilih kata laluan baharu" }, { en: "Then you are signed in.", ms: "Selepas itu anda dilog masuk." }],
};

/** Everything that can be seen. It knows nothing about Clerk, so it can be drawn and tested without it. */
export function AuthView({ step, why, busy, resent, sentTo, onSwitch, onIn, onUp, onForgot, onCode, onResend, onNew, onGoogle, onStandard }: {
  step: Step; why: Why | null; busy: boolean; resent: boolean; sentTo: string; onSwitch: (s: "in" | "up") => void; onIn: (who: string, password: string) => void; onUp: (email: string, name: string, password: string, agreed: boolean) => void;
  onForgot: (who: string) => void; onCode: (code: string) => void; onResend: () => void; onNew: (password: string) => void; onGoogle: () => void; onStandard: () => void;
}) {
  const { lang } = useLang(), t = (s: Say) => s[lang], up = step === "up", first = step === "in" || up;
  const [who, setWho] = useState(""), [name, setName] = useState(""), [password, setPassword] = useState(""), [shown, setShown] = useState(false), [agreed, setAgreed] = useState(false), [code, setCode] = useState(""), [phase, setPhase] = useState<"open" | "ready">("open");
  const next = useRef<HTMLInputElement>(null);
  // The opening plays once per visit, and not at all for people who asked their device for less motion.
  useEffect(() => {
    let seen = matchMedia("(prefers-reduced-motion: reduce)").matches; try { seen ||= sessionStorage.getItem("auth-opened") === "1"; sessionStorage.setItem("auth-opened", "1"); } catch { /* plays again next time */ }
    if (seen) { setPhase("ready"); return; }
    const w = setTimeout(() => setPhase("ready"), 950); return () => clearTimeout(w);
  }, []);
  useEffect(() => { if (!first) { setPassword(""); setCode(""); setShown(false); next.current?.focus({ preventScroll: true }); } }, [step, first]);
  const submit = (e: React.FormEvent) => { e.preventDefault(); if (busy) return; if (step === "in") onIn(who, password); else if (up) onUp(who, name, password, agreed); else if (step === "code") onCode(code); else onNew(password); };
  const secret = (fresh: boolean) => <div className="auth-field"><label htmlFor="auth-password">{step === "new" ? t({ en: "New password", ms: "Kata laluan baharu" }) : t({ en: "Password", ms: "Kata laluan" })}</label>
    <div className="auth-secret"><input id="auth-password" ref={step === "new" ? next : undefined} type={shown ? "text" : "password"} autoComplete={fresh ? "new-password" : "current-password"} value={password} maxLength={200} onChange={(e) => setPassword(e.target.value)} aria-describedby={fresh ? "auth-hint" : undefined} />
      <button type="button" onClick={() => setShown(!shown)} aria-pressed={shown}>{shown ? t({ en: "Hide", ms: "Sembunyi" }) : t({ en: "Show", ms: "Tunjuk" })}<span className="hidden"> {t({ en: "password", ms: "kata laluan" })}</span></button></div></div>;
  const hint = <p id="auth-hint" className="fine">{t({ en: `At least ${SHORTEST} characters. Three or four random words work well.`, ms: `Sekurang-kurangnya ${SHORTEST} aksara. Tiga atau empat perkataan rawak pun memadai.` })}</p>;
  const label = busy ? { en: "One moment", ms: "Sebentar" } : { in: { en: "Sign in", ms: "Log masuk" }, up: { en: "Create account", ms: "Buka akaun" }, code: { en: "Continue", ms: "Teruskan" }, new: { en: "Save and sign in", ms: "Simpan dan log masuk" } }[step];
  return (
    <section className="page auth" data-step={step} data-phase={phase}><div className="auth-card">
      <AuthArt step={step} />
      <div className="auth-words" key={step}><h1>{t(HEAD[step][0])}</h1><p>{t(HEAD[step][1])}</p></div>
      <div className="auth-panel">
        <svg className="auth-edge" viewBox="0 0 400 40" preserveAspectRatio="none" aria-hidden="true"><path d="M0 40V22C70 20 140 14 200 0c60 14 130 20 200 22v18z" /></svg>
        <form onSubmit={submit} noValidate>
          <p className="problem" role="alert">{why ? t(ERR[why]) : ""}</p>
          {why === "other" && <button type="button" className="button" onClick={onStandard} data-track="sign in standard"><T en="Use the standard form" ms="Guna borang biasa" /></button>}
          {first && <>
            <div className="auth-field"><label htmlFor="auth-who">{up ? t({ en: "Email address", ms: "Alamat e-mel" }) : t({ en: "Email or username", ms: "E-mel atau nama pengguna" })}</label><input id="auth-who" type={up ? "email" : "text"} inputMode="email" autoCapitalize="none" spellCheck={false} autoComplete={up ? "email" : "username"} value={who} maxLength={254} onChange={(e) => setWho(e.target.value)} /></div>
            <div className="fold" data-open={up} inert={!up}><div><div className="auth-field"><label htmlFor="auth-name">{t({ en: "Username", ms: "Nama pengguna" })}</label><input id="auth-name" autoCapitalize="none" spellCheck={false} autoComplete={up ? "username" : "off"} value={name} maxLength={64} onChange={(e) => setName(e.target.value)} /></div></div></div>
            {secret(up)}
            <div className="fold" data-open={up} inert={!up}><div>{hint}
              <label className="auth-agree"><input type="checkbox" checked={agreed} onChange={(e) => setAgreed(e.target.checked)} /><span><T en={<>I agree to the <Link href="/terms" target="_blank">terms</Link> and have read the <Link href="/privacy" target="_blank">privacy policy</Link>.</>} ms={<>Saya bersetuju dengan <Link href="/terms" target="_blank">terma</Link> dan telah membaca <Link href="/privacy" target="_blank">dasar privasi</Link>.</>} /></span></label></div></div>
            <div className="fold" data-open={!up} inert={up}><div><button type="button" className="auth-text end" onClick={() => onForgot(who)} disabled={busy} data-track="forgot password"><T en="Forgot password?" ms="Lupa kata laluan?" /></button></div></div>
          </>}
          {step === "code" && <><p><T en={<>Type the code we sent to <b>{sentTo}</b>. Nobody from ScamShield will ever ask you for it.</>} ms={<>Taip kod yang kami hantar ke <b>{sentTo}</b>. Tiada sesiapa daripada ScamShield akan memintanya.</>} /></p>
            <div className="auth-field"><label htmlFor="auth-code"><T en="Code" ms="Kod" /></label><input id="auth-code" className="auth-code" ref={next} inputMode="numeric" autoComplete="one-time-code" value={code} onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))} /></div></>}
          {step === "new" && <>{secret(true)}{hint}</>}
          <div id="clerk-captcha" />
          <button type="submit" className="button main wide" disabled={busy} data-track={`auth ${step}`}>{t(label)}</button>
          {step === "code" && <button type="button" className="auth-text" onClick={onResend} disabled={busy}>{resent ? <T en="A new code is on its way" ms="Kod baharu sedang dihantar" /> : <T en="Send a new code" ms="Hantar kod baharu" />}</button>}
          {first ? <><p className="auth-or"><span><T en="or" ms="atau" /></span></p><button type="button" className="button wide" onClick={onGoogle} disabled={busy} data-track="auth google"><T en="Continue with Google" ms="Teruskan dengan Google" /></button>
            <p className="auth-switch">{up ? <T en="Already have an account?" ms="Sudah mempunyai akaun?" /> : <T en="New here?" ms="Baru di sini?" />} <button type="button" className="auth-text" onClick={() => onSwitch(up ? "in" : "up")} data-track={up ? "auth to sign in" : "auth to sign up"}>{up ? <T en="Sign in" ms="Log masuk" /> : <T en="Create an account" ms="Buka akaun" />}</button></p></>
            : <button type="button" className="auth-text auth-back" onClick={() => onSwitch("in")}><Icon name="arrow" size={18} /><T en="Back to sign in" ms="Kembali ke log masuk" /></button>}
        </form>
      </div>
    </div></section>
  );
}

class Stop extends Error { constructor(readonly why: Why) { super(why); } }
/** Our own screens in front of Clerk, which still does all the checking. [rest] is one of Clerk's own addresses, such as the way back from Google; those keep Clerk's box. */
export function Auth({ rest }: { rest: boolean }) {
  const path = usePathname(), side = path.startsWith("/sign-up") ? "up" : "in", { isLoaded, isSignedIn } = useAuth(), { signIn } = useSignIn(), { signUp } = useSignUp();
  const [later, setLater] = useState<"code" | "new" | null>(null), [why, setWhy] = useState<Why | null>(null), [busy, setBusy] = useState(false), [resent, setResent] = useState(false), [sentTo, setSentTo] = useState(""), [standard, setStandard] = useState(rest);
  const verify = useRef<(code: string) => Promise<void>>(undefined), again = useRef<() => Promise<{ error: unknown }>>(undefined), leaving = useRef(false);
  const to = () => goal(location.search, location.origin);
  useEffect(() => { if (isLoaded && isSignedIn && !leaving.current && !rest) { leaving.current = true; location.replace(to()); } }, [isLoaded, isSignedIn, rest]);

  if (standard) return <section className="page centre">{side === "up" ? <SignUp /> : <SignIn />}</section>;

  const must = (r: { error: unknown }) => { if (r.error) throw r.error; };
  async function run(f: () => Promise<void>) {
    if (busy) return;
    setBusy(true); setWhy(null); setResent(false);
    // Clerk's own calls wait until it has loaded. If it never does, say so instead of waiting for ever.
    let late: ReturnType<typeof setTimeout> | undefined;
    try { await Promise.race([f(), new Promise<never>((_, no) => { late = setTimeout(() => no(new Stop("offline")), 25_000); })]); } catch (e) { setWhy(e instanceof Stop ? e.why : e instanceof TypeError ? "offline" : explain(e)); } finally { clearTimeout(late); }
    if (!leaving.current) setBusy(false);
  }
  const leave = ({ decorateUrl }: { decorateUrl: (u: string) => string }) => { location.assign(decorateUrl(to())); };
  async function waitForCode(who: string, send: () => Promise<{ error: unknown }>, then: (code: string) => Promise<void>) { must(await send()); again.current = send; verify.current = then; setSentTo(who); setLater("code"); }
  /** Whatever Clerk wants next for this sign-in. A code by email is usual on a device it does not know. */
  async function go() {
    const s: string | null = signIn.status;
    if (s === "complete") { leaving.current = true; const r = await signIn.finalize({ navigate: leave }); if (r.error) { leaving.current = false; throw r.error; } return; }
    if (s === "needs_new_password") { setLater("new"); return; }
    const f = signIn.supportedSecondFactors?.find((x) => x.strategy === "email_code");
    if ((s === "needs_second_factor" || s === "needs_client_trust") && f) return waitForCode("safeIdentifier" in f ? String(f.safeIdentifier) : "", () => signIn.mfa.sendEmailCode(), async (code) => { must(await signIn.mfa.verifyEmailCode({ code })); await go(); });
    throw new Stop("other");
  }
  return <AuthView step={later ?? side} why={why} busy={busy} resent={resent} sentTo={sentTo} onStandard={() => setStandard(true)}
    onSwitch={(s) => { setLater(null); setWhy(null); if (s !== side) history.pushState(null, "", `/sign-${s}${location.search}`); }}
    onIn={(who, password) => run(async () => { if (!who.trim() || !password) throw new Stop("empty"); must(await signIn.password({ identifier: who.trim(), password })); await go(); })}
    onUp={(email, name, password, agreed) => run(async () => {
      const mail = email.trim(), user = name.trim();
      if (!EMAIL.test(mail)) throw new Stop("email"); if (!NAME.test(user)) throw new Stop("name"); if (password.length < SHORTEST) throw new Stop("short"); if (!agreed) throw new Stop("agree");
      must(await signUp.password({ emailAddress: mail, username: user, password, legalAccepted: true }));
      const end = async () => { if (signUp.status !== "complete") throw new Stop("other"); leaving.current = true; const r = await signUp.finalize({ navigate: leave }); if (r.error) { leaving.current = false; throw r.error; } };
      if (signUp.status === "complete") return end();
      if (!signUp.unverifiedFields.includes("email_address")) throw new Stop("other");
      await waitForCode(mail, () => signUp.verifications.sendEmailCode(), async (code) => { must(await signUp.verifications.verifyEmailCode({ code })); await end(); });
    })}
    onForgot={(who) => run(async () => { if (!who.trim()) throw new Stop("empty"); must(await signIn.create({ identifier: who.trim() })); await waitForCode(who.trim(), () => signIn.resetPasswordEmailCode.sendCode(), async (code) => { must(await signIn.resetPasswordEmailCode.verifyCode({ code })); await go(); }); })}
    onCode={(code) => run(async () => { if (code.length !== 6) throw new Stop("code"); if (!verify.current) throw new Stop("old"); await verify.current(code); })}
    onResend={() => run(async () => { if (!again.current) throw new Stop("old"); must(await again.current()); setResent(true); })}
    onNew={(password) => run(async () => { if (password.length < SHORTEST) throw new Stop("short"); must(await signIn.resetPasswordEmailCode.submitPassword({ password, signOutOfOtherSessions: true })); await go(); })}
    onGoogle={() => run(async () => { must(await signIn.sso({ strategy: "oauth_google", redirectUrl: to(), redirectCallbackUrl: `/sign-in/sso-callback${location.search}` })); })} />;
}
