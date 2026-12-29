"use client";
import type { msMY } from "@clerk/localizations/ms-MY";
import { ClerkProvider } from "@clerk/nextjs";
import { useEffect, useState } from "react";
import { useLang } from "./lang";

// Clerk's Malay says "daftar masuk". The rest of this site says "log masuk", so its texts are brought in line.
const WORDS: [RegExp, string][] = [[/Mendaftar masuk\.\.\./g, "Sedang log masuk..."], [/Didaftarkan masuk/g, "Telah log masuk"], [/Pendaftaran masuk/g, "Log masuk"], [/pendaftaran masuk/g, "log masuk"], [/Mendaftar masuk|Daftar masuk/g, "Log masuk"], [/mendaftar masuk|daftar masuk/g, "log masuk"], [/Mendaftar keluar|Daftar keluar/g, "Log keluar"], [/mendaftar keluar|daftar keluar/g, "log keluar"]];
const align = (v: unknown): unknown => typeof v === "string" ? WORDS.reduce((s, [a, b]) => s.replace(a, b), v) : v && typeof v === "object" ? Object.fromEntries(Object.entries(v).map(([k, x]) => [k, align(x)])) : v;
const start = (title: string, subtitle: string) => ({ title, titleCombined: title, subtitle, subtitleCombined: subtitle });
const EN = { signIn: { start: start("Sign in to ScamShield", "Good to see you again.") }, signUp: { start: start("Create your account", "It is free, and one minute is enough.") } };
type Words = React.ComponentProps<typeof ClerkProvider>["localization"];
const malay = (texts: typeof msMY): Words => {
  const m = align(texts) as typeof msMY;
  return { ...m, signIn: { ...m.signIn, start: { ...m.signIn?.start, ...start("Log masuk ke ScamShield", "Selamat kembali.") } }, signUp: { ...m.signUp, start: { ...m.signUp?.start, ...start("Buka akaun anda", "Ia percuma, dan hanya mengambil masa seminit.") } } };
};
const LOOK = {
  variables: { colorPrimary: "#0B5FFF", colorPrimaryForeground: "#FFFFFF", colorForeground: "var(--text)", colorMutedForeground: "var(--soft)", colorBackground: "var(--solid)", colorInput: "var(--field)", colorInputForeground: "var(--text)", colorNeutral: "var(--text)", colorDanger: "var(--crit)", borderRadius: "14px", fontFamily: "inherit" },
  elements: { socialButtonsBlockButton: { border: "1px solid var(--line)" }, socialButtonsBlockButtonText: { color: "var(--text)", opacity: 1 }, footerActionLink: { color: "var(--link)" }, formFieldAction: { color: "var(--link)" }, formResendCodeLink: { color: "var(--link)" }, identityPreviewEditButton: { color: "var(--link)" }, footer: { background: "var(--solid)" }, cardBox: { border: "1px solid var(--line)", boxShadow: "var(--lift)" } },
};

/** Sign-in for the whole site, in the language the visitor chose. */
export function Accounts({ children }: { children: React.ReactNode }) {
  const { lang } = useLang(), [ms, setMs] = useState<Words>();
  // The Malay texts are fetched only when Malay is chosen, so other visitors do not wait for them. If that fails, sign-in stays in English.
  useEffect(() => { if (lang === "ms" && !ms) import("@clerk/localizations/ms-MY").then((x) => setMs(malay(x.msMY))).catch(() => {}); }, [lang, ms]);
  return <ClerkProvider signInUrl="/sign-in" signUpUrl="/sign-up" signUpFallbackRedirectUrl="/account" signInFallbackRedirectUrl="/account" afterSignOutUrl="/" telemetry={false} localization={(lang === "ms" && ms) || EN} appearance={LOOK}>{children}</ClerkProvider>;
}
