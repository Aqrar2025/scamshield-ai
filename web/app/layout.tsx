import "@fontsource-variable/atkinson-hyperlegible-next";
import "@fontsource-variable/figtree";
import "./globals.css";
import { ClerkProvider } from "@clerk/nextjs";
import type { Metadata, Viewport } from "next";
import { Footer, Header } from "@/components/frame";
import { LangProvider } from "@/components/lang";
import { Statistics } from "@/components/statistics";

export const metadata: Metadata = {
  metadataBase: new URL(process.env.SITE_URL ?? "http://localhost:3000"),
  title: { default: "ScamShield AI: check a message before you believe it", template: "%s | ScamShield AI" },
  description: "Paste a suspicious message, link or phone number and see exactly what is wrong with it. It runs in your browser, in English and Malay.",
  openGraph: { title: "ScamShield AI", description: "Paste a suspicious message and see exactly what is wrong with it.", type: "website", locale: "en_MY" },
};
export const viewport: Viewport = { themeColor: "#030A24", viewportFit: "cover" };

export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <ClerkProvider signInUrl="/sign-in" signUpUrl="/sign-up" signUpFallbackRedirectUrl="/account" signInFallbackRedirectUrl="/account" afterSignOutUrl="/" telemetry={false}
      appearance={{ variables: { colorPrimary: "#0B5FFF", colorPrimaryForeground: "#FFFFFF", colorForeground: "var(--text)", colorMutedForeground: "var(--soft)", colorBackground: "var(--solid)", colorInput: "var(--field)", colorInputForeground: "var(--text)", colorNeutral: "var(--text)", colorDanger: "var(--crit)", borderRadius: "14px", fontFamily: "inherit" }, elements: { socialButtonsBlockButton: { border: "1px solid var(--line)" }, socialButtonsBlockButtonText: { color: "var(--text)", opacity: 1 }, footerActionLink: { color: "var(--link)" }, formFieldAction: { color: "var(--link)" }, formResendCodeLink: { color: "var(--link)" }, identityPreviewEditButton: { color: "var(--link)" }, footer: { background: "var(--solid)" }, cardBox: { border: "1px solid var(--line)", boxShadow: "var(--lift)" } } }}>
      <html lang="en" data-theme="dark" suppressHydrationWarning><head><script dangerouslySetInnerHTML={{ __html: `try{if(localStorage.getItem("scamshield-theme")==="light")document.documentElement.dataset.theme="light"}catch(e){}` }} /></head><body><LangProvider>
        <a className="skip" href="#main">Skip to the page</a>
        <Header />
        <main id="main">{children}</main>
        <Footer address={new URL(process.env.SITE_URL ?? "http://localhost:3000").host} />
        <Statistics />
      </LangProvider></body></html>
    </ClerkProvider>
  );
}
