import type { Recent } from "./db";

export type Item = Omit<Recent, "what">;
export type Report = { month: string; months: string[]; total: number; risky: number; before: { n: number; risky: number }; opinions: { asked: number; answered: number }; app: number; web: number; busiest: { day: string; n: number } | null; highest: number;
  weeks: { from: number; to: number; n: number; risky: number }[]; kinds: { kind: string; levels: Record<string, number>; n: number }[]; types: { id: string; n: number; highest: number; last: string }[]; checks: Item[] };
export const MONTH = /^20\d\d-(?:0[1-9]|1[0-2])$/;
const isRisky = (c: Item) => c.level === "high" || c.level === "critical", KL = 8 * 3_600_000;
/** The day of the month in Malaysia, which has no summer time. */
const dayOf = (at: string) => new Date(Date.parse(at) + KL).toISOString().slice(0, 10);
export const thisMonth = (now = Date.now()) => new Date(now + KL).toISOString().slice(0, 7);

/** Works everything out from the list, so the summary and the list can never disagree. */
export function summarise(month: string, d: { checks: Item[]; before: { n: number; risky: number }; opinions: { asked: number; answered: number }; months: string[] }): Report {
  const { checks } = d, last = new Date(Date.UTC(+month.slice(0, 4), +month.slice(5), 0)).getUTCDate(), count = (f: (c: Item) => boolean) => checks.filter(f).length;
  const perDay = new Map<string, number>(), types = new Map<string, Report["types"][number]>();
  for (const c of checks) {
    const day = dayOf(c.at); perDay.set(day, (perDay.get(day) ?? 0) + 1);
    if (!c.category || c.category === "none") continue;
    const t = types.get(c.category) ?? { id: c.category, n: 0, highest: 0, last: c.at };
    types.set(c.category, { id: c.category, n: t.n + 1, highest: Math.max(t.highest, c.score ?? 0), last: t.last > c.at ? t.last : c.at });
  }
  const top = [...perDay].sort((a, b) => b[1] - a[1] || (a[0] < b[0] ? 1 : -1))[0];
  return { month, months: [...new Set([thisMonth(), ...d.months, month])].sort().reverse(), total: checks.length, risky: count(isRisky), before: d.before, opinions: d.opinions, app: count((c) => c.source === "app"), web: count((c) => c.source === "web"),
    busiest: top ? { day: top[0], n: top[1] } : null, highest: Math.max(0, ...checks.map((c) => c.score ?? 0)),
    weeks: [1, 8, 15, 22, 29].filter((f) => f <= last).map((from, i, all) => { const to = i === all.length - 1 ? last : from + 6, w = checks.filter((c) => { const n = +dayOf(c.at).slice(8); return n >= from && n <= to; }); return { from, to, n: w.length, risky: w.filter(isRisky).length }; }),
    kinds: ["message", "url", "phone", "qr"].map((kind) => { const k = checks.filter((c) => c.kind === kind); return { kind, n: k.length, levels: Object.fromEntries(["low", "caution", "high", "critical"].map((l) => [l, k.filter((c) => c.level === l).length])) }; }).filter((k) => k.n > 0),
    types: [...types.values()].sort((a, b) => b.n - a.n || b.highest - a.highest), checks };
}
/** For a spreadsheet. Every value is one of ours, so none can hold a formula. */
export function csv(checks: Item[], names: Record<string, { en: string }>): string {
  const q = (v: string | number) => `"${String(v).replace(/"/g, '""')}"`, KIND: Record<string, string> = { message: "Message", url: "Link", phone: "Phone number", qr: "QR code" };
  const rows = checks.map((c) => { const t = new Date(Date.parse(c.at) + KL).toISOString(); return [t.slice(0, 10), t.slice(11, 16), c.source === "app" ? "App" : "Website", KIND[c.kind] ?? c.kind, c.level ?? "", c.score ?? "", c.category === "none" ? "" : names[c.category ?? ""]?.en ?? c.category ?? ""].map(q).join(","); });
  return "\uFEFF" + [["Date", "Time (Malaysia)", "Where", "What", "Risk level", "Score out of 100", "Scam type"].map(q).join(","), ...rows].join("\r\n") + "\r\n";
}
