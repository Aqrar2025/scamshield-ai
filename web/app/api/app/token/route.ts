import { NextResponse } from "next/server";
import { sender, take } from "@/lib/db";
import { body, NOT_OURS, say } from "@/lib/http";
import { person, profile, SHAPE, swap } from "@/lib/phone";

/** The app swaps its one-time code for a key. The code works once, for two minutes, and only with the secret of the phone that asked. */
export async function POST(r: Request) {
  const b = await body(r, 500, true), ok = (v: unknown): v is string => typeof v === "string" && SHAPE.test(v);
  if (!b || !ok(b.code) || !ok(b.verifier)) return say(400, ...NOT_OURS);
  if (!(await take("t", sender(r), 30, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  try {
    const s = await swap(b.code, b.verifier), w = s && (await person(s.userId));
    if (!s || !w) return say(401, "That sign-in has run out. Please start again in the app.", "Log masuk itu telah tamat tempoh. Sila mulakan semula dalam aplikasi.");
    return NextResponse.json({ key: s.key, member: await profile(w) }, { headers: { "Cache-Control": "no-store" } });
  } catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
