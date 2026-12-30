"use client";
import "./globals.css";
import { Trouble } from "@/components/trouble";

/** Used only when the header, the footer or sign-in itself breaks, so it draws the whole document. */
export default function AllBroken({ error }: { error: Error & { digest?: string } }) {
  return <html lang="en" data-theme="dark"><head><title>ScamShield AI</title></head><body><main id="main"><Trouble error={error} /></main></body></html>;
}
