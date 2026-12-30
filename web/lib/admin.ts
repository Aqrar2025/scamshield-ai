import "server-only";
import { clerkClient } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { adminBlock, adminGift, adminMembers, adminMonths, adminNotice, adminOverview, isAdmin, member, noticeNow, take } from "./db";
import { NOT_OURS, say, text } from "./http";
import { mailMember } from "./mail";
import { better, DAILY, isPaid, OPINIONS, type Plan } from "./plans";
import { endAll, isTest, priceId, stripeReady, sync } from "./stripe";

// The database checks again who is asking (neon/migrations/007_admin.sql), so a mistake in this file cannot open it to anyone else.
export type Person = { id: string; email: string; name: string; joined: string; seen: string | null; plan: Plan; ending: boolean; gift: Plan | null; giftUntil: string | null; single: { plan: Plan; until: string } | null; blocked: boolean; admin: boolean; used: number; limit: number };
export async function overview(userId: string) {
  const plans = stripeReady() ? await Promise.all([priceId("plus"), priceId("pro")]).then(() => true, () => false) : false;
  const [o, notice, server] = await Promise.all([adminOverview(userId), noticeNow(), fetch(`${process.env.SCAMSHIELD_API}/system/status`, { cache: "no-store", signal: AbortSignal.timeout(12_000) }).then((r) => r.json()).then((s) => ({ ok: s.status === "ok", scamai: String(s.scamai) })).catch(() => ({ ok: false, scamai: "unknown" }))]);
  return { ...o, notice, daily: DAILY, server, stripe: !stripeReady() ? "off" : isTest() ? "test" : "live", plans, email: !!process.env.RESEND_API_KEY };
}
export type Overview = Awaited<ReturnType<typeof overview>>;

/** Members, newest first, or those whose email or name matches. Clerk holds the names and addresses, Neon the plans. */
export async function people(userId: string, find: string): Promise<{ total: number; list: Person[] }> {
  const c = await clerkClient(), r = await c.users.getUserList({ limit: 25, orderBy: "-created_at", ...(find ? { query: find.slice(0, 100) } : {}) });
  const [found, single] = await Promise.all([adminMembers(userId, r.data.map((u) => u.id)), adminMonths(userId)]), rows = new Map(found.map((m) => [m.user_id as string, m]));
  return { total: r.totalCount, list: r.data.map((u) => {
    const m = rows.get(u.id), gift = m?.gift && (!m.gift_until || new Date(m.gift_until) > new Date()) ? (m.gift as Plan) : null, plan = (m?.plan ?? "free") as Plan, one = single.filter((x) => x.user_id === u.id).sort((a, b) => (a.plan < b.plan ? 1 : -1))[0];
    return { id: u.id, email: u.primaryEmailAddress?.emailAddress ?? "", name: u.fullName || u.username || "", joined: new Date(u.createdAt).toISOString(), seen: u.lastActiveAt ? new Date(u.lastActiveAt).toISOString() : null, plan, ending: !!m?.ends_at_period, gift, giftUntil: gift && m!.gift_until ? new Date(m!.gift_until).toISOString() : null, single: one ? { plan: one.plan as Plan, until: new Date(one.ends_at).toISOString() } : null, blocked: !!m?.blocked, admin: !!m?.admin, used: m?.used ?? 0, limit: OPINIONS[better(better(plan, gift), one?.plan ?? null)] };
  }) };
}
const WHO = /^user_[A-Za-z0-9]{10,60}$/, done = () => NextResponse.json({ message: "Done." }, { headers: { "Cache-Control": "no-store" } });
const days = (v: unknown, max: number) => typeof v === "number" && Number.isInteger(v) && v >= 1 && v <= max ? v : null;

export async function act(userId: string, b: Record<string, unknown> | null) {
  if (!(await isAdmin(userId))) return say(404, "Not found.", "Tidak ditemui.");
  if (!b) return say(400, ...NOT_OURS);
  if (!(await take("m", userId, 60, 600))) return say(429, "That was a lot at once. Wait ten minutes.", "Terlalu banyak sekali gus. Tunggu sepuluh minit.");
  const who = typeof b.user === "string" && WHO.test(b.user) ? b.user : null, missing = () => say(404, "That member was not found.", "Ahli itu tidak ditemui.");
  if (b.do === "gift" && who) {
    const plan = b.plan === null ? null : isPaid(b.plan) ? b.plan : undefined, n = b.days === null ? null : days(b.days, 3650) ?? undefined;
    if (plan === undefined || (plan && n === undefined)) return say(400, ...NOT_OURS);
    await member(who);   // someone who has signed up but never opened their account has no row yet
    if (!(await adminGift(userId, who, plan, n ?? null))) return missing();
    if (plan) await mailMember(who, "gift", undefined, null, plan);
    return done();
  }
  if (b.do === "block" && who && typeof b.on === "boolean") {
    if (who === userId) return say(400, "You cannot block yourself.", "Anda tidak boleh menyekat diri sendiri.");
    const m = await member(who);
    // Stops the charging first. If Stripe does not answer, nothing is blocked, so nobody pays for something they cannot use.
    if (b.on && m.customer && !m.admin) { try { await endAll(m.customer); await sync(m.customer); } catch { return say(502, "Stripe did not answer, so nothing was changed. Try again.", "Stripe tidak menjawab, jadi tiada apa-apa diubah. Cuba lagi."); } }
    return (await adminBlock(userId, who, b.on)) ? done() : missing();
  }
  if (b.do === "notice") {
    const en = text(b.en, 300), ms = text(b.ms, 300) ?? en, n = days(b.days, 60);
    if (!en || en.length < 5 || !ms || ms.length < 5 || !n) return say(400, "Write 5 to 300 letters.", "Tulis 5 hingga 300 huruf.");
    await adminNotice(userId, en, ms, n); return done();
  }
  if (b.do === "notice_end") { await adminNotice(userId, null, null, 1); return done(); }
  return say(400, ...NOT_OURS);
}
