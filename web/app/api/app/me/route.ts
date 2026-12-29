import { NextResponse } from "next/server";
import { say, SIGN_IN } from "@/lib/http";
import { profile, whoIs } from "@/lib/phone";

export async function GET(r: Request) {
  try {
    const w = await whoIs(r);
    return w ? NextResponse.json(await profile(w), { headers: { "Cache-Control": "no-store" } }) : say(401, ...SIGN_IN);
  } catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
