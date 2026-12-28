import { auth } from "@clerk/nextjs/server";
import { after, NextResponse } from "next/server";
import { giveBack, member, remember, take, useOne } from "@/lib/db";
import { body, say, text } from "@/lib/http";
import { mailMember } from "@/lib/mail";
import { OPINIONS } from "@/lib/plans";

export const maxDuration = 60;
const KINDS = new Set(["message", "url", "phone"]);

/** A second opinion from scam.ai, through our server. It only counts against the month when scam.ai really answered. */
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, "Sign in to get a second opinion.", "Log masuk untuk mendapatkan pendapat kedua.");
  const b = await body(r), content = text(b?.content, 10_000), kind = b?.kind;
  if (!content || typeof kind !== "string" || !KINDS.has(kind)) return say(400, "There is nothing to check.", "Tiada apa-apa untuk disemak.");
  if (!(await take("o", userId, 6, 60))) return say(429, "That was a lot at once. Wait a minute, then try again.", "Terlalu banyak sekali gus. Tunggu seminit, kemudian cuba lagi.");
  const m = await member(userId), limit = OPINIONS[m.plan];
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  if (!(await useOne(userId, limit))) return say(402, `You have used all ${limit} second opinions this month.`, `Anda telah menggunakan kesemua ${limit} pendapat kedua bulan ini.`);
  let counted = false;
  try {
    const a = await fetch(`${process.env.SCAMSHIELD_API}/analyze/${kind}`, { method: "POST", signal: AbortSignal.timeout(50_000), headers: { "Content-Type": "application/json" }, body: JSON.stringify({ content, language: b?.language === "ms" ? "ms" : "en" }) });
    if (!a.ok) return say(503, "Our server is busy. This did not use up a second opinion.", "Pelayan kami sibuk. Baki pendapat kedua anda tidak berkurang.");
    const { result } = await a.json(), said = result?.details?.scamai;
    if (!["LIKELY_SCAM", "SUSPICIOUS", "NO_SCAM_SIGNS", "INCONCLUSIVE"].includes(said)) return said === "limit" || said === "no_credit" ? say(503, "scam.ai has reached today’s limit. This did not use up a second opinion.", "scam.ai telah mencapai had hari ini. Baki pendapat kedua anda tidak berkurang.") : say(503, "scam.ai did not answer. This did not use up a second opinion.", "scam.ai tidak menjawab. Baki pendapat kedua anda tidak berkurang.");
    counted = true;
    await remember(userId, { kind, level: result.level, score: result.score, category: result.category }).catch(() => console.warn("History not saved"));
    return NextResponse.json({ result, left: Math.max(limit - m.used - 1, 0) }, { headers: { "Cache-Control": "no-store" } });
  } catch {
    return say(503, "The server did not answer in time. This did not use up a second opinion.", "Pelayan tidak menjawab dalam masanya. Baki pendapat kedua anda tidak berkurang.");
  } finally {
    if (!counted) await giveBack(userId).catch(() => console.warn("Could not give one back"));
  }
}
