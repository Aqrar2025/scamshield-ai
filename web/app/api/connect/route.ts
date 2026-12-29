import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { endPhones, take } from "@/lib/db";
import { body, NOT_OURS, say, SIGN_IN } from "@/lib/http";
import { makeCode, SHAPE } from "@/lib/phone";

/** Makes the one-time code: after the person pressed "Yes" on /connect, or for the app itself when they signed in on its own screens. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  const c = (await body(r, 500, true))?.challenge;
  if (typeof c !== "string" || !SHAPE.test(c)) return say(400, ...NOT_OURS);
  if (!(await take("g", userId, 10, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  try { return NextResponse.json({ code: await makeCode(userId, c) }, { headers: { "Cache-Control": "no-store" } }); }
  catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
/** Signs the app out on every phone, for someone who lost one. */
export async function DELETE(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  if (!(await body(r, 500))) return say(400, ...NOT_OURS);
  try { await endPhones(userId); return say(200, "The app is signed out everywhere.", "Aplikasi telah dilog keluar di semua telefon."); }
  catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
