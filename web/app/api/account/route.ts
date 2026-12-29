import { auth, clerkClient } from "@clerk/nextjs/server";
import { forget, member } from "@/lib/db";
import { body, say, SIGN_IN } from "@/lib/http";
import { mailMember } from "@/lib/mail";
import { stripe } from "@/lib/stripe";

/** Deletes everything: the subscription first, so nobody is charged for an account that is gone. */
export async function DELETE(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  if ((await body(r))?.confirm !== "delete") return say(400, "Please confirm on the account page.", "Sila sahkan di halaman akaun.");
  try {
    const m = await member(userId);
    if (m.subscription && m.plan !== "free") {
      if (!process.env.STRIPE_SECRET_KEY) return say(503, "Your subscription cannot be cancelled right now, so nothing was deleted. Please try again later.", "Langganan anda tidak dapat dibatalkan sekarang, jadi tiada apa-apa dipadam. Sila cuba lagi nanti.");
      await stripe().subscriptions.cancel(m.subscription);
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
