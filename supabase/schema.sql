-- ScamShield AI — Supabase schema (untested scaffolding; see docs/MIGRATION_SUPABASE.md)
-- Mirrors the FastAPI/Postgres model. No user accounts: a device is known only by an anonymous install id.
-- Run in the Supabase SQL editor, or `supabase db push` with these in supabase/migrations/.

create extension if not exists pgcrypto;

-- Official alert lists (public read). Written only by the service role (the daily sync job).
create table if not exists public.threat_intelligence (
  id uuid primary key default gen_random_uuid(),
  kind text not null check (kind in ('url','phone','name')),
  value text not null check (char_length(value) <= 500),
  name text not null check (char_length(name) <= 500),
  source text not null,
  added_on text default '',
  fetched_at timestamptz not null default now()
);
create index if not exists ti_source on public.threat_intelligence (source);
create index if not exists ti_value on public.threat_intelligence (value);

-- Anonymous community reports. A device may INSERT its own; nobody may read raw rows from the client.
create table if not exists public.community_reports (
  id uuid primary key default gen_random_uuid(),
  reporter_hash text not null check (char_length(reporter_hash) = 64),
  kind text not null check (kind in ('url','phone','message')),
  value_hash text not null check (char_length(value_hash) = 64),
  payload bytea not null,                         -- encrypted on the phone before it is sent
  category text not null check (char_length(category) <= 40),
  status text not null default 'unverified' check (status in ('unverified','confirmed','rejected')),
  created_at timestamptz not null default now()
);
create index if not exists cr_reporter on public.community_reports (reporter_hash);
create index if not exists cr_value on public.community_reports (value_hash);

-- Small key/value table the app reads for the "update available" prompt and the model version.
create table if not exists public.app_meta (
  key text primary key,
  value text not null
);
insert into public.app_meta (key, value) values
  ('latest_app_version','0'),
  ('release_url','https://github.com/Aqrar2025/scamshield-ai/releases/latest')
on conflict (key) do nothing;

-- A value is "seen" (shown to others) only after enough different devices report it. Aggregate only — no raw rows leak.
create or replace view public.reported_values as
  select value_hash, kind, count(distinct reporter_hash) as devices, max(created_at) as last_seen
  from public.community_reports
  group by value_hash, kind
  having count(distinct reporter_hash) >= 3;
