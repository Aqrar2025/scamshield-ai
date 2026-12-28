import { addFeedback, sender, take } from "@/lib/db";
import { body, NOT_OURS, say } from "@/lib/http";

const ok = (v: unknown, r: RegExp): v is string => typeof v === "string" && r.test(v);
/** Whether a result was right, from the website or the app. The text that was checked is neither asked for nor accepted. */
export async function POST(r: Request) {
  const b = await body(r, 500, true);
  if (!b || !ok(b.kind, /^(?:message|url|phone)$/) || !ok(b.level, /^(?:low|caution|high|critical)$/) || !ok(b.category, /^[a-z_]{1,40}$/) || !ok(b.answer, /^(?:right|too_high|too_low)$/) || !ok(b.model, /^[\w.-]{1,40}$/) || typeof b.score !== "number" || !(b.score >= 0 && b.score <= 100)) return say(400, ...NOT_OURS);
  if (!(await take("f", sender(r), 20, 3600))) return say(429, "Thank you. That is enough answers for now.", "Terima kasih. Cukup jawapan buat masa ini.");
  try { await addFeedback({ kind: b.kind, level: b.level, score: Math.round(b.score), category: b.category, answer: b.answer, model: b.model }); } catch { return say(503, "That was not saved. Please try again later.", "Tidak dapat disimpan. Sila cuba lagi nanti."); }
  return say(200, "Thank you. We get the score and your answer, not what you checked.", "Terima kasih. Kami terima skor dan jawapan anda, bukan apa yang anda semak.");
}
