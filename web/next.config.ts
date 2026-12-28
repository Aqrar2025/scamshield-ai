import type { NextConfig } from "next";
import { resolve } from "node:path";

const key = process.env.NEXT_PUBLIC_CLERK_PUBLISHABLE_KEY ?? "";
const clerk = key ? "https://" + Buffer.from(key.split("_")[2] ?? "", "base64").toString().replace(/\$$/, "") : "";
const posthog = "https://eu.i.posthog.com https://eu-assets.i.posthog.com";
const dev = process.env.NODE_ENV === "development";
const csp = [
  "default-src 'self'",
  `script-src 'self' 'unsafe-inline' ${dev ? "'unsafe-eval'" : ""} ${clerk} https://challenges.cloudflare.com https://*.protect.clerk.com https://eu-assets.i.posthog.com`,
  `connect-src 'self' ${clerk} https://*.protect.clerk.com:* ${posthog}${dev ? " ws:" : ""}`,
  "img-src 'self' data: https://img.clerk.com",
  "style-src 'self' 'unsafe-inline'", "font-src 'self'", "worker-src 'self' blob:",
  "frame-src https://challenges.cloudflare.com https://*.protect.clerk.com", "form-action 'self'", "frame-ancestors 'none'", "base-uri 'none'", "object-src 'none'",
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
        { key: "Content-Security-Policy", value: csp }, { key: "X-Content-Type-Options", value: "nosniff" }, { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
        { key: "Permissions-Policy", value: "camera=(), microphone=(), geolocation=()" }, { key: "Strict-Transport-Security", value: "max-age=63072000; includeSubDomains" } ] },
    ];
  },
};
export default config;
