import "server-only";
import { NextResponse } from "next/server";

export const say = (status: number, message: string) => NextResponse.json({ message }, { status, headers: { "Cache-Control": "no-store" } });
/** Reads a small JSON body sent by our own pages. Anything else gets null. */
export async function body(r: Request, max = 45_000): Promise<Record<string, unknown> | null> {
  if (r.headers.get("sec-fetch-site") !== "same-origin" || !r.headers.get("content-type")?.startsWith("application/json")) return null;
  const t = await r.text();
  if (t.length > max) return null;
  try { const v = JSON.parse(t); return v && typeof v === "object" && !Array.isArray(v) ? v : null; } catch { return null; }
}
export const text = (v: unknown, max: number) => typeof v === "string" && v.trim() && v.length <= max ? v.trim() : null;
export const email = (v: unknown) => { const t = text(v, 254); return t && /^[^\s@<>"',;]+@[^\s@<>"',;]+\.[^\s@<>"',;]{2,}$/.test(t) ? t : null; };
