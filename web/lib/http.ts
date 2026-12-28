import "server-only";
import { NextResponse } from "next/server";

/** A short answer in both languages. The page shows the one the visitor chose. */
export const say = (status: number, message: string, ms: string) => NextResponse.json({ message, ms }, { status, headers: { "Cache-Control": "no-store" } });
export const NOT_OURS = ["Please use the button on our page.", "Sila gunakan butang di laman kami."] as const;
export const SIGN_IN = ["Sign in first.", "Log masuk dahulu."] as const;
/** Reads a small JSON body sent by our own pages. Anything else gets null. */
export async function body(r: Request, max = 45_000): Promise<Record<string, unknown> | null> {
  if (r.headers.get("sec-fetch-site") !== "same-origin" || !r.headers.get("content-type")?.startsWith("application/json")) return null;
  const t = await r.text();
  if (t.length > max) return null;
  try { const v = JSON.parse(t); return v && typeof v === "object" && !Array.isArray(v) ? v : null; } catch { return null; }
}
export const text = (v: unknown, max: number) => typeof v === "string" && v.trim() && v.length <= max ? v.trim() : null;
export const email = (v: unknown) => { const t = text(v, 254); return t && /^[^\s@<>"',;]+@[^\s@<>"',;]+\.[^\s@<>"',;]{2,}$/.test(t) ? t : null; };
