// ScamShield detection engine (TypeScript), a port of backend/app/engine. shared/parity.json keeps every copy equal.
import detectionText from "../../../shared/detection.json";
import modelText from "../../../shared/model.json";
import lib from "google-libphonenumber";

export type Text = { en: string; ms: string };
export type Indicator = { id: string; source: string; status: string; title: Text; why: Text; evidence: string; weight: number };
// deno-lint-ignore no-explicit-any
type Any = any;
type Found = [string, Record<string, string>];
export type Intel = { confirmed: { source: string; name: string }[]; reports: number; ageDays: number | null };
export type Analysis = {
  type: string; score: number; level: string; category: string; confidence: string; basis: string; indicators: Indicator[];
  highlights: { start: number; end: number; indicator: string }[]; contributions: Record<string, number>; actions: string[];
  details: Record<string, string>; engine_version: string; model_version: string; analyzed_at: string;
};

export const D: Any = JSON.parse(detectionText);
export const M: Any = JSON.parse(modelText);
export const ENGINE_VERSION = "3.0.0";
const vocab = new Map<string, [number, number]>(Object.entries(M.language.vocab));
const catVocab = new Map<string, number[]>(Object.entries(M.category.vocab));

// ---------- Python behaviour that JavaScript lacks ----------
const W = "\\p{L}\\p{N}_";
function exact(p: string, flags: string): RegExp {
  let out = "", inside = false;
  for (let i = 0; i < p.length; i++) {
    const c = p[i];
    if (c === "\\") {
      const n = p[++i];
      if (n === "w") out += inside ? W : `[${W}]`;
      else if (n === "W" && !inside) out += `[^${W}]`;
      else if (n === "d") out += "\\p{Nd}";
      else if (n === "D" && !inside) out += "\\P{Nd}";
      else if (n === "b") out += `(?:(?<=[${W}])(?![${W}])|(?<![${W}])(?=[${W}]))`;
      else out += c + n;
    } else {
      if (c === "[" && !inside) inside = true;
      else if (c === "]" && inside) inside = false;
      out += c;
    }
  }
  return new RegExp(out, flags);
}
const FOREIGN = /(?![\0-\x7f])[\p{L}\p{N}]/gu, HARD = /(?![0-9])\p{Nd}|(?=[\u{10000}-\u{10ffff}])[\p{L}\p{N}]/u;
/** Text ready for searching: letters of other alphabets become "_", which JavaScript also counts as part of a word. */
export type Ready = { text: string; flat: string; hard: boolean };
export function ready(text: string): Ready {
  if (/^[\0-\x7f]*$/.test(text)) return { text, flat: text, hard: false };
  const hard = HARD.test(text);
  return { text, flat: hard ? text : text.replace(FOREIGN, "_"), hard };
}
/**
 * The shared patterns expect \w, \b and \d to know every alphabet; JavaScript's only know English. Rewriting all of them that way
 * makes every cold start several times slower, so it is done only for text with foreign digits or rare letters.
 */
export class Rx {
  private easy: RegExp;
  private full?: RegExp;
  constructor(private source: string, private flags = "") { this.easy = new RegExp(source, "gu" + flags); }
  private on(t: Ready): RegExp { const r = t.hard ? this.full ??= exact(this.source, "gu" + this.flags) : this.easy; r.lastIndex = 0; return r; }
  test(t: Ready): boolean { return this.on(t).test(t.flat); }
  /** Start and end of every match. */
  *spans(t: Ready): Generator<[number, number]> { for (const m of t.flat.matchAll(this.on(t))) yield [m.index, m.index + m[0].length]; }
  all(text: string): string[] { const t = ready(text); return [...this.spans(t)].map(([a, b]) => text.slice(a, b)); }
  replace(text: string, by: (m: string) => string): string {
    let out = "", at = 0;
    for (const [a, b] of this.spans(ready(text))) { out += text.slice(at, a) + by(text.slice(a, b)); at = b; }
    return out + text.slice(at);
  }
}
/** Python's round(): exact halves go to the even neighbour. */
export function round(x: number, d = 0): number {
  const [whole, frac] = Math.abs(x).toFixed(60).split(".");
  const cut = frac.slice(d);
  let n = BigInt(whole + frac.slice(0, d));
  if (cut[0] > "5" || (cut[0] === "5" && (/[1-9]/.test(cut.slice(1)) || n % 2n === 1n))) n++;
  const s = n.toString().padStart(d + 1, "0");
  const v = Number(d ? s.slice(0, -d) + "." + s.slice(-d) : s);
  return x < 0 ? -v : v;
}
const count = (s: string) => { let n = 0; for (const _ of s) n++; return n; };
const cut = (s: string, n: number) => s.length <= n ? s : [...s].slice(0, n).join("");
const cmp = (a: string, b: string) => a < b ? -1 : a > b ? 1 : 0;
const stripEnd = (s: string) => s.replace(/[.,;:!?)\]}'"]+$/, "");
const sigmoid = (x: number) => x >= 0 ? 1 / (1 + Math.exp(-x)) : Math.exp(x) / (1 + Math.exp(x));

