import { auth } from "@clerk/nextjs/server";
import { change } from "@/lib/activity";
import { body, say, SIGN_IN } from "@/lib/http";

export async function POST(r: Request) {
  const { userId } = await auth();
  return userId ? change(userId, "web", await body(r, 20_000)) : say(401, ...SIGN_IN);
}
