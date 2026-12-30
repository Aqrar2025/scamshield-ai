import "server-only";
import { NextResponse } from "next/server";
import type Stripe from "stripe";
import { BLOCKED, readyToBuy, tooFast } from "./buy";
import { type Member, member } from "./db";
import { NOT_OURS, say } from "./http";
import { isPaid, isYearly, NAME, OPINIONS, type Paid, PRICE, PRICE_YEAR, which } from "./plans";
import { closeOpen, idOf, isTest, paymentsOn, priceId, stripe, syncAndTell } from "./stripe";

// A member's plan on the app's own screens: the same things Stripe's portal does for the website. Stripe's form inside the app takes the card, so its number never comes here.
const RANK = { free: 0, plus: 1, pro: 2 }, OVER = ["canceled", "incomplete", "incomplete_expired"];
const ok = (x: object = {}) => NextResponse.json({ ok: true, ...x }, { headers: { "Cache-Control": "no-store" } });
const day = (at: number | null | undefined) => (at ? new Date(at * 1000).toISOString() : null);
const planIn = (s: Stripe.Subscription) => which(s.items.data[0]?.price.lookup_key), yearlyIn = (s: Stripe.Subscription) => isYearly(s.items.data[0]?.price.lookup_key);
/** What was asked for. An app from before there were yearly plans says nothing about it, and then the plan keeps the length it has. */
const yearlyAsked = (b: Record<string, unknown>, now: boolean) => (b.every === "year" ? true : b.every === "month" ? false : now);
const ending = (s: Stripe.Subscription) => s.cancel_at_period_end || !!s.cancel_at;

/** The one plan that runs, straight from Stripe. */
async function running(customer: string): Promise<Stripe.Subscription | null> {
  const all = (await stripe().subscriptions.list({ customer, limit: 100, expand: ["data.schedule"] })).data;
  return all.find((s) => planIn(s) && !OVER.includes(s.status)) ?? null;
}
/** What takes over at the end of the time that is paid for, when someone moved down or from yearly to monthly. */
async function nextOf(s: Stripe.Subscription): Promise<{ plan: Paid; yearly: boolean } | null> {
  const c = s.schedule as Stripe.SubscriptionSchedule | null, now = s.items.data[0]?.price.id, last = c?.phases?.at(-1)?.items[0]?.price;
  if (!last || idOf(last) === now) return null;
  const key = (await stripe().prices.retrieve(idOf(last)!)).lookup_key, plan = which(key);
  return plan && { plan, yearly: isYearly(key) };
}
/** What to show of the card that will be charged. Null when there is none, or when the key may not read cards. */
async function cardOf(s: Stripe.Subscription) {
  try {
    const c = s.default_payment_method ? null : await stripe().customers.retrieve(idOf(s.customer)!), id = idOf(s.default_payment_method) ?? (c && !c.deleted ? idOf(c.invoice_settings.default_payment_method) : null);
    if (!id) return null;
    const p = await stripe().paymentMethods.retrieve(id);
    return p.card ? { brand: p.card.display_brand ?? p.card.brand, last4: p.card.last4, until: `${String(p.card.exp_month).padStart(2, "0")}/${p.card.exp_year % 100}` } : { brand: p.type, last4: "", until: "" };
  } catch (e) { console.warn("Card not shown:", (e as Error).name); return null; }
}
export async function planOf(userId: string, m: Member) {
  const open = paymentsOn(userId), base = { open, test: isTest(), paid: m.paid, until: m.paid_until && new Date(m.paid_until).toISOString(), ending: m.ends_at_period, yearly: !!m.yearly, late: m.status === "past_due", receipts: open && !!m.customer, next: null as Paid | null, next_yearly: false, card: null as Awaited<ReturnType<typeof cardOf>>, live: true,
    prices: PRICE, prices_year: PRICE_YEAR, opinions: OPINIONS };
  if (!open || !m.customer || m.paid === "free") return base;
  try {
    const s = await running(m.customer);
    const next = s && await nextOf(s);
    return s ? { ...base, next: next?.plan ?? null, next_yearly: !!next?.yearly, card: await cardOf(s) } : base;
  } catch (e) { console.warn("Plan from our own copy:", (e as Error).name); return { ...base, live: false }; }
}
/** What the app hands to Stripe's form. */
const form = (secret: string | null | undefined, kind: "payment" | "setup") => {
  if (!secret) throw new Error("Stripe gave no secret");
  return ok({ secret, kind, key: process.env.STRIPE_PUBLISHABLE_KEY, test: isTest() });
};
const secretOf = (s: Stripe.Subscription) => (s.latest_invoice as Stripe.Invoice | null)?.confirmation_secret?.client_secret;
/** A plan with a change waiting refuses other changes until that is taken back. */
async function calm(s: Stripe.Subscription) {
  if (s.schedule) await stripe().subscriptionSchedules.release(idOf(s.schedule)!);
  if (ending(s)) await stripe().subscriptions.update(s.id, s.cancel_at_period_end ? { cancel_at_period_end: false } : { cancel_at: "" });
}
/** Dearer for longer, or a better plan, starts at once. Everything else waits until the time that is paid for is over. */
const isUp = (s: Stripe.Subscription, plan: Paid, yearly: boolean) => RANK[plan] > RANK[planIn(s)!] ? yearly || !yearlyIn(s) : plan === planIn(s) && yearly && !yearlyIn(s);
async function switchTo(s: Stripe.Subscription, plan: Paid, yearly: boolean) {
  const item = s.items.data[0], price = await priceId(plan, yearly ? "year" : "month");
  await calm(s);
  if (isUp(s, plan, yearly)) {
    // Up: the difference is charged now, and the new plan only starts once that is paid.
    const n = await stripe().subscriptions.update(s.id, { items: [{ id: item.id, price }], proration_behavior: "always_invoice", payment_behavior: "pending_if_incomplete", expand: ["latest_invoice.confirmation_secret"] });
    return n.pending_update ? secretOf(n) : null;
  }
  // Down: nothing changes until the time that is paid for is over.
  const c = await stripe().subscriptionSchedules.create({ from_subscription: s.id }), first = c.phases[0];
  await stripe().subscriptionSchedules.update(c.id, { end_behavior: "release", phases: [{ items: [{ price: item.price.id, quantity: 1 }], start_date: first.start_date, end_date: first.end_date }, { items: [{ price, quantity: 1 }], proration_behavior: "none", duration: { interval: yearly ? "year" : "month", interval_count: 1 } }] });
  return null;
}
const NONE = ["There is no plan to change.", "Tiada pelan untuk ditukar."] as const, SETTLE = ["Your last payment did not go through. Change your card first.", "Pembayaran terakhir anda tidak berjaya. Tukar kad anda dahulu."] as const;

