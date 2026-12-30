import "server-only";
import { clerkClient } from "@clerk/nextjs/server";
import { member, setCustomer, take } from "./db";
import { NOT_OURS, say } from "./http";
import { type Every, isPaid, NAME } from "./plans";
import { closeOpen, paymentsOn, priceId, stripe, syncAndTell } from "./stripe";

export const BLOCKED = ["This account is blocked. Write to us if you think that is a mistake.", "Akaun ini disekat. Hubungi kami jika anda rasa ini satu kesilapan."] as const;

/** One change to a plan at a time, and not too many. Null when it may go on. */
export async function tooFast(userId: string) {
  if (!(await take("c", userId, 20, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  return (await take("b", userId, 1, 5)) ? null : say(429, "Please wait a few seconds, then try again.", "Sila tunggu beberapa saat, kemudian cuba lagi.");
}
/** Everything that must be true before a payment starts, on the website or in the app. Gives a customer and a price, or the answer that says why not. */
export async function readyToBuy(userId: string, plan: unknown, every: Every = "month"): Promise<Response | { customer: string; price: string }> {
  if (!isPaid(plan)) return say(400, ...NOT_OURS);
  if (!paymentsOn(userId)) return say(503, "Payments are not open yet.", "Pembayaran belum dibuka.");
  const wait = await tooFast(userId);
  if (wait) return wait;
  const m = await member(userId);
  if (m.blocked) return say(403, ...BLOCKED);
  // Stripe is asked, not our copy: a payment made a moment ago may not have reached us yet.
  const s = m.customer ? await syncAndTell(m.customer) : null, has = s?.now ?? "free";
  if (has === plan) return say(409, `You already have ${NAME[plan]}.`, `Anda sudah ada ${NAME[plan]}.`);
  // A second subscription would charge twice. The account page switches the one there is.
  // A month that is paid for would overlap with a plan that renews, and be lost. Another one of the same kind is added to its end.
  const once = every === "once";
  if (m.month && (!once || m.month.plan !== plan)) { const en = new Date(m.month.until).toLocaleDateString("en-MY", { day: "numeric", month: "long", timeZone: "Asia/Kuala_Lumpur" }), ms = new Date(m.month.until).toLocaleDateString("ms-MY", { day: "numeric", month: "long", timeZone: "Asia/Kuala_Lumpur" }), n = NAME[m.month.plan]; return say(409, `You have paid for ${n} until ${en}. You can choose another plan after that.`, `Anda telah membayar ${n} sehingga ${ms}. Anda boleh memilih pelan lain selepas itu.`); }
  if (m.month && Date.parse(m.month.until) > Date.now() + 40 * 86_400_000) return say(409, "You have already added another month.", "Anda sudah menambah sebulan lagi.");
  if (has !== "free" || s?.open) return say(409, "Change your plan on your account page.", "Tukar pelan anda di halaman akaun.");
  const price = await priceId(plan, every);   // before a customer is made, so that keys from the wrong Stripe account leave nothing behind
  let customer = s?.customer ?? null;
  if (customer) await closeOpen(customer);
  else {
    const email = (await (await clerkClient()).users.getUser(userId)).primaryEmailAddress?.emailAddress;
    customer = (await stripe().customers.create({ email, metadata: { user_id: userId } }, { idempotencyKey: `customer-${userId}-${m.customer ?? "first"}` })).id;
    await setCustomer(userId, customer);
  }
  return { customer, price };
}
