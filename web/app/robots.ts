import type { MetadataRoute } from "next";
const site = process.env.SITE_URL ?? "http://localhost:3000";
export default function robots(): MetadataRoute.Robots {
  return { rules: { userAgent: "*", allow: "/", disallow: ["/api/", "/account", "/checkout", "/connect", "/sign-in", "/sign-up", "/__clerk/"] }, sitemap: `${site}/sitemap.xml` };
}
