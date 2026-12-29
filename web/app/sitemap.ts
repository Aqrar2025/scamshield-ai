import type { MetadataRoute } from "next";
const site = process.env.SITE_URL ?? "http://localhost:3000";
export default function sitemap(): MetadataRoute.Sitemap {
  return ["", "/scams", "/practice", "/download", "/plans", "/contact", "/privacy", "/terms"].map((p) => ({ url: site + p, changeFrequency: "monthly", priority: p === "" ? 1 : p === "/scams" || p === "/download" ? .8 : .5 }));
}
