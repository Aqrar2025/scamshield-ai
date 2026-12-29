import "server-only";
import { clerkClient } from "@clerk/nextjs/server";
import { createHash, randomBytes } from "node:crypto";
import { appCode, appEnd, appMember, appStart, endPhones, member } from "./db";
import { fromApp } from "./http";
import { OPINIONS } from "./plans";

// How the Android app signs in. The person signs in on the app's own screens, and the app shows us the session Clerk gave it. Or they sign in
// here, in their own browser, and say yes, and the app gets a code through its own link. Either way the app gets a one-time code and swaps it for a key together with a secret only that phone knows (PKCE). We keep hashes of codes and keys, never the values.
const hash = (v: string) => createHash("sha256").update(v).digest("hex");
const secret = () => randomBytes(32).toString("base64url");
export const SHAPE = /^[A-Za-z0-9_-]{43}$/;
/** SHA-256 in the form PKCE uses. */
export const challengeOf = (verifier: string) => createHash("sha256").update(verifier).digest("base64url");

export async function makeCode(userId: string, challenge: string): Promise<string> {
  const code = secret();
  await appCode(userId, hash(code), challenge);
  return code;
}
export async function swap(code: string, verifier: string): Promise<{ key: string; userId: string } | null> {
  const key = secret(), userId = await appStart(hash(code), challengeOf(verifier), hash(key));
  return userId ? { key, userId } : null;
}
const keyOf = (r: Request) => { const k = /^Bearer ([A-Za-z0-9_-]{43})$/.exec(r.headers.get("authorization") ?? "")?.[1]; return k && fromApp(r) ? k : null; };
export const endKey = async (r: Request) => { const k = keyOf(r); if (k) await appEnd(hash(k)); };

export type Who = { userId: string; name: string; email: string };
/** Whose phone this is. Asks Clerk each time, so an account that was closed or blocked there stops working in the app as well. */
export async function whoIs(r: Request): Promise<Who | null> {
  const k = keyOf(r), userId = k && (await appMember(hash(k)));
  return userId ? person(userId) : null;
}
export async function person(userId: string): Promise<Who | null> {
  try {
    const u = await (await clerkClient()).users.getUser(userId);
    if (!u.banned) return { userId, name: u.fullName || u.username || "", email: u.primaryEmailAddress?.emailAddress ?? "" };
  } catch (e) {
    if ((e as { status?: number }).status !== 404) throw e;   // Clerk not answering is not the same as the account being gone
  }
  await endPhones(userId);
  return null;
}
/** What the app shows about the account. */
export async function profile(w: Who) {
  const m = await member(w.userId), limit = OPINIONS[m.plan];
  return { name: w.name, email: w.email, plus: m.plan === "plus", left: Math.max(limit - m.used, 0), limit };
}