// ---------- text features ----------
export const URL_RE = new Rx("(?:https?://|www\\.)[^\\s<>\"']+|(?<![\\w@.-])[a-z0-9][a-z0-9-]*(?:\\.[a-z0-9-]+)*\\.(?:com|net|org|my|xyz|top|click|icu|vip|shop|live|cc|info|online|site|club|link|me|ly|gd|co|io|app|store|website|cfd|sbs|buzz|biz|pw|asia|id|sg)(?![\\w.-]*@)(?![\\w-])(?:/[^\\s<>\"']*)?", "i");
const MONEY_RE = new Rx("(?:\\brm|\\bmyr|\\$|£|€)\\s?\\d[\\d,.]*(?:k|juta|ribu)?");
const NUM_RE = new Rx("\\d+");
const LEET_RE = new Rx("(?<=[a-z])[0134@$](?=[a-z])|\\b0(?=tp\\b)");
const LEET: Record<string, string> = { "0": "o", "1": "i", "3": "e", "4": "a", "@": "a", "$": "s" };
const INVISIBLE = new Set("\u200b\u200c\u200d\u200e\u200f\u2060\ufeff\u00ad");
const QUOTES: Record<string, string> = { "\u2019": "'", "\u2018": "'", "\u201c": '"', "\u201d": '"' };

/** Cleaned lower-case text, with the place in the original that each character came from. */
export function clean(text: string): { t: string; from: number[]; to: number[] } {
  let t = "", pos = 0;
  const from: number[] = [], to: number[] = [];
  for (const ch of text) {
    const i = pos;
    pos += ch.length;
    if (INVISIBLE.has(ch)) continue;
    const c = (QUOTES[ch] ?? ch).normalize("NFKC").toLowerCase();
    t += c;
    for (let k = 0; k < c.length; k++) { from.push(i); to.push(pos); }
  }
  const masked = URL_RE.replace(t, (m) => "\0".repeat(m.length));   // leave addresses untouched
  const fold = [...LEET_RE.spans(ready(masked))];
  if (fold.length) {
    const a = t.split("");
    for (const [i] of fold) a[i] = LEET[a[i]];
    t = a.join("");
  }
  return { t, from, to };
}

export function tokens(text: string): string[] {
  const t = NUM_RE.replace(MONEY_RE.replace(URL_RE.replace(clean(text).t, () => " "), () => " xxmoney "), () => "0");
  return t.match(/[a-z0-9]+/g) ?? [];
}

const FOREIGN_SHARE = .5, FOREIGN_LEAST = 2, WORDS_LEAST = 8, KNOWN_SHARE = .13;
const common = new Set<string>(D.commonWords.split(" ")), LETTER = /\p{L}/u;
const isLatin = (c: string) => { const n = c.codePointAt(0)!; return n < 0x250 || (n >= 0x1e00 && n < 0x1f00); };
/** True for a text mostly in a language the model never learned: another alphabet, or hardly one everyday English or Malay word. */
export function unreadable(text: string): boolean {
  const t = URL_RE.replace(clean(text).t, () => " "), letters = [...t].filter((c) => LETTER.test(c)), other = letters.filter((c) => !isLatin(c)).length;
  if (other >= FOREIGN_LEAST && other >= FOREIGN_SHARE * letters.length) return true;
  const words = [...new Set(t.match(/[a-z\u00c0-\u024f\u1e00-\u1eff]+/g) ?? [])].filter((w) => w.length > 1);
  return words.length >= WORDS_LEAST && words.filter((w) => common.has(w)).length < KNOWN_SHARE * words.length;
}

function pieces(w: string): string[] {
  const p = ` ${w} `, out: string[] = [];
  for (const n of [3, 4, 5]) for (let j = 0; j <= p.length - n; j++) out.push("c:" + p.slice(j, j + n));
  return out;
}

function ngrams(toks: string[]): Map<string, number> {
  const out = new Map<string, number>(), add = (k: string) => out.set(k, (out.get(k) ?? 0) + 1);
  toks.forEach((w, i) => {
    add("w:" + w);
    if (i) add("w:" + toks[i - 1] + " " + w);
    pieces(w).forEach(add);
  });
  return out;
}

/** The language model's log-odds, and each word's share of it. */
function language(toks: string[], grams: Map<string, number>): { logit: number; words: [string, number][] } {
  const vec = new Map<string, number>();
  let norm = 0;
  for (const [k, c] of grams) {
    const e = vocab.get(k);
    if (e) { const v = (1 + Math.log(c)) * e[0]; vec.set(k, v); norm += v * v; }
  }
  if (!norm) return { logit: M.language.intercept, words: [] };
  norm = Math.sqrt(norm);
  const part = new Map<string, number>();
  let sum = 0;
  for (const [k, v] of vec) { const x = v / norm * vocab.get(k)![1]; part.set(k, x); sum += x; }
  const words = [...new Set(toks)].map((w): [string, number] => [w, pieces(w).reduce((s, k) => s + (part.get(k) ?? 0), part.get("w:" + w) ?? 0)]);
  return { logit: M.language.intercept + sum, words: words.sort((a, b) => b[1] - a[1] || cmp(a[0], b[0])) };
}

