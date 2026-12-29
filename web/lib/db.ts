import "server-only";
import { neon, type NeonQueryFunctionInTransaction, type NeonQueryInTransaction } from "@neondatabase/serverless";
import { createHmac, hkdfSync } from "node:crypto";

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

export type Member = { plan: "free" | "plus"; status: string; customer: string | null; subscription: string | null; paid_until: string | null; ends_at_period: boolean; used: number; isNew: boolean };
export async function member(userId: string): Promise<Member> {
  const [added, rows] = await asMember(userId, (q) => [
    q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing returning user_id`,
    q`select m.plan, m.status, m.customer, m.subscription, m.paid_until, m.ends_at_period, coalesce(u.used, 0) used from scamshield_web.members m
      left join scamshield_web.monthly_use u on u.user_id = m.user_id and u.month = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date where m.user_id = ${userId}`,
  ]);
  return { ...(rows[0] as Omit<Member, "isNew">), isNew: added.length > 0 };
}
/** Uses up one second opinion, unless this month's are gone. One statement, so two clicks at once cannot both take the last one. */
export async function useOne(userId: string, limit: number): Promise<boolean> {
  const [r] = await asMember(userId, (q) => [q`insert into scamshield_web.monthly_use as u (user_id, month, used) values (${userId}, date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date, 1)
    on conflict (user_id, month) do update set used = u.used + 1 where u.used < ${limit} returning used`]);
  return r.length > 0;
}
export const giveBack = (userId: string) => asMember(userId, (q) => [q`update scamshield_web.monthly_use set used = greatest(used - 1, 0) where user_id = ${userId} and month = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date`]);
export const remember = (userId: string, o: { kind: string; level: string; score: number; category: string }) =>
  asMember(userId, (q) => [q`insert into scamshield_web.opinions (user_id, kind, level, score, category) values (${userId}, ${o.kind}, ${o.level}, ${Math.round(o.score)}, ${o.category})`]);
export async function opinions(userId: string) {
  const [r] = await asMember(userId, (q) => [q`select kind, level, score, category, checked_at from scamshield_web.opinions where user_id = ${userId} order by checked_at desc limit 20`]);
  return r as { kind: string; level: string; score: number; category: string; checked_at: string }[];
}
export const setCustomer = (userId: string, customer: string) => asMember(userId, (q) => [
  q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`, q`update scamshield_web.members set customer = ${customer} where user_id = ${userId}`]);
export async function setPlan(userId: string, s: { plan: "free" | "plus"; status: string; customer: string; subscription: string; paidUntil: Date | null; endsAtPeriod: boolean }): Promise<Member["plan"]> {
  const [, before] = await asMember(userId, (q) => [
    q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`,
    q`select plan from scamshield_web.members where user_id = ${userId}`,
    q`update scamshield_web.members set plan = ${s.plan}, status = ${s.status}, customer = ${s.customer}, subscription = ${s.subscription}, paid_until = ${s.paidUntil?.toISOString() ?? null}, ends_at_period = ${s.endsAtPeriod} where user_id = ${userId}`]);
  return before[0]?.plan ?? "free";
}
export const forget = (userId: string) => asMember(userId, (q) => [q`delete from scamshield_web.members where user_id = ${userId}`]);
export async function addFeedback(f: { kind: string; level: string; score: number; category: string; answer: string; model: string }): Promise<void> {
  await sql()`insert into scamshield_web.feedback (kind, level, score, category, answer, model) values (${f.kind}, ${f.level}, ${f.score}, ${f.category}, ${f.answer}, ${f.model})`;
}
/** False when this Stripe event was already handled. */
export async function firstTime(id: string): Promise<boolean> {
  return (await sql()`insert into scamshield_web.stripe_events (id) values (${id}) on conflict do nothing returning id`).length > 0;
}
export const undoEvent = (id: string) => sql()`delete from scamshield_web.stripe_events where id = ${id}`;
// Signing in from the app (neon/migrations/003_app_sign_in.sql). Codes and keys arrive here already hashed.
export const appCode = (userId: string, code: string, challenge: string) => asMember(userId, (q) => [
  q`insert into scamshield_web.members (user_id) values (${userId}) on conflict do nothing`, q`select scamshield_web.app_code(${code}, ${challenge})`]);
export async function appStart(code: string, challenge: string, key: string): Promise<string | null> { return (await sql()`select scamshield_web.app_start(${code}, ${challenge}, ${key}) who`)[0].who; }
export async function appMember(key: string): Promise<string | null> { return (await sql()`select scamshield_web.app_member(${key}) who`)[0].who; }
export async function appEnd(key: string): Promise<void> { await sql()`select scamshield_web.app_end(${key})`; }
export async function phones(userId: string): Promise<number> { return (await asMember(userId, (q) => [q`select count(created_at)::int n from scamshield_web.app_sessions where user_id = ${userId} and expires_at > now()`]))[0][0].n; }
export const endPhones = (userId: string) => asMember(userId, (q) => [q`delete from scamshield_web.app_sessions where user_id = ${userId}`]);
