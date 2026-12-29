import { auth } from "@clerk/nextjs/server";
import names from "@/generated/names.json";
import { member, monthOf } from "@/lib/db";
import { say, SIGN_IN } from "@/lib/http";
import { paymentsOn } from "@/lib/on";
import { can } from "@/lib/plans";
import { csv, MONTH } from "@/lib/report";

/** One month of a member's own checks as a file for a spreadsheet. */
export async function GET(r: Request) {
  const { userId } = await auth(), month = new URL(r.url).searchParams.get("month") ?? "";
  if (!userId) return say(401, ...SIGN_IN);
  if (!MONTH.test(month)) return say(400, "Choose a month.", "Pilih bulan.");
  try {
    if (!can((await member(userId)).plan, paymentsOn(userId)).reports) return say(402, "Reports are part of Pro.", "Laporan adalah sebahagian daripada Pro.");
    return new Response(csv((await monthOf(userId, `${month}-01`)).checks, names), { headers: { "Content-Type": "text/csv; charset=utf-8", "Content-Disposition": `attachment; filename="scamshield-${month}.csv"`, "Cache-Control": "no-store" } });
  } catch { return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); }
}
