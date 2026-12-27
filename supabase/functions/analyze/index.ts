// ScamShield AI — Supabase Edge Function (Deno). UNTESTED scaffolding; see docs/MIGRATION_SUPABASE.md.
//
// Why this exists: scam.ai must be called server-side so its key is never shipped in the app. This function
// takes an item from the phone, runs the server-only checks, and returns the result the app already understands.
// It deliberately does NOT replace the on-device engine — the phone still scores everything locally; this adds
// the server-only signals (scam.ai, domain age, community reports) when the user has chosen server mode.
//
// Deploy: supabase functions deploy analyze --no-verify-jwt
// Secrets: supabase secrets set SCAMAI_API_KEY=...   (never in the app, a chat, or git)
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const SCAMAI_KEY = Deno.env.get("SCAMAI_API_KEY") ?? "";
const SCAMAI_URL = Deno.env.get("SCAMAI_URL") ?? "https://api.scam.ai/v1/checks";
const DAILY_LIMIT = Number(Deno.env.get("SCAMAI_DAILY_LIMIT") ?? "500");

// Validate all input: bounded sizes, known kinds only.
const KINDS = new Set(["url", "phone", "message"]);
function bad(msg: string) { return new Response(JSON.stringify({ error: msg }), { status: 422, headers: { "content-type": "application/json" } }); }

// Masks card/IC/OTP-like digit runs before anything leaves this server, matching the FastAPI client.
function mask(t: string): string {
  return t.replace(/\b\d[\d \-]{5,}\d\b/g, (m) => m.replace(/\d/g, "•")).slice(0, 4000);
}

Deno.serve(async (req) => {
  if (req.method !== "POST") return bad("POST only");
  let body: { kind?: string; content?: string };
  try { body = await req.json(); } catch { return bad("not json"); }
  const kind = String(body.kind ?? "");
  const content = String(body.content ?? "");
  if (!KINDS.has(kind)) return bad("unknown kind");
  if (!content || content.length > 10_000) return bad("content length");

  // Bot/abuse protection: see docs — put Cloudflare Turnstile or Supabase's built-in rate limits in front,
  // and cap per-IP here with a counter table or the platform's rate limiter.

  const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);

  // Server-only signal 1: community reports (aggregate only).
  let reported = 0;
  try {
    const { data } = await supabase.from("reported_values").select("devices").eq("kind", kind).limit(1);
    reported = data?.[0]?.devices ?? 0;
  } catch (_) { /* non-fatal */ }

  // Server-only signal 2: scam.ai, if a key is set. Failures are reported plainly, never hidden.
  let scamai: Record<string, unknown> = { state: "not_set_up" };
  if (SCAMAI_KEY) {
    try {
      const r = await fetch(SCAMAI_URL, {
        method: "POST",
        headers: { "x-api-key": SCAMAI_KEY, "X-Check-Keep": "no", "content-type": "application/json" },
        body: JSON.stringify({ kind, value: kind === "message" ? mask(content) : content }),
      });
      scamai = r.ok ? { state: "done", ...(await r.json()) } : { state: "failed", http: r.status };
    } catch (_) { scamai = { state: "failed" }; }
  }

  // The phone merges these into its own local result; it never treats a missing check as a clean one.
  return new Response(JSON.stringify({ reported, scamai }), { headers: { "content-type": "application/json" } });
});
