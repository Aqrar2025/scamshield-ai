import { addInterest, sender, take } from "@/lib/db";
import { body, email, say } from "@/lib/http";

export async function POST(r: Request) {
  const b = await body(r, 2000), address = email(b?.email);
  if (b?.website) return say(200, "Done. We will write once, when the app is ready.");
  if (!address) return say(400, "Please enter an email address, such as aina@example.com.");
  if (!(await take("i", sender(r), 5, 3600))) return say(429, "Too many tries. Please wait an hour.");
  try { await addInterest(address); } catch { return say(503, "That was not saved. Please try again later."); }
  return say(200, "Done. We will write once, when the app is ready.");   // the same answer if the address was already there
}
