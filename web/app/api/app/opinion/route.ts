import { body, say, SIGN_IN } from "@/lib/http";
import { opinion } from "@/lib/opinion";
import { whoIs } from "@/lib/phone";

export const maxDuration = 60;
export async function POST(r: Request) {
  let w;
  try { w = await whoIs(r); } catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
  return w ? opinion(w.userId, "app", await body(r, 45_000, true)) : say(401, ...SIGN_IN);
}
