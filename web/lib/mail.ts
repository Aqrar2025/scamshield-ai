import "server-only";
import { clerkClient } from "@clerk/nextjs/server";
import { NAME, OPINIONS, type Paid, type Plan, priced } from "./plans";

const esc = (s: string) => s.replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
const site = () => process.env.SITE_URL ?? "https://scamshield-ai.vercel.app";

/** Sends one email through Resend. Never throws: a lost email must not undo a payment or a sign-up. */
export async function send(to: string, subject: string, lines: string[], opts: { button?: [string, string]; replyTo?: string; once?: string } = {}): Promise<boolean> {
  if (!process.env.RESEND_API_KEY) return false;
  const text = [...lines, ...(opts.button ? [`${opts.button[0]}: ${opts.button[1]}`] : []), "ScamShield AI"].join("\n\n");
  const html = `<div style="font-family:Arial,sans-serif;font-size:16px;line-height:1.6;color:#0A1838;max-width:560px;margin:0 auto;padding:24px"><p style="font-weight:bold;font-size:18px;color:#1F55E0">ScamShield AI</p>${lines.map((l) => `<p>${esc(l).replace(/\n/g, "<br>")}</p>`).join("")}${opts.button ? `<p><a href="${esc(opts.button[1])}" style="background:#1F55E0;color:#fff;padding:12px 20px;border-radius:10px;text-decoration:none;display:inline-block">${esc(opts.button[0])}</a></p>` : ""}<p style="font-size:13px;color:#475779">We never ask for a password, PIN or OTP by email.</p></div>`;
  try {
    const r = await fetch("https://api.resend.com/emails", { method: "POST", signal: AbortSignal.timeout(10_000), headers: { Authorization: `Bearer ${process.env.RESEND_API_KEY}`, "Content-Type": "application/json", ...(opts.once ? { "Idempotency-Key": opts.once } : {}) }, body: JSON.stringify({ from: process.env.MAIL_FROM ?? "ScamShield AI <onboarding@resend.dev>", to: [to], subject, html, text, ...(opts.replyTo ? { reply_to: opts.replyTo } : {}) }) });
    if (!r.ok) console.warn("Resend answered", r.status);   // never the address
    return r.ok;
  } catch (e) {
    console.warn("Email failed:", (e as Error).name);
    return false;
  }
}
async function addressOf(userId: string): Promise<string | null> {
  try { return (await (await clerkClient()).users.getUser(userId)).primaryEmailAddress?.emailAddress ?? null; } catch { return null; }
}
const account = (): [string, string] => ["Open your account", site() + "/account"];
const MAILS = {
  welcome: () => ["Welcome to ScamShield", [`Your account is ready. It gives you ${OPINIONS.free} second opinions a month from scam.ai.`, "Checking in your browser stays free and unlimited, and needs no account."]],
  started: (p, yearly) => [`ScamShield ${NAME[p]} is on`, [`Thank you. You now have ${OPINIONS[p]} second opinions a month for ${priced(p as Paid, yearly)} a ${yearly ? "year" : "month"}.`, `It renews every ${yearly ? "year" : "month"} until you cancel, which you can do from your account at any time. Stripe sends the receipt.`]],
  renewing: (p) => [`Your ScamShield ${NAME[p]} year renews soon`, [`Your year of ${NAME[p]} is almost over. It renews by itself for ${priced(p as Paid, true)}, and your account page shows the date.`, "If you do not want another year, cancel on your account page before then. You keep the plan until the year ends."]],
  month: (p) => [`You have ScamShield ${NAME[p]} for a month`, [`Thank you. You now have ${OPINIONS[p]} second opinions a month.`, "You paid once, so it does not renew and nothing more will be charged. Your account page shows when it ends, and you can add another month there."]],
  gift: (p) => [`You have ScamShield ${NAME[p]}`, [`The ScamShield team has given you ${NAME[p]}, with ${OPINIONS[p]} second opinions a month. There is nothing to pay and no card is needed.`, "Your account page shows how long it lasts."]],
  ending: (p) => [`Your ScamShield ${NAME[p]} plan will end`, [`You have cancelled. ${NAME[p]} stays on until the end of the time you paid for, and you will not be charged again.`]],
  ended: (p) => [`ScamShield ${NAME[p]} has ended`, [`You are back on the free plan, with ${OPINIONS.free} second opinions a month. Checking in your browser is still unlimited.`]],
  failed: (p) => ["Your ScamShield payment did not go through", [`Your card was declined, or your bank wants you to confirm the payment. ${NAME[p]} stays on while Stripe tries again.`, "To change your card, sign in at our website yourself rather than using a link you are unsure about."]],
  deleted: () => ["Your ScamShield account is deleted", ["Your account, plan and history have been removed, and any subscription is cancelled."]],
} satisfies Record<string, (p: Plan, yearly: boolean) => [string, string[]]>;
const OWNER = {
  dispute: ["A customer disputed a payment", "Someone told their bank to take back a ScamShield payment. Their plan has been stopped. Open Disputes in Stripe to answer before the date shown there. Stripe charges a fee for each dispute."],
  fraud: ["A bank says a payment may be fraud", "Their plan has been stopped, but the money has not been returned. Open the payment in Stripe and decide. Refunding it now can avoid a dispute and its fee."],
};
/** Tells the owner about something that needs a decision in Stripe. Nothing about the customer is included. */
export const mailOwner = (what: keyof typeof OWNER, once: string) => process.env.CONTACT_EMAIL ? send(process.env.CONTACT_EMAIL, OWNER[what][0], [OWNER[what][1]], { button: ["Open Stripe", "https://dashboard.stripe.com"], once }) : Promise.resolve(false);
export async function mailMember(userId: string, which: keyof typeof MAILS, once?: string, address?: string | null, plan: Plan = "free", yearly = false): Promise<boolean> {
  const to = address ?? await addressOf(userId), [subject, lines] = (MAILS[which] as (p: Plan, yearly: boolean) => [string, string[]])(plan, yearly);
  return to ? send(to, subject, lines, { button: which === "deleted" ? undefined : account(), once }) : false;
}
