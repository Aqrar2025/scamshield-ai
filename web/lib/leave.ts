import "server-only";
import { clerkClient } from "@clerk/nextjs/server";
import { forget, member } from "./db";
import { say } from "./http";
import { mailMember } from "./mail";
import { endAll } from "./stripe";

/** Deletes everything: the subscription first, so nobody is charged for an account that is gone. For the website and the app. */
export async function leave(userId: string) {
  try {
    const m = await member(userId);
    if (m.customer) {
      if (process.env.STRIPE_SECRET_KEY) await endAll(m.customer);
      else if (m.paid !== "free") return say(503, "Your subscription cannot be cancelled right now, so nothing was deleted. Please try again later.", "Langganan anda tidak dapat dibatalkan sekarang, jadi tiada apa-apa dipadam. Sila cuba lagi nanti.");
    }
    const c = await clerkClient(), address = (await c.users.getUser(userId)).primaryEmailAddress?.emailAddress ?? null;
    await forget(userId);
    await c.users.deleteUser(userId);
    if (address) await mailMember(userId, "deleted", `deleted-${userId}`, address);
    return say(200, "Your account is deleted.", "Akaun anda telah dipadam.");
  } catch (e) {
    console.error("Delete failed:", (e as Error).name);
    return say(502, "Something did not answer, so your account may not be fully deleted. Please try again.", "Ada bahagian yang tidak menjawab, jadi akaun anda mungkin belum dipadam sepenuhnya. Sila cuba lagi.");
  }
}
