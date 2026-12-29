import { auth } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { act, overview, people } from "@/lib/admin";
import { isAdmin } from "@/lib/db";
import { body, say } from "@/lib/http";

const failed = (e: unknown) => { console.error("Admin failed:", (e as { code?: string }).code ?? (e as Error).name); return say(503, "That did not work. Please try again.", "Tidak berjaya. Sila cuba lagi."); };
export async function GET(r: Request) {
  const { userId } = await auth();
  try {
    if (!userId || !(await isAdmin(userId))) return say(404, "Not found.", "Tidak ditemui.");
    const q = new URL(r.url).searchParams.get("find");
    return NextResponse.json(q === null ? await overview(userId) : await people(userId, q.trim()), { headers: { "Cache-Control": "no-store" } });
  } catch (e) { return failed(e); }
}
export async function POST(r: Request) {
  const { userId } = await auth();
  if (!userId) return say(404, "Not found.", "Tidak ditemui.");
  try { return await act(userId, await body(r, 4000)); } catch (e) { return failed(e); }
}
