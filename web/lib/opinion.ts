import "server-only";
import { after, NextResponse } from "next/server";
import { askedToday, giveBack, member, remember, type Source, take, useOne } from "./db";
import { say, text } from "./http";
import { mailMember } from "./mail";
import { DAILY, MINUTE, SHARE } from "./plans";

const KINDS = new Set(["message", "url", "phone"]);

/** A second opinion from scam.ai, through our server, for the website or the app. It only counts against the month when scam.ai really answered. */
export async function opinion(userId: string, source: Source, b: Record<string, unknown> | null) {
  const content = text(b?.content, 10_000), kind = b?.kind, home = typeof b?.home === "string" && /^[A-Z]{2}$/.test(b.home) ? b.home : undefined;
  if (!content || typeof kind !== "string" || !KINDS.has(kind)) return say(400, "There is nothing to check.", "Tiada apa-apa untuk disemak.");
  const m = await member(userId), limit = m.limit;
  if (m.blocked) return say(403, "This account is blocked. Write to us if you think that is a mistake.", "Akaun ini disekat. Hubungi kami jika anda rasa ini satu kesilapan.");
  if (!(await take("o", userId, m.admin ? 60 : MINUTE[m.plan], 60))) return say(429, "That was a lot at once. Wait a minute, then try again.", "Terlalu banyak sekali gus. Tunggu seminit, kemudian cuba lagi.");
  if (m.isNew) after(() => mailMember(userId, "welcome", `welcome-${userId}`));
  // Priority. Everyone shares scam.ai's daily limit, so what is left of it late on a busy day is kept for Pro, and before that for Plus and Pro.
  if (SHARE[m.plan] < 1 && (await askedToday()) >= DAILY * SHARE[m.plan]) return say(503, `Today is busy, and what is left of scam.ai’s daily limit is kept for ${m.plan === "free" ? "Plus and Pro" : "Pro"}. Try again tomorrow. This did not use up a second opinion.`, `Hari ini sibuk, dan baki had harian scam.ai disimpan untuk ${m.plan === "free" ? "Plus dan Pro" : "Pro"}. Cuba lagi esok. Baki pendapat kedua anda tidak berkurang.`);
  if (!(await useOne(userId, limit))) return say(402, `You have used all ${limit} second opinions this month.`, `Anda telah menggunakan kesemua ${limit} pendapat kedua bulan ini.`);
  let counted = false;
  try {
    const a = await fetch(`${process.env.SCAMSHIELD_API}/analyze/${kind}`, { method: "POST", signal: AbortSignal.timeout(50_000), headers: { "Content-Type": "application/json" }, body: JSON.stringify({ content, language: b?.language === "ms" ? "ms" : "en", home }) });
    if (!a.ok) return say(503, "Our server is busy. This did not use up a second opinion.", "Pelayan kami sibuk. Baki pendapat kedua anda tidak berkurang.");
    const { result } = await a.json(), said = result?.details?.scamai;
    if (!["LIKELY_SCAM", "SUSPICIOUS", "NO_SCAM_SIGNS", "INCONCLUSIVE"].includes(said)) return said === "limit" || said === "no_credit" ? say(503, "scam.ai has reached today’s limit. This did not use up a second opinion.", "scam.ai telah mencapai had hari ini. Baki pendapat kedua anda tidak berkurang.") : say(503, "scam.ai did not answer. This did not use up a second opinion.", "scam.ai tidak menjawab. Baki pendapat kedua anda tidak berkurang.");
    counted = true;
    await remember(userId, source, kind, result).catch(() => console.warn("History not saved"));
    return NextResponse.json({ result, left: Math.max(limit - m.used - 1, 0) }, { headers: { "Cache-Control": "no-store" } });
  } catch {
    return say(503, "The server did not answer in time. This did not use up a second opinion.", "Pelayan tidak menjawab dalam masanya. Baki pendapat kedua anda tidak berkurang.");
  } finally {
    // Listed without a result, so that the person can see that it was tried and not counted.
    if (!counted) { await giveBack(userId).catch(() => console.warn("Could not give one back")); await remember(userId, source, kind, null).catch(() => console.warn("History not saved")); }
  }
}