/** One request from the app's plan page. */
export async function changePlan(userId: string, b: Record<string, unknown> | null): Promise<Response> {
  if (!b) return say(400, ...NOT_OURS);
  if (!paymentsOn(userId)) return say(503, "Payments are not open yet.", "Pembayaran belum dibuka.");
  try {
    if (b.do === "buy") {
      const r = await readyToBuy(userId, b.plan, b.every === "year" ? "year" : "month");
      if (r instanceof Response) return r;
      return form(secretOf(await stripe().subscriptions.create({ customer: r.customer, items: [{ price: r.price }], payment_behavior: "default_incomplete", payment_settings: { save_default_payment_method: "on_subscription" }, billing_mode: { type: "flexible" }, metadata: { user_id: userId }, expand: ["latest_invoice.confirmation_secret"] })), "payment");
    }
    const m = await member(userId), customer = m.customer;
    if (!customer) return say(404, ...NONE);
    if (b.do === "done") { const s = await syncAndTell(customer); return ok({ plan: s?.now ?? "free" }); }
    if (b.do === "stop") { await closeOpen(customer); return ok(); }
    if (b.do === "receipts") return ok({ receipts: (await stripe().invoices.list({ customer, status: "paid", limit: 24 })).data.map((i) => ({ number: i.number ?? "", at: day(i.status_transitions.paid_at ?? i.created), sen: i.amount_paid })) });
    const s = await running(customer);
    if (!s) return say(404, ...NONE);
    if (b.do === "price") {
      const yearly = yearlyAsked(b, yearlyIn(s));
      if (!isPaid(b.plan) || !isUp(s, b.plan, yearly)) return say(400, ...NOT_OURS);
      return ok({ sen: (await stripe().invoices.createPreview({ customer, subscription: s.id, subscription_details: { items: [{ id: s.items.data[0].id, price: await priceId(b.plan, yearly ? "year" : "month") }], proration_behavior: "always_invoice" } })).amount_due });
    }
    const wait = b.do === "card_done" ? null : await tooFast(userId);
    if (wait) return wait;
    switch (b.do) {
      case "change": {
        if (!isPaid(b.plan)) return say(400, ...NOT_OURS);
        if (m.blocked) return say(403, ...BLOCKED);
        const yearly = yearlyAsked(b, yearlyIn(s));
        if (b.plan === planIn(s) && yearly === yearlyIn(s)) return say(409, `You already have ${NAME[b.plan]}.`, `Anda sudah ada ${NAME[b.plan]}.`);
        if (s.status === "past_due" || s.status === "unpaid") return say(409, ...SETTLE);
        const secret = await switchTo(s, b.plan, yearly);
        if (secret) return form(secret, "payment");
        break;
      }
      case "cancel": if (!ending(s)) { await calm(s); await stripe().subscriptions.update(s.id, { cancel_at_period_end: true }); } break;
      case "keep": await calm(s); break;
      case "card": return form((await stripe().setupIntents.create({ customer, usage: "off_session", automatic_payment_methods: { enabled: true, allow_redirects: "never" } })).client_secret, "setup");
      case "card_done": {
        const i = typeof b.id === "string" && /^seti_[A-Za-z0-9]{8,64}$/.test(b.id) ? await stripe().setupIntents.retrieve(b.id) : null, card = idOf(i?.payment_method);
        if (!i || !card || i.status !== "succeeded" || idOf(i.customer) !== customer) return say(409, "Stripe has not saved that card. Please try again.", "Stripe belum menyimpan kad itu. Sila cuba lagi.");
        // A waiting change keeps a card of its own, which would come back at the end of the month.
        if (s.schedule) await stripe().subscriptionSchedules.update(idOf(s.schedule)!, { default_settings: { default_payment_method: card } });
        await stripe().subscriptions.update(s.id, { default_payment_method: card });
        await stripe().customers.update(customer, { invoice_settings: { default_payment_method: card } });
        break;
      }
      default: return say(400, ...NOT_OURS);
    }
    await syncAndTell(customer);
    return ok();
  } catch (e) {
    const x = e as { name?: string; type?: string; code?: string };
    console.error("Plan from the app failed:", b.do, x.type ?? x.name, x.code ?? "");
    if (x.type === "StripeCardError") return say(402, "Your card was declined, so nothing changed. Try another card.", "Kad anda ditolak, jadi tiada apa-apa berubah. Cuba kad lain.");
    if (x.type === "StripePermissionError") return say(503, "This cannot be done in the app yet. Nothing changed.", "Ini belum boleh dibuat dalam aplikasi. Tiada apa-apa berubah.");
    return say(502, "Stripe did not answer. Check your plan here before you try again.", "Stripe tidak menjawab. Semak pelan anda di sini sebelum mencuba lagi.");
  }
}
