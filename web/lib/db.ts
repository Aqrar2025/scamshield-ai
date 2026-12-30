import "server-only";
import { neon, type NeonQueryFunctionInTransaction, type NeonQueryInTransaction } from "@neondatabase/serverless";
import { createHmac, hkdfSync } from "node:crypto";
import { better, OPINIONS, type Paid, type Plan, UNLIMITED } from "./plans";

const need = (k: string) => { const v = process.env[k]; if (!v) throw new Error(`${k} is not set`); return v; };
const sql = () => neon(need("DATABASE_URL"));
type Q = NeonQueryFunctionInTransaction<false, false>;
// eslint-disable-next-line @typescript-eslint/no-explicit-any
type Row = Record<string, any>;

/** Runs the queries as one member. The database itself hides every other member's rows. */
export async function asMember(userId: string, queries: (q: Q) => NeonQueryInTransaction[]): Promise<Row[][]> {
  const r = await sql().transaction((q) => [q`select set_config('scamshield.user', ${userId}, true)`, ...queries(q)]);
  return (r as Row[][]).slice(1);
}

const key = (use: string) => Buffer.from(hkdfSync("sha256", Buffer.from(need("WEB_DATA_KEY"), "base64"), "", use, 32));
export const keyedHash = (v: string) => createHmac("sha256", key("hash")).update(v).digest("hex");
/** True while this sender still has room. `who` is hashed first, so no address is stored. */
export async function take(what: string, who: string, limit: number, seconds: number): Promise<boolean> {
  const [r] = await sql()`select scamshield_web.take(${what + ":" + keyedHash(what + who)}, ${limit}, ${seconds}) ok`;
  return r.ok === true;
}
/** Vercel sets this header itself, so a visitor cannot choose the address that is counted. */
export const sender = (r: Request) => r.headers.get("x-vercel-forwarded-for") ?? r.headers.get("x-real-ip") ?? "unknown";

