// The three plans. Stripe holds the real price under each key; the text here must say the same.
export type Plan = "free" | "plus" | "pro";
export type Paid = Exclude<Plan, "free">;
export const NAME: Record<Plan, string> = { free: "Free", plus: "Plus", pro: "Pro" };
export const PRICE: Record<Plan, string> = { free: "RM0", plus: "RM14.90", pro: "RM29.90" };
/** A year costs as much as ten months. */
export const PRICE_YEAR: Record<Paid, string> = { plus: "RM149", pro: "RM299" };
/** How a plan is paid: every month, every year, or for one month only. GrabPay can only pay for the last, because it cannot renew by itself. */
export type Every = "month" | "year" | "once";
export const PRICE_KEY: Record<Every, Record<Paid, string>> = { month: { plus: "scamshield_plus_monthly", pro: "scamshield_pro_monthly" }, year: { plus: "scamshield_plus_yearly", pro: "scamshield_pro_yearly" }, once: { plus: "scamshield_plus_once", pro: "scamshield_pro_once" } };
export const priced = (plan: Paid, yearly: boolean): string => (yearly ? PRICE_YEAR : PRICE)[plan];
/** Second opinions a month. */
export const OPINIONS: Record<Plan, number> = { free: 3, plus: 100, pro: 300 };
/** Priority: how many second opinions may be asked in a minute, and how much of the day's shared scam.ai limit may be used up before this plan has to wait until tomorrow. */
export const MINUTE: Record<Plan, number> = { free: 6, plus: 12, pro: 20 };
export const SHARE: Record<Plan, number> = { free: 0.6, plus: 0.85, pro: 1 };
export const DAILY = Number(process.env.SCAMAI_DAILY_LIMIT ?? 500);
/** How many days of the check history are shown. */
export const DAYS: Record<Plan, number> = { free: 7, plus: 365, pro: 365 };
/** For admins. A number, because the app shows what is left. What the day allows for everyone still holds. */
export const UNLIMITED = 9999;
const RANK: Record<Plan, number> = { free: 0, plus: 1, pro: 2 };
/** The better of the plan someone pays for and one they were given. */
export const better = (a: Plan, b: Plan | null): Plan => (b && RANK[b] > RANK[a] ? b : a);
export const isPaid = (v: unknown): v is Paid => v === "plus" || v === "pro";
export const which = (key: string | null | undefined): Paid | null => (["plus", "pro"] as const).find((p) => PRICE_KEY.month[p] === key || PRICE_KEY.year[p] === key) ?? null;
export const isYearly = (key: string | null | undefined) => Object.values(PRICE_KEY.year).includes(key ?? "");
/** What a member can use. Until the plans go on sale nobody can buy them, so everyone with an account may try the history, the detailed analysis and the reports. */
export const can = (plan: Plan, onSale: boolean) => ({ days: onSale ? DAYS[plan] : DAYS.pro, detailed: !onSale || plan !== "free", reports: !onSale || plan === "pro" });
