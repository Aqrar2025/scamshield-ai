// scam.ai checks (https://scam.ai/docs). The key stays on the server. A check can raise a score, never lower one.
import { type Analysis, analyzePhone, classifyQr, D, type Indicator, type Kind, relevel, round, Rx, URL_RE } from "./engine.ts";
import { as, env, keyedHash } from "./server.ts";

const BOTH = (en: string, ms: string) => ({ en, ms });
const TITLE: Record<string, { en: string; ms: string }> = {
  LIKELY_SCAM: BOTH("scam.ai: likely a scam", "scam.ai: berkemungkinan penipuan"),
  SUSPICIOUS: BOTH("scam.ai: suspicious", "scam.ai: mencurigakan"),
  NO_SCAM_SIGNS: BOTH("scam.ai found no scam signs", "scam.ai tidak menemui tanda penipuan"),
  INCONCLUSIVE: BOTH("scam.ai could not decide", "scam.ai tidak dapat memutuskan"),
};
const NOT_PROOF = BOTH("No signs found is not proof that it is safe.", "Tiada tanda ditemui bukan bukti ia selamat.");
export type Check = { state: string; verdict: string; score: number; summary: string; reasons: [string, string][]; visited: boolean };
const only = (state: string): Check => ({ state, verdict: "", score: 0, summary: "", reasons: [], visited: false });
const LIMIT = () => Number(env("SCAMAI_DAILY_LIMIT", "500")) || 0;

const X = (s: string) => s.replace(/\p{Nd}/gu, "X");
const MYKAD = new Rx("\\b\\d{6}[- ]?\\d{2}[- ]?\\d{4}\\b(?!\\d)"), CARD = new Rx("\\b(?:\\d[ -]?){13,19}\\b");
const CODE = new Rx("\\b(?:otp|tac|pin|code|kod|cvv|password|kata laluan)\\b\\D{0,25}\\d{3,8}\\b", "i");
const CODE_FIRST = new Rx("\\b\\d{4,8}\\b(?=\\D{0,30}\\b(?:otp|tac|pin|code|kod|is your|ialah)\\b)", "i");
const ACCOUNT = new Rx("\\b(?:acc(?:ount)?|akaun|a/c)\\b\\D{0,15}(?:\\d[ -]?){8,17}", "i");
/** Blanks card, MyKad and account numbers and one-time codes. */
export const mask = (t: string) => [CARD, CODE, CODE_FIRST, ACCOUNT].reduce((s, r) => r.replace(s, X), MYKAD.replace(t, (m) => /^(?:60|01)/.test(m) && !m.includes("-") ? m : X(m)));

