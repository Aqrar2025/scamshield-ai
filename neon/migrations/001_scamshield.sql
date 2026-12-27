-- ScamShield AI on Neon. No accounts, and no table for scans because scans are never stored.
--
-- Neon's Data API stays off, so the only way in is through the two functions. They step down to the narrow roles below
-- before each query, and row-level security applies to those roles.

create schema scamshield;
revoke all on schema scamshield from public;

create role scamshield_api nologin noinherit;     -- answers the app
create role scamshield_daily nologin noinherit;   -- refreshes the lists once a day
grant scamshield_api, scamshield_daily to current_user;
grant usage on schema scamshield to scamshield_api, scamshield_daily;

-- Official alert lists, each entry with its source.
create table scamshield.official_entries (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('url', 'phone', 'name')),
  value text not null check (char_length(value) between 1 and 500),
  name text not null check (char_length(name) between 1 and 500),
  source text not null check (char_length(source) between 1 and 80),
  added_on text not null default '' check (char_length(added_on) <= 20),
  fetched_at timestamptz not null default now(),
  unique (kind, value, source)
);
create index on scamshield.official_entries (source);

-- Anonymous reports. Both hashes are keyed and the content is encrypted, so neither the phone nor the item can be read here.
create table scamshield.reports (
  id uuid primary key default gen_random_uuid(),
  reporter_hash text not null check (reporter_hash ~ '^[0-9a-f]{64}$'),
  kind text not null check (kind in ('message', 'url', 'phone')),
  value_hash text not null check (value_hash ~ '^[0-9a-f]{64}$'),
  payload text not null check (char_length(payload) between 20 and 70000),
  category text not null check (category ~ '^[a-z_]{1,40}$'),
  status text not null default 'unverified' check (status in ('unverified', 'rejected')),
  created_at timestamptz not null default now(),
  unique (reporter_hash, kind, value_hash)
);
create index on scamshield.reports (value_hash);
create index on scamshield.reports (created_at);

-- App versions already announced, so no phone is told twice.
create table scamshield.announcements (
  version integer primary key check (version > 0),
  created_at timestamptz not null default now()
);

-- Request counts per minute under a keyed hash of the sender's address. Unlogged: never written to backups.
create unlogged table scamshield.rate (
  key text not null check (key ~ '^[a-z]:[0-9a-f]{64}$'),
  minute bigint not null,
  used integer not null,
  primary key (key, minute)
);

-- Paid scam.ai checks used per day, so spending is capped across every copy of the server.
create table scamshield.daily_use (
  day date primary key,
  used integer not null
);

alter table scamshield.official_entries enable row level security;
alter table scamshield.reports enable row level security;
alter table scamshield.announcements enable row level security;
alter table scamshield.rate enable row level security;
alter table scamshield.daily_use enable row level security;

-- The app's server: read lists, add an unverified report, delete only the reports of the phone that asks.
grant select on scamshield.official_entries to scamshield_api;
create policy api_reads_lists on scamshield.official_entries for select to scamshield_api using (true);

grant select (id, reporter_hash, kind, value_hash, status) on scamshield.reports to scamshield_api;
grant insert (reporter_hash, kind, value_hash, payload, category) on scamshield.reports to scamshield_api;   -- status and date cannot be sent
grant delete on scamshield.reports to scamshield_api;
create policy api_counts_reports on scamshield.reports for select to scamshield_api using (true);
create policy api_adds_reports on scamshield.reports for insert to scamshield_api with check (status = 'unverified');
create policy api_forgets_own on scamshield.reports for delete to scamshield_api
  using (reporter_hash = (select nullif(current_setting('scamshield.reporter', true), '')));

-- The daily job: replace lists, apply retention, remember announcements. It cannot read who reported what.
grant select, insert, delete on scamshield.official_entries to scamshield_daily;
create policy daily_keeps_lists on scamshield.official_entries for all to scamshield_daily using (true) with check (true);
grant select (created_at), delete on scamshield.reports to scamshield_daily;
create policy daily_sees_old on scamshield.reports for select to scamshield_daily using (created_at < now() - interval '365 days');
create policy daily_drops_old on scamshield.reports for delete to scamshield_daily using (created_at < now() - interval '365 days');
grant select, insert on scamshield.announcements to scamshield_daily;
create policy daily_announces on scamshield.announcements for all to scamshield_daily using (true) with check (true);

grant select (minute), delete on scamshield.rate to scamshield_daily;
create policy daily_sees_old_rate on scamshield.rate for select to scamshield_daily using (minute < floor(extract(epoch from now()) / 60));
create policy daily_drops_old_rate on scamshield.rate for delete to scamshield_daily using (minute < floor(extract(epoch from now()) / 60));

-- Takes `cost` from this minute's allowance. Returns 0 when allowed, otherwise the seconds to wait.
create function scamshield.take(p_key text, p_cost integer, p_limit integer) returns integer
language plpgsql security definer set search_path = '' as $$
declare
  m bigint := floor(extract(epoch from clock_timestamp()) / 60);
begin
  delete from scamshield.rate where minute < m;
  if p_cost <= p_limit then
    insert into scamshield.rate as r (key, minute, used) values (p_key, m, p_cost)
      on conflict (key, minute) do update set used = r.used + excluded.used where r.used + excluded.used <= p_limit;
    if found then return 0; end if;
  end if;
  return 60 - floor(extract(epoch from clock_timestamp()))::bigint % 60;
end $$;

-- Reserves one paid check. False once today's limit is used up.
create function scamshield.reserve_paid(p_limit integer) returns boolean
language plpgsql security definer set search_path = '' as $$
begin
  if p_limit < 1 then return false; end if;
  insert into scamshield.daily_use as d (day, used) values ((now() at time zone 'utc')::date, 1)
    on conflict (day) do update set used = d.used + 1 where d.used < p_limit;
  return found;
end $$;

create function scamshield.paid_today() returns integer
language sql stable security definer set search_path = '' as $$
  select coalesce((select used from scamshield.daily_use where day = (now() at time zone 'utc')::date), 0)
$$;

revoke all on all functions in schema scamshield from public;
grant execute on function scamshield.take(text, integer, integer), scamshield.reserve_paid(integer), scamshield.paid_today() to scamshield_api;
