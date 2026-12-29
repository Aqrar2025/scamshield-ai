import { auth } from "@clerk/nextjs/server";
import { body, say, SIGN_IN } from "@/lib/http";
import { leave } from "@/lib/leave";

export async function DELETE(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(401, ...SIGN_IN);
  return (await body(r))?.confirm === "delete" ? leave(userId) : say(400, "Please confirm on the account page.", "Sila sahkan di halaman akaun.");
}