const PERSONAL = new RegExp(`([?&](?:${D.personalParams.map((p: string) => p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).join("|")})=)[^&#]+`, "gi");
export function cleanUrl(u: string): string {
  u = u.trim().replace(PERSONAL, "$1x").replace(/^(https?:\/\/)[^/@?#]+@/i, "$1");
  return /^https?:\/\//i.test(u) ? u : "http://" + u;
}
/** What is sent, or null when there is nothing to check. Wi-Fi and payment codes are never sent. */
export function requestBody(kind: Kind, content: string, language: string, home: string): Record<string, unknown> | null {
  if (kind === "qr") {
    const [k, info] = classifyQr(content);
    if (k === "url") { kind = "url"; content = content.trim(); } else if (k === "text") kind = "message";
    else if (k === "phone") { kind = "phone"; content = info.name; } else return null;
  }
  const rest = { region: home, language: language === "ms" ? "ms" : "en" };
  if (kind === "url") return { urls: [cleanUrl(content).slice(0, 2048)], ...rest };
  if (kind === "phone") {
    const r = analyzePhone(content, home);
    return r.valid && r.kind !== "short_code" ? { phones: [r.e164], ...rest } : null;
  }
  return { text: mask(URL_RE.replace(content, (m) => /[?@]/.test(m) ? cleanUrl(m) : m)).slice(0, 10_000), ...rest };
}

let pause = "", pausedUntil = 0;
const hold = (why: string, seconds: number) => { pause = why; pausedUntil = Date.now() + seconds * 1000; };
const cache = new Map<string, [number, Check]>();
export async function state(): Promise<string> {
  if (!env("SCAMAI_API_KEY")) return "not_set_up";
  if (Date.now() < pausedUntil) return pause;
  const [{ n }] = await as("scamshield_api", (q) => q`select scamshield.paid_today() n`);
  return n >= LIMIT() ? "limit" : "active";
}
/** Never throws. A failed check is reported as failed, not as a clean result. */
export async function check(kind: Kind, content: string, language: string, home: string): Promise<Check> {
  if (!env("SCAMAI_API_KEY")) return only("not_set_up");
  if (Date.now() < pausedUntil) return only(pause);
  try {
    const body = requestBody(kind, content, language, home);
    if (!body) return only("not_applicable");
    const key = await keyedHash("scamai:" + JSON.stringify(body)), hit = cache.get(key);
    if (hit && hit[0] > Date.now()) return hit[1];
    const [{ ok }] = await as("scamshield_api", (q) => q`select scamshield.reserve_paid(${LIMIT()}) ok`);
    if (!ok) return only("limit");
    const c = await call(body);
    if (c.state === "checked") { if (cache.size > 2000) cache.clear(); cache.set(key, [Date.now() + 600_000, c]); }
    return c;
  } catch (e) {
    console.warn("scam.ai check failed:", (e as Error)?.name);
    return only("failed");
  }
}
async function call(body: Record<string, unknown>): Promise<Check> {
  const r = await fetch(env("SCAMAI_URL", "https://api.scam.ai/v1/checks"), { method: "POST", body: JSON.stringify(body), signal: AbortSignal.timeout(60_000), headers: { "Content-Type": "application/json", "x-api-key": env("SCAMAI_API_KEY"), "X-Check-Keep": "no" } });
  if (r.status !== 200) {
    await r.body?.cancel();
    if (r.status === 402) { hold("no_credit", 600); return only("no_credit"); }
    if (r.status === 429) { hold("limit", 60); return only("limit"); }
    if (r.status === 401 || r.status === 403) hold("failed", 60);
    console.warn("scam.ai answered", r.status);   // never the body: it may repeat the input
    return only("failed");
  }
  return parse(await r.json());
}
// deno-lint-ignore no-explicit-any
export function parse(d: any): Check {
  if (d?.status !== "done" || !(d.verdict in TITLE)) return only("failed");
  const reasons = (Array.isArray(d.reasons) ? d.reasons : []).slice(0, 3).map((x: { text?: string; source?: { name?: string } }): [string, string] => [String(x?.text ?? "").trim().slice(0, 400), String(x?.source?.name ?? "").slice(0, 80)]).filter((x: [string, string]) => x[0]);
  return { state: "checked", verdict: d.verdict, score: Math.max(0, Math.min(1, Number(d.score) || 0)), summary: String(d.summary || d.title || "").slice(0, 400), reasons, visited: !!d.visited_page };
}
/** Adds the check to a result: at least 80 for a likely scam and 50 for a suspicious item. */
export function fuse(r: Analysis, c: Check): Analysis {
  r.details.scamai = c.state === "checked" ? c.verdict : c.state;
  if (c.state !== "checked") return r;
  r.details.scamai_page = String(c.visited);
  const bad = c.verdict === "LIKELY_SCAM" || c.verdict === "SUSPICIOUS";
  const floor = c.verdict === "LIKELY_SCAM" ? Math.max(80, round(100 * c.score)) : c.verdict === "SUSPICIOUS" ? 50 + round(24 * Math.max(0, Math.min(1, (c.score - .4) / .4))) : 0;
  const same = ([t, by]: [string, string]) => { const s = by ? `${t} (${by})` : t; return BOTH(s, s); };   // scam.ai answers in the language asked for
  const first = c.reasons[0] ?? [c.summary, ""];
  const found: Indicator[] = [{ id: "scamai", source: "scamai", status: bad ? "suspicion" : "info", title: TITLE[c.verdict], why: bad && first[0] ? same(first) : NOT_PROOF, evidence: "", weight: bad ? round(c.score * 2, 2) : 0 }];
  if (bad) c.reasons.slice(1).forEach((x, i) => found.push({ id: `scamai_${i + 2}`, source: "scamai", status: "suspicion", title: BOTH("scam.ai also noted", "scam.ai turut mencatat"), why: same(x), evidence: "", weight: .5 }));
  r.indicators.splice(r.indicators.filter((i) => i.status === "confirmed" || i.status === "unverified").length, 0, ...found);
  if (floor > r.score) {
    r.contributions = { ...r.contributions, scamai: round(floor - Object.values(r.contributions).reduce((a, b) => a + b, 0), 1) };
    r.score = floor;
    if (r.category === "none") r.category = ({ url: "phishing", phone: "phone" } as Record<string, string>)[r.type] ?? "general";
    r.confidence = c.score >= .9 ? "high" : "medium";
    relevel(r);
  }
  return r;
}
