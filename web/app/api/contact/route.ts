import { sender, take } from "@/lib/db";
import { body, email, say, text } from "@/lib/http";
import { send } from "@/lib/mail";

export async function POST(r: Request) {
  const b = await body(r, 8000), from = email(b?.email), message = text(b?.message, 4000);
  if (b?.website) return say(200, "Thank you. We have your message.");   // a hidden box that only bots fill in
  if (!from) return say(400, "Please enter your email address, so we can reply.");
  if (!message) return say(400, "Please write a message of up to 4,000 characters.");
  if (!(await take("m", sender(r), 3, 3600)) || !(await take("n", "everyone", 60, 86400))) return say(429, "Too many messages for now. Please try again later.");
  const to = process.env.CONTACT_EMAIL;
  if (!to || !(await send(to, "ScamShield website message", [`From: ${from}`, message], { replyTo: from }))) return say(503, "Your message was not sent. Please try again later.");
  return say(200, "Thank you. We have your message.");
}