/** [plan] is what they can use: what they pay for every month ([paid]), a gift or a single month if that is better, or everything for an admin. */
export type Member = { plan: Plan; paid: Plan; gift: { plan: Plan; until: string | null } | null; month: { plan: Paid; until: string } | null; blocked: boolean; admin: boolean; limit: number; status: string; customer: string | null; subscription: string | null; paid_until: string | null; ends_at_period: boolean; yearly: boolean; used: number; isNew: boolean };
export async function member(userId: string): Promise<Member> {
  const [added, rows, months] = await asMember(userId, (q) => [
    q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing returning user_id`,
    q`select m.plan paid, m.gift, m.gift_until, m.blocked, scamshield_web.is_admin() admin, m.status, m.customer, m.subscription, m.paid_until, m.ends_at_period, m.yearly, coalesce(u.used, 0) used from scamshield_web.members m
      left join scamshield_web.monthly_use u on u.user_id = m.user_id and u.month = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date where m.user_id = ${userId}`,
    q`select plan, max(ends_at) until from scamshield_web.months where user_id = ${userId} and not taken_back and ends_at > now() group by plan order by plan desc limit 1`,   // pro before plus
  ]);
  const { gift: given, gift_until: until, ...m } = rows[0], gift = given && (!until || new Date(until) > new Date()) ? { plan: given as Plan, until: until ? new Date(until).toISOString() : null } : null;
  const plan: Plan = m.admin ? "pro" : better(better(m.paid, gift?.plan ?? null), months[0]?.plan ?? null);
  return { ...(m as Omit<Member, "isNew" | "plan" | "gift" | "month" | "limit">), plan, gift, month: months[0] ? { plan: months[0].plan as Paid, until: new Date(months[0].until).toISOString() } : null, limit: m.admin ? UNLIMITED : OPINIONS[plan], isNew: added.length > 0 };
}
/** Uses up one second opinion, unless this month's are gone. One statement, so two clicks at once cannot both take the last one. */
export async function useOne(userId: string, limit: number): Promise<boolean> {
  const [r] = await asMember(userId, (q) => [q`insert into scamshield_web.monthly_use as u (user_id, month, used) values (${userId}, date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date, 1)
    on conflict (user_id, month) do update set used = u.used + 1 where u.used < ${limit} returning used`]);
  return r.length > 0;
}
/** Paid scam.ai checks made today, by everyone together. */
export async function askedToday(): Promise<number> { return (await sql()`select scamshield_web.asked_today() n`)[0].n; }
export const giveBack = (userId: string) => asMember(userId, (q) => [q`update scamshield_web.monthly_use set used = greatest(used - 1, 0) where user_id = ${userId} and month = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date`]);
export type Source = "web" | "app";
/** One second opinion for the history. Without [r], scam.ai gave no answer and nothing was counted. */
export const remember = (userId: string, source: Source, kind: string, r: { level: string; score: number; category: string } | null) =>
  asMember(userId, (q) => [q`insert into scamshield_web.opinions (user_id, source, kind, level, score, category) values (${userId}, ${source}, ${kind}, ${r?.level ?? null}, ${r ? Math.round(r.score) : null}, ${r?.category ?? null})`]);

// The dashboard and the list of checks (neon/migrations/004_dashboard.sql). A check is a date, a kind and a result, never the text.
export type Check = { id: string; kind: string; level: string; score: number; category: string; at: string };
export const setSync = (userId: string, on: boolean) => asMember(userId, (q) => [
  q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`, q`update scamshield_web.members set sync = ${on} where user_id = ${userId}`]);
export async function syncOn(userId: string): Promise<boolean | null> { return (await asMember(userId, (q) => [q`select sync from scamshield_web.members where user_id = ${userId}`]))[0][0]?.sync ?? null; }
/** Kept for a year, and 5,000 at most. A check that is sent again, for example after a second opinion, replaces the earlier result. */
export const addChecks = (userId: string, source: Source, list: Check[]) => asMember(userId, (q) => [
  q`insert into scamshield_web.checks (user_id, id, source, kind, level, score, category, checked_at)
    select ${userId}, (x->>'id')::uuid, ${source}, x->>'kind', x->>'level', (x->>'score')::int, x->>'category', (x->>'at')::timestamptz from jsonb_array_elements(${JSON.stringify(list)}::jsonb) x
    on conflict (user_id, id) do update set level = excluded.level, score = excluded.score, category = excluded.category`,
  q`delete from scamshield_web.checks where user_id = ${userId} and (checked_at < now() - interval '1 year' or id in (select id from scamshield_web.checks where user_id = ${userId} order by checked_at desc offset 5000))`]);
export const dropChecks = (userId: string, ids: string[]) => asMember(userId, (q) => [q`delete from scamshield_web.checks where user_id = ${userId} and id = any(${ids}::uuid[])`]);
/** Empties the list. What was used this month stays counted. */
export const clearChecks = (userId: string) => asMember(userId, (q) => [q`delete from scamshield_web.checks where user_id = ${userId}`, q`delete from scamshield_web.opinions where user_id = ${userId}`]);

export type Recent = { id: string; what: "check" | "opinion"; source: Source; kind: string; level: string | null; score: number | null; category: string | null; at: string };
export type Activity = { since: string; resets: string; sync: boolean | null; phones: number; month: number; total: number; risky: number; app: number; web: number; levels: Record<string, number>; kinds: Record<string, number>; days: { day: string; n: number; risky: number }[]; types: { id: string; n: number }[]; recent: Recent[] };
/** [show] is how many days of checks this member's plan includes. */
export async function activity(userId: string, show: number): Promise<Activity> {
  const [[m], groups, days, types, recent] = await asMember(userId, (q) => [
    q`select joined_at since, sync, ((date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur') + interval '1 month')::date)::text resets, (select count(created_at)::int from scamshield_web.app_sessions where user_id = ${userId} and expires_at > now()) phones from scamshield_web.members where user_id = ${userId}`,
    q`select source, kind, level, count(*)::int n, (count(*) filter (where date_trunc('month', checked_at at time zone 'Asia/Kuala_Lumpur') = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')))::int as "month" from scamshield_web.checks where user_id = ${userId} and checked_at > now() - make_interval(days => ${show}) group by 1, 2, 3`,
    q`select d::date::text "day", count(c.id)::int n, (count(c.id) filter (where c.level in ('high', 'critical')))::int risky from generate_series((now() at time zone 'Asia/Kuala_Lumpur')::date - 13, (now() at time zone 'Asia/Kuala_Lumpur')::date, interval '1 day') d
      left join scamshield_web.checks c on c.user_id = ${userId} and c.checked_at > now() - make_interval(days => ${show}) and (c.checked_at at time zone 'Asia/Kuala_Lumpur')::date = d::date group by d order by d`,
    q`select category id, count(*)::int n from scamshield_web.checks where user_id = ${userId} and category <> 'none' and checked_at > now() - make_interval(days => ${show}) group by 1 order by 2 desc, 1 limit 5`,
    q`select * from (select id::text, 'check' what, source, kind, level, score, category, checked_at as "at" from scamshield_web.checks where user_id = ${userId} and checked_at > now() - make_interval(days => ${show})
      union all select 'o' || id, 'opinion', source, kind, level, score, category, checked_at from scamshield_web.opinions where user_id = ${userId}) a order by "at" desc, id desc limit 25`,
  ]);
  const sum = (f: (g: Row) => boolean, k = "n") => groups.reduce((t, g) => t + (f(g) ? g[k] : 0), 0), by = (field: string, names: string[]) => Object.fromEntries(names.map((x) => [x, sum((g) => g[field] === x)]));
  const iso = (d: string | Date) => new Date(d).toISOString();
  return { since: iso(m.since), resets: m.resets, sync: m.sync, phones: m.phones, month: sum(() => true, "month"), total: sum(() => true), risky: sum((g) => g.level === "high" || g.level === "critical"), app: sum((g) => g.source === "app"), web: sum((g) => g.source === "web"),
    levels: by("level", ["low", "caution", "high", "critical"]), kinds: by("kind", ["message", "url", "phone", "qr"]), days: days as Activity["days"], types: types as Activity["types"], recent: recent.map((r) => ({ ...r, at: iso(r.at) })) as Recent[] };
}
export const setCustomer = (userId: string, customer: string) => asMember(userId, (q) => [
  q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`, q`update scamshield_web.members set customer = ${customer} where user_id = ${userId}`]);
/** Saves what Stripe says and returns the plan there was before. The row is locked first, so that two events at once cannot both think they made the change. */
export async function setPlan(userId: string, s: { plan: Plan; status: string; customer: string | null; subscription: string | null; paidUntil: Date | null; endsAtPeriod: boolean; yearly: boolean }): Promise<Member["plan"]> {
  const [before] = await asMember(userId, (q) => [
    q`select plan from scamshield_web.members where user_id = ${userId} for update`,
    q`update scamshield_web.members set plan = ${s.plan}, status = ${s.status}, customer = ${s.customer}, subscription = ${s.subscription}, paid_until = ${s.paidUntil?.toISOString() ?? null}, ends_at_period = ${s.endsAtPeriod}, yearly = ${s.yearly} where user_id = ${userId}`]);
  return before[0]?.plan ?? "free";
}
/** A month that was paid once, for the member of this Stripe customer. The answer is null when there is no such member, or when it was added before. */
export async function addMonth(customer: string, payment: string, plan: Paid, paidAt: Date): Promise<string | null> {
  const userId = await memberOf(customer);
  return userId && (await asMember(userId, (q) => [q`select scamshield_web.add_month(${payment}, ${plan}, ${paidAt.toISOString()}) added`]))[0][0].added ? userId : null;
}
export async function endMonth(payment: string): Promise<{ userId: string; plan: Paid } | null> { const [r] = await sql()`select user_id, plan from scamshield_web.end_month(${payment})`; return r ? { userId: r.user_id, plan: r.plan } : null; }
export async function memberOf(customer: string): Promise<string | null> { return (await sql()`select scamshield_web.member_of(${customer}) who`)[0].who; }
// The owner's page (neon/migrations/007_admin.sql). The database refuses all of these to anyone who is not an admin.
export const isAdmin = async (userId: string): Promise<boolean> => (await asMember(userId, (q) => [q`select scamshield_web.is_admin() yes`]))[0][0].yes === true;
export type Totals = { members: number; fresh: number; plus: number; pro: number; ending: number; past_due: number; gifts: number; blocked: number; phones: number; paid_today: number; opinions: number; unanswered: number; saved: number; interest: number; feedback: Record<string, number>; stripe_last: string | null; log: { action: string; member: string | null; detail: string; at: string }[] };
export const adminOverview = async (userId: string): Promise<Totals> => (await asMember(userId, (q) => [q`select scamshield_web.admin_overview() o`]))[0][0].o;
export const adminMembers = async (userId: string, ids: string[]) => (await asMember(userId, (q) => [q`select * from scamshield_web.admin_members(${ids}::text[])`]))[0];
export const adminMonths = async (userId: string) => (await asMember(userId, (q) => [q`select * from scamshield_web.admin_months()`]))[0];
export const adminGift = async (userId: string, who: string, plan: Plan | null, days: number | null): Promise<boolean> => (await asMember(userId, (q) => [q`select scamshield_web.admin_gift(${who}, ${plan}, ${days}::int) ok`]))[0][0].ok;
export const adminBlock = async (userId: string, who: string, on: boolean): Promise<boolean> => (await asMember(userId, (q) => [q`select scamshield_web.admin_block(${who}, ${on}) ok`]))[0][0].ok;
export const adminNotice = (userId: string, en: string | null, ms: string | null, days: number) => asMember(userId, (q) => [q`select scamshield_web.admin_notice(${en}, ${ms}, ${days}::int)`]);
export async function noticeNow(): Promise<{ id: string; en: string; ms: string; ends_at: string } | null> { const [n] = await sql()`select id::text, en, ms, ends_at from scamshield_web.notice_now()`; return n ? { id: n.id, en: n.en, ms: n.ms, ends_at: new Date(n.ends_at).toISOString() } : null; }
export const forget = (userId: string) => asMember(userId, (q) => [q`delete from scamshield_web.members where user_id = ${userId}`]);
export async function addFeedback(f: { kind: string; level: string; score: number; category: string; answer: string; model: string }): Promise<void> {
  await sql()`insert into scamshield_web.feedback (kind, level, score, category, answer, model) values (${f.kind}, ${f.level}, ${f.score}, ${f.category}, ${f.answer}, ${f.model})`;
}
/** Stripe events that are already dealt with. */
export const seenEvent = async (id: string) => (await sql()`select 1 from scamshield_web.stripe_events where id = ${id}`).length > 0;
export const markEvent = (id: string) => sql()`insert into scamshield_web.stripe_events (id) values (${id}) on conflict do nothing`;
/** Everything in one Malaysian month, for the report. [month] is the first day, such as 2026-12-01. */
export async function monthOf(userId: string, month: string): Promise<{ checks: Omit<Recent, "what">[]; before: { n: number; risky: number }; opinions: { asked: number; answered: number }; months: string[] }> {
  const [checks, [before], [op], months] = await asMember(userId, (q) => [
    q`select id::text, source, kind, level, score, category, checked_at as "at" from scamshield_web.checks where user_id = ${userId} and checked_at >= ${month}::timestamp at time zone 'Asia/Kuala_Lumpur' and checked_at < (${month}::timestamp + interval '1 month') at time zone 'Asia/Kuala_Lumpur' order by checked_at desc`,
    q`select count(*)::int n, (count(*) filter (where level in ('high', 'critical')))::int risky from scamshield_web.checks where user_id = ${userId} and checked_at >= (${month}::timestamp - interval '1 month') at time zone 'Asia/Kuala_Lumpur' and checked_at < ${month}::timestamp at time zone 'Asia/Kuala_Lumpur'`,
    q`select count(*)::int asked, count(level)::int answered from scamshield_web.opinions where user_id = ${userId} and checked_at >= ${month}::timestamp at time zone 'Asia/Kuala_Lumpur' and checked_at < (${month}::timestamp + interval '1 month') at time zone 'Asia/Kuala_Lumpur'`,
    q`select distinct to_char(date_trunc('month', checked_at at time zone 'Asia/Kuala_Lumpur'), 'YYYY-MM') as "month" from scamshield_web.checks where user_id = ${userId} order by 1 desc limit 13`,
  ]);
  return { checks: checks.map((r) => ({ ...r, at: new Date(r.at).toISOString() })) as Omit<Recent, "what">[], before: before as { n: number; risky: number }, opinions: op as { asked: number; answered: number }, months: months.map((r) => r.month) };
}
// Signing in from the app (neon/migrations/003_app_sign_in.sql). Codes and keys arrive here already hashed.
export const appCode = (userId: string, code: string, challenge: string) => asMember(userId, (q) => [
  q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`, q`select scamshield_web.app_code(${code}, ${challenge})`]);
export async function appStart(code: string, challenge: string, key: string): Promise<string | null> { return (await sql()`select scamshield_web.app_start(${code}, ${challenge}, ${key}) who`)[0].who; }
export async function appMember(key: string): Promise<string | null> { return (await sql()`select scamshield_web.app_member(${key}) who`)[0].who; }
export async function appEnd(key: string): Promise<void> { await sql()`select scamshield_web.app_end(${key})`; }
/** The member's phones, newest first, asked by one of them. */
export async function appPhones(key: string): Promise<{ since: string; this: boolean }[]> { return (await sql()`select since, this from scamshield_web.app_phones(${key})`).map((r) => ({ since: new Date(r.since).toISOString(), this: r.this })); }
export async function appEndOthers(key: string): Promise<number> { return (await sql()`select scamshield_web.app_end_others(${key}) n`)[0].n; }
export const endPhones = (userId: string) => asMember(userId, (q) => [q`delete from scamshield_web.app_sessions where user_id = ${userId}`]);
