import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { dashboard } from "@/lib/activity";
import { say, SIGN_IN } from "@/lib/http";

/** The account page asks this again while it is open, so a check on the phone shows up here by itself. */
export async function GET() {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  try { return NextResponse.json(await dashboard(userId), { headers: { "Cache-Control": "no-store" } }); }
  catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
