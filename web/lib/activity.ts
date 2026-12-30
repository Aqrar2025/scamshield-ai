import "server-only";
import { NextResponse } from "next/server";
import { activity as read, addChecks, type Check, clearChecks, dropChecks, member, setSync, type Source, syncOn, take } from "./db";
import { NOT_OURS, say } from "./http";
import { can } from "./plans";
import { paymentsOn } from "./on";

/** Everything the dashboard shows, straight from the database. The website and the app both ask for this, so they can never disagree. */
export async function dashboard(userId: string) {
  const m = await member(userId), limit = m.limit, may = can(m.plan, paymentsOn(userId)), a = await read(userId, may.days);
  // [single] is a month that was paid once. [plus] is what older versions of the app know: any paid plan.
  return { plan: m.plan, plus: m.plan !== "free", paid: m.paid, gift: m.gift, single: m.month, admin: m.admin, blocked: m.blocked, may, left: Math.max(limit - m.used, 0), limit, ...a };
}
export type Dashboard = Awaited<ReturnType<typeof dashboard>>;

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i, YEAR = 365 * 86_400_000;
const is = (v: unknown, r: RegExp): v is string => typeof v === "string" && r.test(v);
/** One check as it was sent, or null. Only these fields are read, so a text that was sent by mistake goes nowhere. */
function clean(v: unknown): Check | null {
  const c = (v ?? {}) as Record<string, unknown>, now = Date.now();
  if (!is(c.id, UUID) || !is(c.kind, /^(?:message|url|phone|qr)$/) || !is(c.level, /^(?:low|caution|high|critical)$/) || !is(c.category, /^[a-z_]{1,40}$/) || typeof c.score !== "number" || !(c.score >= 0 && c.score <= 100) || typeof c.at !== "number" || !(c.at > now - YEAR)) return null;
  return { id: c.id.toLowerCase(), kind: c.kind, level: c.level, score: Math.round(c.score), category: c.category, at: new Date(Math.min(c.at, now)).toISOString() };
}
/** Changes from the website or the app: the answer to "Save my checks?", new checks, deleted ones, or all of them gone. */
export async function change(userId: string, source: Source, b: Record<string, unknown> | null) {
  if (!b) return say(400, ...NOT_OURS);
  if (!(await take("k", userId, 60, 60))) return say(429, "That was a lot at once. Wait a minute, then try again.", "Terlalu banyak sekali gus. Tunggu seminit, kemudian cuba lagi.");
  try {
    const m = await member(userId);
    if (m.blocked && Array.isArray(b.add) && b.add.length) return say(403, "This account is blocked. Write to us if you think that is a mistake.", "Akaun ini disekat. Hubungi kami jika anda rasa ini satu kesilapan.");
    if (typeof b.sync === "boolean") await setSync(userId, b.sync);
    if (b.clear === true) await clearChecks(userId);
    const gone = Array.isArray(b.gone) ? b.gone.slice(0, 200).filter((x) => is(x, UUID)) : [], sync = await syncOn(userId);
    if (gone.length) await dropChecks(userId, gone);
    // Nothing is kept for someone who has not said yes, whatever was sent.
    const add = sync && Array.isArray(b.add) ? [...new Map(b.add.slice(0, 50).map(clean).filter((c) => c !== null).map((c) => [c.id, c])).values()] : [];
    if (add.length) await addChecks(userId, source, add);
    return NextResponse.json({ sync, added: add.length, detailed: can(m.plan, paymentsOn(userId)).detailed }, { headers: { "Cache-Control": "no-store" } });
  } catch (e) { console.error("Activity not saved:", (e as { code?: string }).code ?? (e as Error).name); return say(503, "That was not saved. Please try again.", "Tidak dapat disimpan. Sila cuba lagi."); }
}
