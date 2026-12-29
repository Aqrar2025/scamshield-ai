import { say } from "@/lib/http";
import { endKey } from "@/lib/phone";

/** Ends this phone's key. The answer is the same for a key that was already gone. */
export async function POST(r: Request) {
  try { await endKey(r); return say(200, "Signed out.", "Telah dilog keluar."); }
  catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
