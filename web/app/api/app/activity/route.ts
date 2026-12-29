import { change } from "@/lib/activity";
import { body, say, SIGN_IN } from "@/lib/http";
import { whoIs } from "@/lib/phone";

export async function POST(r: Request) {
  let w;
  try { w = await whoIs(r); } catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
  return w ? change(w.userId, "app", await body(r, 20_000, true)) : say(401, ...SIGN_IN);
}
