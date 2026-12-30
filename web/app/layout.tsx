import "@fontsource-variable/atkinson-hyperlegible-next";
import "@fontsource-variable/figtree";
import "./globals.css";
import type { Metadata, Viewport } from "next";
import { Accounts } from "@/components/accounts";
import { Footer, Header } from "@/components/frame";
import { LangProvider } from "@/components/lang";
import { Notice } from "@/components/notice";
import { Offline } from "@/components/offline";
import { Statistics } from "@/components/statistics";

export const metadata: Metadata = {
  metadataBase: new URL(process.env.SITE_URL ?? "http://localhost:3000"),
  title: { default: "ScamShield AI: check a message before you believe it", template: "%s | ScamShield AI" },
  description: "Paste a suspicious message, link or phone number and see exactly what is wrong with it. It runs in your browser, in English and Malay.",
  openGraph: { title: "ScamShield AI", description: "Paste a suspicious message and see exactly what is wrong with it.", type: "website", locale: "en_MY", siteName: "ScamShield AI" },
  twitter: { card: "summary_large_image" }, icons: { apple: "/icons/180" }, appleWebApp: { capable: true, title: "ScamShield", statusBarStyle: "black-translucent" },
};
export const viewport: Viewport = { themeColor: "#030A24", viewportFit: "cover" };

export default function Layout({ children }: { children: React.ReactNode }) {
  return (
    <html lang="en" data-theme="dark" suppressHydrationWarning><head><script dangerouslySetInnerHTML={{ __html: `try{if(localStorage.getItem("scamshield-theme")==="light")document.documentElement.dataset.theme="light"}catch(e){}` }} /></head><body><LangProvider><Accounts>
        <a className="skip" href="#main">Skip to the page</a>
        <Header />
        <Notice />
        <main id="main">{children}</main>
        <Statistics />
        <Footer address={new URL(process.env.SITE_URL ?? "http://localhost:3000").host} />
        <Offline />
      </Accounts></LangProvider></body></html>
  );
}
