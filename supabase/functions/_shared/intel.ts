// Official lists, anonymous reports and domain age. The address being checked is never opened.
import { analyzePhone, clean, D, findBrand, type Intel, isIp, type Kind, parseUrl, URL_RE } from "./engine.ts";
import { as, env, keyedHash } from "./server.ts";

export const LISTS = [
  { id: "bnm_fca", source: "Bank Negara Malaysia", title: "Financial Consumer Alert", page: "https://www.bnm.gov.my/financial-consumer-alert-list", dataset: "my_consumer_alert_list" },
  { id: "sc_ial", source: "Securities Commission Malaysia", title: "Investor Alert List", page: "https://www.sc.com.my/regulation/enforcement/investor-alerts/sc-investor-alerts/investor-alert-list", dataset: "my_investor_alert_list" },
];
const SHARED = new Set(["facebook.com", "instagram.com", "t.me", "telegram.me", "wa.me", "whatsapp.com", "youtube.com", "tiktok.com", "twitter.com", "x.com", "linkedin.com", "google.com", "blogspot.com", "wordpress.com", "wixsite.com", "weebly.com", "medium.com", "github.io", "linktr.ee"]);
const MIN_DEVICES = 3;   // a reported item is mentioned only after this many different phones reported it

/** Domain for ordinary sites; host and path for shared platforms, so one listed page never condemns the platform. */
export function siteKey(url: string): string {
  const p = parseUrl(url);
  if (!p.ok) return "";
  if (SHARED.has(p.domain) || D.shorteners.includes(p.domain) || findBrand(p)[1]) {
    return p.path.replace(/^\/+|\/+$/g, "") ? p.host.replace(/^www\./, "") + p.path.replace(/\/+$/, "").toLowerCase() : "";
  }
  return p.domain;
}

export function matchValues(kind: Kind, content: string, home = "MY"): { sites: string[]; number: string } {
  if (kind === "phone") return { sites: [], number: analyzePhone(content, home).e164 };
  const found = kind === "url" ? [content] : [...clean(content).t.matchAll(URL_RE)].map((m) => m[0]).slice(0, 5);
  return { sites: [...new Set(found.map(siteKey))].filter(Boolean), number: "" };
}

export async function gather(kind: Kind, items: string[], home: string): Promise<Intel[]> {
  const want = await Promise.all(items.map(async (x) => {
    const m = matchValues(kind, x, home);
    return { ...m, hashes: await Promise.all([...m.sites.map((s) => keyedHash("url:" + s)), ...(m.number ? [keyedHash("phone:" + m.number)] : [])]) };
  }));
  if (!want.some((w) => w.hashes.length)) return items.map(() => ({ confirmed: [], reports: 0, ageDays: null }));
  return await as("scamshield_api", async (q) => {
    const out: Intel[] = [];
    for (const w of want) {
      if (!w.hashes.length) { out.push({ confirmed: [], reports: 0, ageDays: null }); continue; }
      const confirmed = w.number
        ? await q`select source, name from scamshield.official_entries where kind = 'phone' and value = ${w.number} order by source, id limit 3`
        : await q`select source, name from scamshield.official_entries where kind = 'url' and value in ${q(w.sites)} order by source, id limit 3`;
      const [{ n }] = await q`select count(distinct reporter_hash)::int n from scamshield.reports where value_hash in ${q(w.hashes)} and status <> 'rejected'`;
      out.push({ confirmed: confirmed.map((c) => ({ source: c.source, name: c.name })), reports: n >= MIN_DEVICES ? n : 0, ageDays: null });
    }
    return out;
  });
}

const ages = new Map<string, number | null>();
/** Days since the domain was registered, from the public registry service (RDAP). Asks the registry, never the website. */
export async function domainAge(kind: Kind, content: string): Promise<number | null> {
  if ((kind !== "url" && kind !== "qr") || env("RDAP_ENABLED", "true") !== "true") return null;
  const p = parseUrl(content);
  if (!p.ok || isIp(p.host) || findBrand(p)[1] || !/^[a-z0-9.-]{3,253}$/.test(p.domain)) return null;
  const known = ages.get(p.domain);
  if (known !== undefined) return known;
  let days: number | null = null;
  try {
    const r = await fetch(`${env("RDAP_URL", "https://rdap.org/domain/")}${p.domain}`, { signal: AbortSignal.timeout(4000) });
    if (r.ok) {
      const e = ((await r.json()).events ?? []).find((x: { eventAction?: string }) => x.eventAction === "registration");
      const at = Date.parse(e?.eventDate ?? "");
      if (at) days = Math.max(0, Math.floor((Date.now() - at) / 86_400_000));
    } else await r.body?.cancel();
  } catch { return null; }   // not remembered, so the next check asks again
  if (ages.size > 4000) ages.clear();
  ages.set(p.domain, days);
  return days;
}
