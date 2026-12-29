import { auth } from "@clerk/nextjs/server";
import { body, say } from "@/lib/http";
import { opinion } from "@/lib/opinion";

export const maxDuration = 60;
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, "Sign in to get a second opinion.", "Log masuk untuk mendapatkan pendapat kedua.");
  return opinion(userId, "web", await body(r));
}
