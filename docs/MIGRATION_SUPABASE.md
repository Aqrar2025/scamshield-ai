# Moving the backend to Supabase (or Firebase)

**Status: scaffolding, not yet run.** The files in `supabase/` are written against the Supabase docs but have
**not** been deployed or tested — ScamShield has no Supabase project to run them in. Treat this as a plan plus
starting code, not a finished migration. The current FastAPI backend in `backend/` still works and still ships
until you decide to switch.

Why you might switch: Supabase is easier to host than FastAPI + Postgres + a proxy (click-to-deploy, managed
Postgres, built-in TLS). Why it is an odd fit: ScamShield has **no user accounts**, so most of Supabase's
value (per-user auth, per-user RLS) does not apply. The design below is therefore "public read of official
lists + locked-down anonymous report insert + an Edge Function that holds the scam.ai key", not a typical
per-user app.

## What goes where

| Today (FastAPI) | Supabase |
|---|---|
| `GET /system/status` | row in `app_meta` (read with the anon key) + the Edge Function |
| `POST /analyze` server-only signals | `supabase/functions/analyze` (Deno), which calls scam.ai with the secret key |
| `POST /reports` | direct `insert` into `community_reports` under RLS |
| daily alert-list sync | a scheduled Edge Function or GitHub Action using the **service_role** key |
| `backend/.env` secrets | `supabase secrets set …` (never in the app or git) |

## Steps

1. Create a project at supabase.com. Note the **Project URL**, the **anon (publishable) key**, and the
   **service_role key**. The anon key is safe to ship in the app; the service_role key must never leave the server.
2. Run `supabase/schema.sql` then `supabase/policies.sql` in the SQL editor (or put them in
   `supabase/migrations/` and `supabase db push`).
3. `supabase functions deploy analyze --no-verify-jwt` and
   `supabase secrets set SCAMAI_API_KEY=… SCAMAI_URL=https://api.scam.ai/v1/checks`.
4. In the app, point server mode at `https://<project>.supabase.co`, send the anon key as the `apikey` header
   and the install id as `x-install-id`. (`ApiProvider` already lets you set a base URL; add the two headers
   there. This client change is not written yet.)
5. Port the daily list sync (`backend/app/services/intel.py`) into a scheduled function that writes
   `threat_intelligence` with the service_role key.

## How your hardening checklist maps

- **Use a public DB key** — the app ships only the anon/publishable key. Everything it can do is bounded by RLS.
- **Row-level security** — enabled on every table in `policies.sql`.
- **Lock record access** — a device reads only its own reports; `reporter_hash` is derived from the
  `x-install-id` header *inside Postgres*, so a client cannot read or forge another device's rows. Raw report
  rows are never exposed to the anon key; only the aggregate `reported_values` view (behind the function) is.
- **Block field tampering** — the INSERT policy forces `status='unverified'` and the DB sets `created_at`; the
  client cannot set either. Column `CHECK`s bound every field.
- **Encrypt sensitive data** — report `payload` is already encrypted on the phone (Android Keystore) before it
  is sent, so the server stores ciphertext; Supabase adds TLS in transit and encryption at rest. Enable
  `pgcrypto` (done in `schema.sql`) if you want column-level encryption too.
- **Enforce server-side auth** — the scam.ai key lives only in the Edge Function's secrets; the function uses
  the service_role key, which the app never sees.
- **Validate all input** — `CHECK` constraints in `schema.sql` plus size/kind validation in the function.
- **Add bot protection** — put Cloudflare Turnstile or Supabase's rate limiting in front of the function and
  the report insert; a per-IP counter table is the simplest start. (Not wired yet.)

## Firebase instead

If you prefer Firebase: Firestore for `threat_intelligence`/`community_reports`, Security Rules in place of RLS
(same intent — public read of lists, constrained anonymous writes), and a Cloud Function in place of the Edge
Function for the scam.ai call. The data model and the checklist mapping are identical; only the syntax changes.

## Honest limits

- None of this is tested. Budget time to debug RLS (the header-claim trick in particular) and the function.
- Moving reports to a third party is a real privacy change from today's self-hosted, nothing-leaves-the-phone
  default. Say so in the privacy policy before you ship it.
- scam.ai still needs a real paid key, and is still only tested against a stand-in.
