import type { Metadata } from "next";
import Link from "next/link";
import { APP } from "@/lib/app";
export const metadata: Metadata = { title: "Get the Android app", description: `ScamShield AI ${APP.version} for ${APP.android}.` };

export default function Download() {
  return (
    <section className="page"><div className="wrap narrow words">
      <h1>Get the Android app</h1>
      <p className="intro">Free, with no account. It checks messages on your phone, even without internet.</p>
      <p className="get"><a className="button main" href={APP.file} data-track="download app">Download ScamShield {APP.version}</a><span>{APP.size}, {APP.android}</span></p>
      <p className="notice">This is a hackathon prototype. We have tested it on an Android emulator, but not yet on real phones.</p>
      <h2>How to install it</h2>
      <ol>
        <li>Open this page on your Android phone and tap the download button.</li>
        <li>Open the downloaded file. Android asks whether this browser may install apps. Allow it, then tap Install.</li>
        <li>Afterwards, turn that permission off again in Android’s settings.</li>
      </ol>
      <h2>Is it safe to install an app from a website?</h2>
      <p>Usually not, and our own app will tell you so. Scammers often send fake apps this way. ScamShield is not on Google Play yet, so only download it from this page, and never from a link someone sends you.</p>
      <p>If Google Play Protect blocks it, please leave Play Protect on. The <Link href="/" data-track="checker from download">checker on this site</Link> gives the same kind of result without installing anything.</p>
      <details><summary data-track="file fingerprint">Check that the file is ours</summary><p>Its SHA-256 fingerprint should be:</p><p><code>{APP.sha256}</code></p></details>
      <h2>On an iPhone or computer?</h2>
      <p>There is no app for those. Use the <Link href="/" data-track="checker from download iphone">checker on this site</Link> instead.</p>
    </div></section>
  );
}
