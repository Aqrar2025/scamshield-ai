import { neon } from "@neondatabase/serverless";
import { NextResponse } from "next/server";
import { isTest, priceId, stripe, stripeReady } from "@/lib/stripe";

export const dynamic = "force-dynamic";
const account = (k?: string) => k?.split("_")[2]?.slice(0, 17);
/** Whether the payment form has its key, and that key is from the same Stripe account as the secret one. */
const formReady = () => !!process.env.STRIPE_PUBLISHABLE_KEY?.startsWith("pk_") && account(process.env.STRIPE_PUBLISHABLE_KEY) === account(process.env.STRIPE_SECRET_KEY);
let plans: Promise<{ plans: boolean; cards: boolean }> | undefined, asked = 0;
const works = (p: Promise<unknown>) => p.then(() => true, () => false);
/** Whether the Stripe key belongs to the account that has both plans, and whether it may save a card for the app. Asked at most once a minute. */
function plansFound() {
  if (!plans || Date.now() - asked > 60_000) { asked = Date.now(); plans = Promise.all([works(Promise.all([priceId("plus"), priceId("pro")])), works(Promise.all([stripe().setupIntents.list({ limit: 1 }), stripe().paymentMethods.list({ limit: 1 })]))]).then(([p, cards]) => ({ plans: p, cards })); }
  return plans;
}
export async function GET() {
  let database = false;
  try { await neon(process.env.DATABASE_URL!)`select 1`; database = true; } catch { /* said below */ }
  return NextResponse.json({ ok: database, version: (process.env.VERCEL_GIT_COMMIT_SHA || process.env.SITE_COMMIT || "local").slice(0, 7), database, accounts: !!process.env.CLERK_SECRET_KEY, email: !!process.env.RESEND_API_KEY, payments: stripeReady() ? (isTest() ? "test" : "live") : "off", ...(stripeReady() ? { ...(await plansFound()), form: formReady() } : {}) }, { status: database ? 200 : 503, headers: { "Cache-Control": "no-store" } });
}
