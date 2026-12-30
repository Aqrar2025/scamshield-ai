import type { NextConfig } from "next";
import { resolve } from "node:path";

const key = process.env.NEXT_PUBLIC_CLERK_PUBLISHABLE_KEY ?? "";
const clerk = key ? "https://" + Buffer.from(key.split("_")[2] ?? "", "base64").toString().replace(/\$$/, "") : "";
const posthog = "https://eu.i.posthog.com https://eu-assets.i.posthog.com";
const dev = process.env.NODE_ENV === "development";
// What Stripe's guide asks for: https://docs.stripe.com/security/guide. Only the payment page gets it.
const PAY = { script: "https://js.stripe.com https://*.js.stripe.com", connect: "https://api.stripe.com https://link.com https://*.link.com", frame: "https://js.stripe.com https://*.js.stripe.com https://hooks.stripe.com https://link.com https://*.link.com", img: "https://*.stripe.com https://*.link.com" };
const rules = (pay?: typeof PAY) => [
  "default-src 'self'",
  // The checker runs mmBERT as WebAssembly. That is all that 'wasm-unsafe-eval' allows.
  `script-src 'self' 'unsafe-inline' 'wasm-unsafe-eval' ${dev ? "'unsafe-eval'" : ""} ${clerk} https://challenges.cloudflare.com https://*.protect.clerk.com https://eu-assets.i.posthog.com ${pay?.script ?? ""}`,
  `connect-src 'self' https://raw.githubusercontent.com/Aqrar2025/scamshield-ai/ ${clerk} https://*.protect.clerk.com:* ${posthog}${dev ? " ws:" : ""} ${pay?.connect ?? ""}`,
  `img-src 'self' data: https://img.clerk.com ${pay?.img ?? ""}`,
  "style-src 'self' 'unsafe-inline'", "font-src 'self'", "worker-src 'self' blob:",
  `frame-src https://challenges.cloudflare.com https://*.protect.clerk.com ${pay?.frame ?? ""}`, "form-action 'self'", "frame-ancestors 'none'", "base-uri 'none'", "object-src 'none'",
].join("; ");

const config: NextConfig = {
  poweredByHeader: false,
  outputFileTracingRoot: resolve(import.meta.dirname, ".."),
  turbopack: { root: resolve(import.meta.dirname, "..") },
  /** Live sign-in works on one address only, so the project's other Vercel address leads there. */
  async redirects() {
    const site = process.env.SITE_URL;
    return site?.startsWith("https://") ? [{ source: "/:path*", has: [{ type: "host", value: "scamshield-ai-ap-0936.vercel.app" }], destination: `${site}/:path*`, permanent: false }] : [];
  },
  async headers() {
    return [
      { source: "/(.*)", headers: [
        { key: "Content-Security-Policy", value: rules() }, { key: "X-Content-Type-Options", value: "nosniff" }, { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
        { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" }, { key: "Strict-Transport-Security", value: "max-age=63072000; includeSubDomains" } ] },
      // Later rules win, so this replaces the one above on the payment page alone.
      { source: "/checkout", headers: [{ key: "Content-Security-Policy", value: rules(PAY) }, { key: "Permissions-Policy", value: 'camera=(), microphone=(), geolocation=(), payment=(self "https://js.stripe.com" "https://checkout.stripe.com")' }] },
    ];
  },
};
export default config;
