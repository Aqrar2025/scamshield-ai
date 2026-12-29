import { clerkClient } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { appEndOthers, appPhones, member, take } from "@/lib/db";
import { body, NOT_OURS, say, SIGN_IN } from "@/lib/http";
import { leave } from "@/lib/leave";
import { planOf } from "@/lib/my-plan";
import { keyHash, whoIs, type Who } from "@/lib/phone";

const AGAIN = ["That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."] as const;
/** What the app's own account page shows: how this person signs in, their phones and their plan. */
export async function GET(r: Request) {
  try {
    const w = await whoIs(r);
    if (!w) return say(401, ...SIGN_IN);
    const [phones, plan] = await Promise.all([appPhones(keyHash(r)), member(w.userId).then((m) => planOf(w.userId, m))]);
    return NextResponse.json({ username: w.username, email: w.email, password: w.password, google: w.google, phones, plan }, { headers: { "Cache-Control": "no-store" } });
  } catch (e) { console.error("Account page failed:", (e as Error).name); return say(503, ...AGAIN); }
}

/** What Clerk did not like, in our own words. */
function why(e: unknown) {
  const code = (e as { errors?: { code?: string }[] }).errors?.[0]?.code ?? "";
  if (code === "form_identifier_exists") return say(409, "That username is taken. Try another one.", "Nama pengguna itu sudah digunakan. Cuba yang lain.");
  if (code === "form_password_pwned" || code === "form_password_compromised") return say(422, "That password has appeared in a data leak on another site. Choose a different one.", "Kata laluan itu pernah muncul dalam kebocoran data di laman lain. Pilih yang lain.");
  if (code.startsWith("form_password")) return say(422, "The password needs at least 15 characters.", "Kata laluan memerlukan sekurang-kurangnya 15 aksara.");
  if (code.startsWith("form_username") || code.startsWith("form_param")) return say(422, "Use 4 to 64 letters, numbers, - or _ for the username.", "Gunakan 4 hingga 64 huruf, nombor, - atau _ untuk nama pengguna.");
  console.error("Account change failed:", code || (e as Error).name);
  return say(502, ...AGAIN);
}
async function password(w: Who, r: Request, now: unknown, next: unknown) {
  if (typeof now !== "string" || typeof next !== "string" || !now || now.length > 200 || next.length < 15 || next.length > 200) return say(400, "The password needs at least 15 characters.", "Kata laluan memerlukan sekurang-kurangnya 15 aksara.");
  if (!w.password) return say(409, "This account signs in with Google and has no password.", "Akaun ini log masuk dengan Google dan tiada kata laluan.");
  // A phone that was left open must not be enough to guess the password.
  if (!(await take("w", w.userId, 5, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
  const users = (await clerkClient()).users;
  try { await users.verifyPassword({ userId: w.userId, password: now }); }
  catch (e) { if ((e as { status?: number }).status === 422 || (e as { status?: number }).status === 400) return say(403, "Your current password is not right.", "Kata laluan semasa anda tidak betul."); throw e; }
  await users.updateUser(w.userId, { password: next, signOutOfOtherSessions: true });
  await appEndOthers(keyHash(r));   // someone who changes a password may have lost a phone
  return say(200, "Your password is changed, and you are signed out everywhere else.", "Kata laluan anda telah ditukar, dan anda dilog keluar di tempat lain.");
}
export async function POST(r: Request) {
  let w: Who | null;
  try { w = await whoIs(r); } catch { return say(503, ...AGAIN); }
  if (!w) return say(401, ...SIGN_IN);
  const b = await body(r, 1000, true);
  try {
    switch (b?.do) {
      case "username": {
        if (typeof b.username !== "string" || !/^[A-Za-z0-9_-]{4,64}$/.test(b.username)) return say(422, "Use 4 to 64 letters, numbers, - or _ for the username.", "Gunakan 4 hingga 64 huruf, nombor, - atau _ untuk nama pengguna.");
        if (!(await take("u", w.userId, 5, 3600))) return say(429, "Too many tries. Please wait an hour.", "Terlalu banyak cubaan. Sila tunggu sejam.");
        await (await clerkClient()).users.updateUser(w.userId, { username: b.username });
        return say(200, "Your username is changed.", "Nama pengguna anda telah ditukar.");
      }
      case "password": return await password(w, r, b.now, b.next);
      case "phones": await appEndOthers(keyHash(r)); return say(200, "Your other phones are signed out.", "Telefon anda yang lain telah dilog keluar.");
      case "delete": return b.confirm === "delete" ? await leave(w.userId) : say(400, ...NOT_OURS);
      default: return say(400, ...NOT_OURS);
    }
  } catch (e) { return why(e); }
}