/** Which kind of scam the wording is closest to. Only names the type, never changes the score. */
function scamType(grams: Map<string, number>): [string, number][] {
  const keys = [...grams.keys()].filter((k) => catVocab.has(k)).sort();
  if (!keys.length) return [];
  const norm = Math.sqrt(keys.length);
  const z = M.category.bias.map((b: number, i: number) => b + keys.reduce((s, k) => s + catVocab.get(k)![i], 0) / norm);
  const top = Math.max(...z), e = z.map((v: number) => Math.exp(v - top)), total = e.reduce((a: number, b: number) => a + b, 0);
  return M.category.names.map((n: string, i: number) => [n, e[i] / total]);
}

// ---------- links: read as text, never opened ----------
const HOMO: Record<string, string> = { "а": "a", "е": "e", "о": "o", "р": "p", "с": "c", "х": "x", "у": "y", "і": "i", "ӏ": "l", "ո": "n", "ѕ": "s", "ԁ": "d", "ɡ": "g", "ь": "b", "к": "k", "м": "m", "т": "t", "н": "h", "в": "b", "α": "a", "ο": "o", "ν": "v", "ı": "i", "ḿ": "m", "ḅ": "b" };
const has = (list: string) => { const s = new Set<string>(D[list]); return (x: string) => s.has(x); };
const isSuffix = has("suffixes"), isShortener = has("shorteners"), isRiskyTld = has("riskyTlds"), isRedirect = has("redirectParams"), isPersonal = has("personalParams");
export type Parsed = { scheme: string; userinfo: string; host: string; port: string; path: string; query: string; ok: boolean; domain: string };

