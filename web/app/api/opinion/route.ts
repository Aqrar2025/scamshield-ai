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
  if (!userId) return say(401, "Sign in to get a second opinion.");
  const b = await body(r), content = text(b?.content, 10_000), kind = b?.kind;
  if (!content || typeof kind !== "string" || !KINDS.has(kind)) return say(400, "There is nothing to check.");
  if (!(await take("o", userId, 6, 60))) return say(429, "That was a lot at once. Wait a minute, then try again.");
  const m = await member(userId), limit = OPINIONS[m.plan];
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  if (!(await useOne(userId, limit))) return say(402, m.plan === "plus" ? `You have used all ${limit} second opinions this month.` : `You have used your ${limit} free second opinions this month.`);
  let counted = false;
  try {
    const a = await fetch(`${process.env.SCAMSHIELD_API}/analyze/${kind}`, { method: "POST", signal: AbortSignal.timeout(50_000), headers: { "Content-Type": "application/json" }, body: JSON.stringify({ content, language: b?.language === "ms" ? "ms" : "en" }) });
    if (!a.ok) return say(503, "Our server is busy. This did not use up a second opinion.");
    const { result } = await a.json(), said = result?.details?.scamai;
    if (!["LIKELY_SCAM", "SUSPICIOUS", "NO_SCAM_SIGNS", "INCONCLUSIVE"].includes(said)) return say(503, said === "limit" || said === "no_credit" ? "scam.ai has reached today’s limit. This did not use up a second opinion." : "scam.ai did not answer. This did not use up a second opinion.");
    counted = true;
    await remember(userId, { kind, level: result.level, score: result.score, category: result.category }).catch(() => console.warn("History not saved"));
    return NextResponse.json({ result, left: Math.max(limit - m.used - 1, 0) }, { headers: { "Cache-Control": "no-store" } });
  } catch {
    return say(503, "The server did not answer in time. This did not use up a second opinion.");
  } finally {
    if (!counted) await giveBack(userId).catch(() => console.warn("Could not give one back"));
  }
}
