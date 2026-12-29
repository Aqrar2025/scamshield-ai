import { neon } from "@neondatabase/serverless";
import { NextResponse } from "next/server";
import { isTest, stripeReady } from "@/lib/stripe";

export const dynamic = "force-dynamic";
export async function GET() {
  let database = false;
  try { await neon(process.env.DATABASE_URL!)`select 1`; database = true; } catch { /* said below */ }
  return NextResponse.json({ ok: database, version: (process.env.VERCEL_GIT_COMMIT_SHA || process.env.SITE_COMMIT || "local").slice(0, 7), database, accounts: !!process.env.CLERK_SECRET_KEY, email: !!process.env.RESEND_API_KEY, payments: stripeReady() ? (isTest() ? "test" : "live") : "off" }, { status: database ? 200 : 503, headers: { "Cache-Control": "no-store" } });
}
