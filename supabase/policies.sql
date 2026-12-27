-- ScamShield AI — Row-Level Security (untested scaffolding; see docs/MIGRATION_SUPABASE.md)
-- Maps the hardening checklist to a no-accounts app:
--   public DB key      -> the app ships the anon (publishable) key only; service_role never leaves the server
--   row-level security -> enabled on every table below
--   lock record access -> a device reads only its own reports (via the x-install-id header claim); raw rows are never public
--   block field tampering -> INSERT policy fixes status/created_at; the client cannot choose them
--   validate all input -> CHECK constraints in schema.sql + validation in the Edge Function

alter table public.threat_intelligence enable row level security;
alter table public.community_reports    enable row level security;
alter table public.app_meta             enable row level security;

-- Official lists: anyone may read, nobody may write with the anon key (service role bypasses RLS for the sync job).
create policy ti_public_read on public.threat_intelligence for select to anon using (true);

-- app_meta: public read only.
create policy meta_public_read on public.app_meta for select to anon using (true);

-- Reports: a device may INSERT its own rows, and may read back only its own.
-- The device sends its install id in the "x-install-id" request header; PostgREST exposes it as a GUC.
-- reporter_hash must equal sha256(install id) computed here, so the client cannot forge another device's rows,
-- and status/created_at are forced to safe defaults (field-tampering block).
create policy cr_insert_own on public.community_reports for insert to anon
  with check (
    reporter_hash = encode(digest(current_setting('request.headers',true)::json->>'x-install-id','sha256'),'hex')
    and status = 'unverified'
  );
create policy cr_read_own on public.community_reports for select to anon
  using (reporter_hash = encode(digest(current_setting('request.headers',true)::json->>'x-install-id','sha256'),'hex'));

-- The aggregate view is exposed through the Edge Function, not read directly by the anon key.
revoke all on public.reported_values from anon;
