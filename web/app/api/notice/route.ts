import { NextResponse } from "next/server";
import { noticeNow } from "@/lib/db";

export const dynamic = "force-dynamic";
/** The owner's notice, for the website and the app. Anyone may read it, and nothing about who asks is kept. */
export async function GET() {
  try { return NextResponse.json({ notice: await noticeNow() }, { headers: { "Cache-Control": "public, max-age=30, s-maxage=60" } }); }
  catch { return NextResponse.json({ notice: null }, { status: 503, headers: { "Cache-Control": "no-store" } }); }
}