export function isIp(h: string): boolean {
  if (/^\d{8,10}$/.test(h) || /^0x[0-9a-f]{8}$/.test(h)) return true;
  const q = h.split(".");
  return q.length === 4 && q.every((x) => /^\d+$/.test(x) && Number(x) < 256);
}
function registrable(host: string): string {
  const l = host.split(".");
  return l.length <= 2 ? host : isSuffix(l.slice(-2).join(".")) ? l.slice(-3).join(".") : l.slice(-2).join(".");
}
export function parseUrl(raw: string): Parsed {
  const p: Parsed = { scheme: "", userinfo: "", host: "", port: "", path: "", query: "", ok: false, domain: "" };
  let s = stripEnd(raw.trim());
  const m = /^([a-zA-Z][a-zA-Z0-9+.-]*):\/\//.exec(s);
  if (m) { p.scheme = m[1].toLowerCase(); s = s.slice(m[0].length); }
  s = s.split("#", 1)[0];
  const at = s.search(/[/?]/);
  let auth = at < 0 ? s : s.slice(0, at);
  const rest = at < 0 ? "" : s.slice(at);
  const a = auth.lastIndexOf("@");
  if (a >= 0) { p.userinfo = auth.slice(0, a); auth = auth.slice(a + 1); }
  const port = /:(\d+)$/.exec(auth);
  if (port) { p.port = port[1]; auth = auth.slice(0, port.index); }
  p.host = auth.toLowerCase().replace(/^\.+|\.+$/g, "");
  const q = rest.indexOf("?");
  p.path = q < 0 ? rest : rest.slice(0, q);
  p.query = q < 0 ? "" : rest.slice(q + 1);
  p.ok = /^[^\s/?#@:]+\.[^\s/?#@:.]{2,}$/u.test(p.host) || isIp(p.host);
  p.domain = isIp(p.host) ? p.host : registrable(p.host);
  return p;
}
/** RFC 3492. Returns null for a label that cannot be decoded. */
function punycode(s: string): string | null {
  const cut = s.lastIndexOf("-"), out = cut > 0 ? [...s.slice(0, cut)].map((c) => c.codePointAt(0)!) : [];
  let n = 128, i = 0, bias = 72, at = cut > 0 ? cut + 1 : cut === 0 ? 1 : 0;
  while (at < s.length) {
    const old = i;
    for (let w = 1, k = 36;; k += 36) {
      const c = at < s.length ? s.charCodeAt(at++) : 0;
      const d = c >= 97 && c <= 122 ? c - 97 : c >= 48 && c <= 57 ? c - 22 : -1;
      if (d < 0) return null;
      i += d * w;
      const t = k <= bias ? 1 : k >= bias + 26 ? 26 : k - bias;
      if (d < t) break;
      w *= 36 - t;
      if (w > 1e12) return null;
    }
    const len = out.length + 1;
    let delta = old === 0 ? Math.floor(i / 700) : (i - old) >> 1, k = 0;
    delta += Math.floor(delta / len);
    while (delta > 455) { delta = Math.floor(delta / 35); k += 36; }
    bias = k + Math.floor(36 * delta / (delta + 38));
    n += Math.floor(i / len);
    i %= len;
    if (n > 0x10ffff) return null;
    out.splice(i++, 0, n);
  }
  return String.fromCodePoint(...out);
}
const decodePuny = (h: string) => h.split(".").map((l) => l.startsWith("xn--") ? punycode(l.slice(4)) ?? l : l).join(".");
function skeleton(s: string): string {
  const t = [...s].map((c) => HOMO[c] ?? c).join("").normalize("NFD").replace(/\p{Mn}/gu, "").replaceAll("rn", "m").replaceAll("vv", "w");
  return t.replace(/[0134567]/g, (c) => "olzeasgt"[Number(c)]);
}
function edit1(x: string, y: string): boolean {
  let a = [...x], b = [...y];
  if (x === y || Math.abs(a.length - b.length) > 1) return false;
  if (a.length === b.length) {
    const d = a.flatMap((c, i) => c === b[i] ? [] : [i]);
    return d.length === 1 || (d.length === 2 && d[1] === d[0] + 1 && a[d[0]] === b[d[1]] && a[d[1]] === b[d[0]]);
  }
  if (a.length > b.length) [a, b] = [b, a];
  let i = 0;
  while (i < a.length && a[i] === b[i]) i++;
  return a.slice(i).join("") === b.slice(i + 1).join("");
}
const BRANDS = D.brands.map((b: Any) => ({ ...b, skel: b.tokens.map(skeleton) }));
const AFTER = new Set(["my", "bank", "online", "secure", "login", "malaysia", "verify", "support", "clicks"]);
export function findBrand(p: Parsed): [Any | null, boolean] {
  for (const b of BRANDS) if (b.domains.some((d: string) => p.host === d || p.host.endsWith("." + d))) return [b, true];
  const skel = skeleton(decodePuny(p.host)), parts = skel.split(/[.\-]/).filter(Boolean), joined = skel.replace(/[.\-]/g, "");
  for (const b of BRANDS) {
    for (const t of b.skel) {
      if (parts.includes(t) || (t.length >= 6 && joined.includes(t))) return [b, false];
      if (t.length >= 6 && parts.some((x) => edit1(x, t))) return [b, false];
      if (t.length >= 4 && parts.some((x) => x.startsWith(t) && AFTER.has(x.slice(t.length)))) return [b, false];
    }
  }
  return [null, false];
}
/** clear: a real address, and nothing in it leads elsewhere. */
type UrlResult = { url: string; p: Parsed; score: number; found: Found[]; official: string | null; clear: boolean };
export function analyzeUrl(raw: string, ageDays: number | null = null): UrlResult {
  const p = parseUrl(raw), found: Found[] = [], add = (id: string, v: Record<string, string> = {}) => found.push([id, v]);
  let official: string | null = null, own = false;
  if (!p.ok) add("malformed");
  else {
    const [brand, real] = findBrand(p), decoded = decodePuny(p.host);
    if (real) { official = brand.name; own = brand.trust === "own"; add("official_domain", { brand: brand.name }); }
    else if (brand) add("brand_lookalike", { brand: brand.name, official: brand.domains[0] });
    if ([...decoded].some((c) => c.codePointAt(0)! > 127)) add([...decoded].some((c) => c in HOMO) ? "homograph" : "punycode");
    else if (p.host.includes("xn--")) add("punycode");
    if (isIp(p.host)) add("ip_host");
    if (p.userinfo) add("userinfo", { host: p.host });
    if (isShortener(p.domain) || isShortener(p.host)) add("shortener");
    const tld = p.host.slice(p.host.lastIndexOf(".") + 1);
    if (isRiskyTld(tld)) add("risky_tld", { tld });
    if (!isIp(p.host)) {
      if (p.host.slice(0, p.host.length - p.domain.length).split(".").filter(Boolean).length >= 3) add("many_subdomains", { domain: p.domain });
      if (p.host.split("-").length > 2) add("many_hyphens");
    }
    if (p.scheme === "http") add("no_https");
    else if (p.scheme === "https") add("https_note");
    if (!real) {
      const chunks = (p.host + p.path).toLowerCase().split(/[^a-z0-9]+/);
      const words = [...new Set<string>(D.sensitiveWords)].filter((w) => chunks.includes(w) || (w.length >= 5 && chunks.some((c) => c.includes(w)))).sort().slice(0, 3);
      if (words.length) add("sensitive_words", { words: words.join(", ") });
    }
    const params = p.query.split("&").filter(Boolean).map((q) => { const i = q.indexOf("="); return i < 0 ? [q.toLowerCase(), ""] : [q.slice(0, i).toLowerCase(), q.slice(i + 1).toLowerCase()]; });
    if (params.some(([k, v]) => isRedirect(k) && /https?(?::|%3a)|\/\/|%2f%2f|\.[a-z]{2,}\//.test(v))) add("redirect_param");
    if (params.some(([k, v]) => isPersonal(k) && v)) add("personal_param");
    if (p.port && p.port !== "80" && p.port !== "443") add("odd_port", { port: p.port });
    if (p.path.toLowerCase().endsWith(".apk")) add("apk_download");
    if (count(raw) > 120) add("very_long");
    if (ageDays !== null) add(ageDays < 30 ? "new_domain" : ageDays < 180 ? "young_domain" : "older_domain", { days: String(ageDays) });
  }
  const score = round(100 * (1 - Math.exp(-found.reduce((s, [i]) => s + D.urlIndicators[i].weight, 0))));
  // A real address can still send people on, or serve an app that someone else put there. Only our own app comes from our own address.
  const clear = !!official && !found.some(([i]) => i === "redirect_param" || i === "userinfo" || (i === "apk_download" && !own));
  return { url: raw, p, score: clear ? Math.min(score, 10) : score, found, official, clear };
}

// ---------- phone numbers ----------
const { PhoneNumberUtil, PhoneNumberFormat } = lib as Any;
let started: Any;
const phones = () => started ??= PhoneNumberUtil.getInstance();
const KIND: Record<number, string> = { 0: "landline", 1: "mobile", 2: "landline_or_mobile", 3: "toll_free", 4: "premium", 5: "shared_cost", 6: "voip" };
const country = (r: string) => D.countries[r]?.en ?? r;
export type Phone = { e164: string; display: string; region: string; country: string; kind: string; valid: boolean; score: number; found: Found[] };
function parsePhone(raw: string, home: string, digits: string): Any {
  const pn = phones(), n = pn.parse(raw, home);
  if (!pn.isValidNumber(n) && !raw.includes("+") && digits.length >= 8 && digits.length <= 15 && !digits.startsWith("0")) {
    try { const m = pn.parse("+" + digits, undefined); if (pn.isValidNumber(m)) return m; } catch { /* keep the first reading */ }
  }
  return n;
}
export function analyzePhone(raw: string, home = "MY"): Phone {
  if (!(home in D.countries)) home = "MY";
  const digits = raw.replace(/\P{Nd}/gu, "");
  if (home === "MY") {
    for (const l of D.officialLines) {
      if (digits && (digits === l.number.replace(/\D/g, "") || digits === l.alt)) return { e164: l.number, display: l.alt || l.number, region: "MY", country: "Malaysia", kind: "short_code", valid: true, score: 0, found: [["official_line", { name: l.name }]] };
    }
  }
  const found: Found[] = [];
  let region = "", e164 = raw.trim(), display = raw.trim(), kind = "unknown", valid = false;
  try {
    const pn = phones(), n = parsePhone(raw, home, digits);
    valid = pn.isValidNumber(n);
    region = pn.getRegionCodeForNumber(n) || pn.getRegionCodeForCountryCode(n.getCountryCode()) || "";
    e164 = pn.format(n, PhoneNumberFormat.E164);
    display = pn.format(n, PhoneNumberFormat.INTERNATIONAL);
    kind = KIND[pn.getNumberType(n)] ?? "unknown";
    if (n.getNationalNumber() > Number.MAX_SAFE_INTEGER) {   // too long for any real number, and JavaScript would round its last digits
      const real = digits.normalize("NFKC").slice(-String(BigInt(n.getNationalNumber())).length);
      e164 = `+${n.getCountryCode()}${real}`; display = `+${n.getCountryCode()} ${real}`;
    }
  } catch { /* not a phone number */ }
  const name = country(region);
  if (!valid) found.push(["invalid_number", {}]);
  if (region && ![home, "ZZ", "001"].includes(region)) found.push(["foreign_number", { country: name }]);
  if (kind === "premium") found.push(["premium_rate", {}]);
  if (/(\p{Nd})\1{4,}/u.test(digits)) found.push(["repeated_digits", {}]);
  const s = found.reduce((t, [i]) => t + D.phoneIndicators[i].weight, 0);
  // A pattern alone can never push a number past "Caution": unknown is not the same as scam.
  const score = Math.min(round(100 * (1 - Math.exp(-s))), D.thresholds.high - 1);
  found.push(["unknown_number", {}]);
  return { e164, display, region, country: name, kind, valid, score, found };
}

// ---------- QR codes ----------
function crc16(s: string): string {
  let c = 0xffff;
  for (const b of new TextEncoder().encode(s)) {
    c ^= b << 8;
    for (let i = 0; i < 8; i++) c = c & 0x8000 ? ((c << 1) ^ 0x1021) & 0xffff : (c << 1) & 0xffff;
  }
  return c.toString(16).toUpperCase().padStart(4, "0");
}
function tlv(text: string): Record<string, string> | null {
  const s = [...text], out: Record<string, string> = {};
  let i = 0;
  while (i + 4 <= s.length) {
    const tag = s.slice(i, i + 2).join(""), len = s.slice(i + 2, i + 4).join("");
    if (!/^\d\d$/.test(tag) || !/^\d\d$/.test(len) || i + 4 + Number(len) > s.length) return null;
    out[tag] = s.slice(i + 4, i + 4 + Number(len)).join("");
    i += 4 + Number(len);
  }
  return i === s.length ? out : null;
}
export function classifyQr(payload: string): [string, Record<string, string>] {
  const p = payload.trim(), low = p.toLowerCase();
  if (p.startsWith("000201")) {
    const f = tlv(p);
    if (!f) return ["payment", { crc_ok: "false", name: "", city: "", country: "", amount: "", currency: "" }];
    const ok = p.slice(-8, -4) === "6304" && crc16(p.slice(0, -4)) === p.slice(-4).toUpperCase();
    return ["payment", { crc_ok: String(ok), name: (f["59"] ?? "").trim(), city: (f["60"] ?? "").trim(), country: f["58"] ?? "", amount: f["54"] ?? "", currency: f["53"] ?? "" }];
  }
  if (/^(?:https?:\/\/|www\.)/.test(low)) return ["url", {}];
  if (/^(?:tel|sms|smsto):/.test(low)) return ["phone", { name: p.split(/[:?]/)[1] }];
  if (low.startsWith("wifi:")) return ["wifi", { name: /S:([^;]*)/.exec(p)?.[1] ?? "" }];
  return [/^[a-z0-9-]+(\.[a-z0-9-]+)*\.[a-z]{2,}(\/\S*)?$/.test(low) ? "url" : "text", {}];
}

// ---------- putting it together ----------
const RULES = D.rules.map((r: Any) => ({ r, find: r.patterns.map((p: string) => new Rx(p)), not: r.suppress.map((p: string) => new Rx(p)) }));
const fill = (t: Text, v: Record<string, string>): Text => {
  const f = (s: string) => Object.entries(v).reduce((a, [k, x]) => a.replaceAll(`{${k}}`, () => x), s);
  return { en: f(t.en), ms: f(t.ms) };
};
const ind = (id: string, source: string, status: string, title: Text, why: Text, evidence: string, weight: number): Indicator => ({ id, source, status, title, why, evidence: cut(evidence, 160), weight });
const NOTHING: Intel = { confirmed: [], reports: 0, ageDays: null };

function* sentences(t: string): Generator<[number, number]> {
  let start = 0;
  for (const m of t.matchAll(/[.!?]+\s+|\n+/g)) {
    if (m.index > start) yield [start, m.index];
    start = m.index + m[0].length;
  }
  if (start < t.length) yield [start, t.length];
}

function ruleHits(text: string) {
  const { t, from, to } = clean(text), parts = [...sentences(t)].map(([a, b]): [number, Ready] => [a, ready(t.slice(a, b))]), hits: { r: Any; spans: [number, number][] }[] = [];
  for (const { r, find, not } of RULES) {
    const spans = new Map<string, [number, number]>();
    for (const [a, seg] of parts) {
      if (not.some((x: Rx) => x.test(seg))) continue;
      for (const p of find) {
        for (const [i, j] of p.spans(seg)) {
          if (i === j) continue;
          const s: [number, number] = [from[a + i], to[a + j - 1]];
          spans.set(s.join(), s);
        }
      }
    }
    if (spans.size) hits.push({ r, spans: [...spans.values()].sort((x, y) => x[0] - y[0] || x[1] - y[1]) });
  }
  return hits.some((h) => !h.r.contextOnly) ? hits : [];
}

export function signals(text: string) {
  const hits = ruleHits(text), toks = tokens(text), grams = ngrams(toks);
  const found = [...new Set(URL_RE.all(clean(text).t).map(stripEnd))];
  const urls = found.slice(0, 5).map((u) => analyzeUrl(u));
  return { hits, ruleSum: hits.reduce((s, h) => s + h.r.weight, 0) as number, urls, url: Math.max(0, ...urls.map((u) => u.score)) / 100, ...language(toks, grams), grams, hasUrl: urls.length && !urls.every((u) => u.official) ? 1 : 0, n: toks.length };
}

// What stops a real address from speaking for a message: a second address that is hidden, or a mobile number to call instead.
const MOBILE = /(?<![0-9])(?:\+?60|0)1[0-9][- ]?[0-9]{3,4}[- ]?[0-9]{4}(?![0-9])/;
const HIDDEN = /[a-z0-9-]+ ?(?:\.|\[\.\]|\(\.\)|\(dot\)|\[dot\]) ?[a-z]{2,}\/|[a-z0-9-]+(?:\.|\[\.\]|\(\.\)|\(dot\)|\[dot\])[a-z]{2,}/;
/**
 * The one brand every link really belongs to, if nothing else in the message asks for anything a scam needs. Signs that are ordinary
 * in such a notice stop counting. One that is not, such as asking for a code, keeps them all.
 */
function sender(text: string, s: ReturnType<typeof signals>): string | null {
  if (!s.urls.length || !s.urls.every((u) => u.clear && u.official === s.urls[0].official)) return null;
  const easy: string[] | undefined = D.eased[D.brands.find((b: Any) => b.name === s.urls[0].official)?.trust ?? ""], rest = URL_RE.replace(clean(text).t, () => " ");
  return !easy || MOBILE.test(rest) || HIDDEN.test(rest) || s.hits.some((h) => !easy.includes(h.r.id)) ? null : s.urls[0].official;
}
/** A result told in words. The score stays 0 or low for older apps, and details.verdict says that it must not be shown. */
function unscored(r: Analysis, verdict: string): Analysis {
  r.details = { ...r.details, verdict };
  r.actions = [...D.verdicts[verdict].actions];
  return r;
}

/** A larger language model's answer for one text, and how much it counts next to the rules and links. Without one, the small model answers. */
export type Big = { name: string; fusion: Any; logit: number };

function message(text: string, intel: Intel, big?: Big | null): Analysis {
  const all = big ? { ...signals(text), logit: big.logit } : signals(text), f = big ? big.fusion : M.fusion, from = sender(text, all), s = from ? { ...all, hits: [], ruleSum: 0, logit: Math.min(all.logit, 0) } : all;
  // Clear evidence, such as a request for a code or a false address, cannot be talked away by words that sound ordinary.
  // The larger model has read few friendly strangers, so there that sign keeps its place too.
  const clear = s.url >= .6 || s.hits.some((h) => h.r.weight >= 1.5 || (!!big && h.r.id === "stranger_opening"));
  const parts = { language: f.language * Math.max(clear ? -1 : -6, Math.min(6, s.logit)), rules: f.rules * Math.min(s.ruleSum, 5), link: f.link * s.url + f.has_link * s.hasUrl };
  const p = sigmoid(f.intercept + (parts.language + parts.rules + parts.link)), out: Indicator[] = [], cat: Record<string, number> = {};
  const add = (c: string, v: number) => cat[c] = (cat[c] ?? 0) + v;
  for (const { r, spans } of s.hits) {
    out.push(ind(r.id, "rule", "suspicion", r.title, r.why, text.slice(...spans[0]), r.weight));
    for (const [c, w] of Object.entries(r.categories)) add(c, (w as number) * r.weight);
  }
  for (const u of s.urls) {
    for (const [i, v] of u.found) {
      if (i === "https_note") continue;
      const d = D.urlIndicators[i];
      out.push(ind(i, "url", d.weight ? "suspicion" : "info", d.title, fill(d.why, v), u.url, d.weight));
    }
    if (u.score >= 50) add("phishing", u.score / 200);
  }
  const mp = sigmoid(s.logit), T = D.intelText;
  const top = s.words.filter(([w]) => w.length > 2 && !w.startsWith("xx")).slice(0, 4).filter(([, v]) => v > 0).map(([w]) => w).join(", ");
  // The larger model reads whole sentences. When no single word stands out, that is what is said.
  if (big && mp >= .6 && !top && T.model_reading) out.push(ind("model_reading", "model", "suspicion", T.model_reading, T.model_reading_why, "", round(mp, 2)));
  else if (mp >= .6 && s.words.length) {
    out.push(ind("model_language", "model", "suspicion", T.model_language, fill(T.model_language_why, { words: top }), top, round(mp, 2)));
  }
  const score = round(100 * p);
  if (score >= 25) for (const [c, q] of scamType(s.grams)) add(c, 1.5 * q);
  const names = Object.keys(cat).sort();
  const category = score < 25 ? "none" : names.length ? names.reduce((a, b) => cat[b] > cat[a] ? b : a) : "general";
  const agree = Math.abs(mp - (1 - Math.exp(-s.ruleSum))) < .4;
  const conf = s.n < 5 || (big && unreadable(text)) || (!agree && p > .25 && p < .75) ? "low" : agree && Math.abs(p - .5) > .3 ? "high" : "medium";
  if (from) out.push(ind("official_sender", "model", "info", fill(T.official_sender, { brand: from }), T.official_sender_why, "", 0));
  if (unreadable(text)) {
    if (score < D.thresholds.caution && !intel.confirmed.length && !intel.reports) return unscored(result("message", 0, "none", "low", [], [], { language: 0, rules: 0, link: 0 }, NOTHING), "unread");
    if (big && T.language_big) out.push(ind("language_big", "model", "info", T.language_big, T.language_big_why, "", 0)); else out.push(ind("language_part", "model", "info", T.language_part, T.language_part_why, "", 0));
  }
  return result("message", score, category, conf, out, s.hits.flatMap((h) => h.spans.map(([start, end]) => ({ start, end, indicator: h.r.id }))), parts, intel);
}

function url(raw: string, intel: Intel): Analysis {
  const u = analyzeUrl(raw, intel.ageDays);
  const out = u.found.map(([i, v]) => { const d = D.urlIndicators[i]; return ind(i, "url", d.weight ? "suspicion" : "info", d.title, fill(d.why, v), u.p.host, d.weight); });
  const category = !u.p.ok ? "none" : !u.clear && u.found.some(([i]) => i === "apk_download") ? "malware" : u.score >= D.thresholds.caution ? "phishing" : "none";
  const r = result("url", u.score, category, u.official || u.score >= 80 ? "high" : u.score >= 40 ? "medium" : "low", out, [], { link: 1 }, intel);
  r.details = { host: u.p.host, domain: u.p.domain, scheme: u.p.scheme || "none", official: u.official ?? "" };
  return r;
}

function phone(raw: string, intel: Intel, home: string): Analysis {
  const r = analyzePhone(raw, home);
  const out = r.found.filter(([i]) => !(i === "unknown_number" && (intel.confirmed.length || intel.reports)))
    .map(([i, v]) => { const d = D.phoneIndicators[i]; return ind(i, "phone", d.weight ? "suspicion" : "info", d.title, fill(d.why, v), r.display, d.weight); });
  const a = result("phone", r.score, r.score >= 25 ? "phone" : "none", "low", out, [], { number: 1 }, intel);
  a.details = { e164: r.e164, display: r.display, country: r.country, region: r.region, kind: r.kind, valid: String(r.valid) };
  return localActions(a.level === "low" ? unscored(a, r.kind === "short_code" ? "official" : "no_record") : a);
}

function qr(payload: string, intel: Intel, big?: Big | null): Analysis {
  const [kind, info] = classifyQr(payload), Q = D.qrIndicators, items: Found[] = [];
  if (kind === "url") { const r = url(payload.trim(), intel); r.type = "qr"; r.details.qr = "url"; return r; }
  if (kind === "text") {
    const r = message(payload, intel, big);
    r.type = "qr"; r.details = { qr: "text", ...r.details };
    r.indicators.push(ind("qr_text", "qr", "info", Q.qr_text.title, Q.qr_text.why, "", 0));
    return r;
  }
  if (kind === "payment") {
    if (info.crc_ok !== "true") items.push(["qr_crc_bad", {}]);
    items.push(info.name ? ["qr_payment", { name: info.name }] : ["qr_no_name", {}]);
    if (info.country && info.country !== "MY") items.push(["qr_foreign", { country: country(info.country) }]);
  } else items.push([kind === "phone" ? "qr_phone" : "qr_wifi", info]);
  const out = items.map(([i, v]) => ind(i, "qr", Q[i].weight ? "suspicion" : "info", Q[i].title, fill(Q[i].why, v), "", Q[i].weight));
  const score = round(100 * (1 - Math.exp(-items.reduce((s, [i]) => s + Q[i].weight, 0))));
  const r = result("qr", score, kind === "payment" ? "payment_qr" : "none", score >= 50 ? "medium" : "low", out, [], { link: 1 }, intel);
  r.details = { qr: kind, ...info };
  return r;
}

function localActions(r: Analysis): Analysis {
  // Semak Mule only holds Malaysian numbers.
  if (r.type === "phone" && !["MY", ""].includes(r.details.region ?? "")) {
    r.actions = r.actions.filter((a) => a !== "semak_mule");
    if (!r.actions.length) r.actions = ["stay_alert"];
  }
  return r;
}
function levelActions(type: string, score: number, category: string): [string, string[]] {
  const th = D.thresholds, A = D.categoryActions;
  const level = score >= th.critical ? "critical" : score >= th.high ? "high" : score >= th.caution ? "caution" : "low";
  let acts: string[] = [...(level === "low" ? A.none : A[category] ?? A.general)];
  if (level === "low" && type === "phone") acts = ["semak_mule"];
  if (category === "payment_qr") acts = [...A.payment_qr];
  if (level === "high" || level === "critical") acts.push("already_paid");
  return [level, acts];
}
/** Recomputes level and advice after an outside check raised the score. */
export function relevel(r: Analysis): Analysis {
  [r.level, r.actions] = levelActions(r.type, r.score, r.category);
  if (r.level !== "low") delete r.details.verdict;   // an outside check found something, so there is a score to show after all
  return localActions(r);
}

function result(type: string, score: number, category: string, conf: string, out: Indicator[], highlights: Analysis["highlights"], parts: Record<string, number>, intel: Intel): Analysis {
  const T = D.intelText, n = intel.reports;
  let basis = "model";
  if (n) {
    out.unshift(ind("community_report", "intel", "unverified", T.community_report, fill(T.community_report_why, { count: String(n) }), String(n), .5));
    if (score < 74) score = Math.min(Math.max(score, 30) + Math.min(5 * n, 20), 74);
    if (category === "none") category = type === "phone" ? "phone" : "general";
  }
  if (intel.confirmed.length) {
    out.unshift(...intel.confirmed.map((c) => ind("confirmed_match", "intel", "confirmed", T.confirmed_match, fill(T.confirmed_match_why, c), c.name, 3)));
    score = Math.max(score, 90); basis = "confirmed"; conf = "high";
    if (category === "none" || category === "phone") category = "general";
  }
  const [level, actions] = levelActions(type, score, category);
  const pos = Object.entries(parts).map(([k, v]): [string, number] => [k, Math.max(v, 0)]), total = pos.reduce((s, [, v]) => s + v, 0);
  const contributions = Object.fromEntries(pos.map(([k, v]) => [k, total ? round(score * v / total, 1) : 0]));
  return { type, score, level, category, confidence: conf, basis, indicators: out, highlights, contributions, actions, details: {}, engine_version: ENGINE_VERSION, model_version: M.version, analyzed_at: new Date().toISOString().replace("Z", "+00:00") };
}

export type Kind = "message" | "url" | "phone" | "qr";
export function analyze(kind: Kind, content: string, intel: Intel = NOTHING, home = "MY", big?: Big | null): Analysis {
  const r = kind === "phone" ? phone(content, intel, home) : kind === "url" ? url(content, intel) : (kind === "qr" ? qr : message)(content, intel, big);
  return big && (kind === "message" || r.details.qr === "text") ? { ...r, model_version: big.name } : r;
}
