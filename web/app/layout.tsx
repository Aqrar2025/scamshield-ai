import "@fontsource-variable/atkinson-hyperlegible-next";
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
export const viewport: Viewport = { themeColor: "#071330", viewportFit: "cover" };

export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <ClerkProvider signInUrl="/sign-in" signUpUrl="/sign-up" signUpFallbackRedirectUrl="/account" signInFallbackRedirectUrl="/account" afterSignOutUrl="/" telemetry={false}
      appearance={{ variables: { colorPrimary: "#1F55E0", colorForeground: "#0A1838", borderRadius: "12px", fontFamily: "inherit" } }}>
      <html lang="en"><body><LangProvider>
        <a className="skip" href="#main">Skip to the page</a>
        <Header />
        <main id="main">{children}</main>
        <Footer address={new URL(process.env.SITE_URL ?? "http://localhost:3000").host} />
        <Statistics />
      </LangProvider></body></html>
    </ClerkProvider>
  );
}
