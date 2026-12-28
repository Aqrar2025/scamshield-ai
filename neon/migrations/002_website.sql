-- The website's own tables: plans, monthly use, and requests to hear about the app. No message, link or number a visitor checks
-- is ever stored here. The website signs in as scamshield_web, which cannot see the app's tables, and row-level security limits
-- it to the member named in the current transaction.

create schema scamshield_web;
revoke all on schema scamshield_web from public;
create role scamshield_web login noinherit;       -- its password is set by hand, never here
grant usage on schema scamshield_web to scamshield_web;

create table scamshield_web.members (
  user_id text primary key check (user_id ~ '^user_[A-Za-z0-9]{10,60}$'),
  plan text not null default 'free' check (plan in ('free', 'plus')),
  status text not null default 'none' check (char_length(status) <= 30),
  customer text unique check (customer ~ '^cus_[A-Za-z0-9_]{5,80}$'),
  subscription text unique check (subscription ~ '^sub_[A-Za-z0-9_]{5,80}$'),
  paid_until timestamptz,
  ends_at_period boolean not null default false,
  joined_at timestamptz not null default now()
);
create table scamshield_web.monthly_use (
  user_id text not null references scamshield_web.members on delete cascade,
  month date not null,
  used integer not null check (used >= 0),
  primary key (user_id, month)
);
-- Second opinions: when, what kind and the outcome. Never the text itself.
create table scamshield_web.opinions (
  id bigint generated always as identity primary key,
  user_id text not null references scamshield_web.members on delete cascade,
  kind text not null check (kind in ('message', 'url', 'phone')),
  level text not null check (level in ('low', 'caution', 'high', 'critical')),
  score integer not null check (score between 0 and 100),
  category text not null check (category ~ '^[a-z_]{1,40}$'),
  checked_at timestamptz not null default now()
);
create index on scamshield_web.opinions (user_id, checked_at desc);
-- People who asked to hear when the app is out. The address is encrypted; the keyed hash only stops duplicates.
create table scamshield_web.interest (
  email_hash text primary key check (email_hash ~ '^[0-9a-f]{64}$'),
  email text not null check (char_length(email) between 20 and 600),
  created_at timestamptz not null default now()
);
create table scamshield_web.stripe_events (id text primary key check (char_length(id) <= 100), seen_at timestamptz not null default now());
create unlogged table scamshield_web.rate (key text not null check (key ~ '^[a-z]:[0-9a-f]{64}$'), slot bigint not null, used integer not null, primary key (key, slot));

alter table scamshield_web.members enable row level security;
alter table scamshield_web.monthly_use enable row level security;
alter table scamshield_web.opinions enable row level security;
alter table scamshield_web.interest enable row level security;
alter table scamshield_web.stripe_events enable row level security;
alter table scamshield_web.rate enable row level security;

create function scamshield_web.me() returns text language sql stable set search_path = '' as $$ select nullif(current_setting('scamshield.user', true), '') $$;

grant select, insert, update, delete on scamshield_web.members, scamshield_web.monthly_use to scamshield_web;
grant select, insert on scamshield_web.opinions to scamshield_web;
create policy own_member on scamshield_web.members for all to scamshield_web using (user_id = (select scamshield_web.me())) with check (user_id = (select scamshield_web.me()));
create policy own_use on scamshield_web.monthly_use for all to scamshield_web using (user_id = (select scamshield_web.me())) with check (user_id = (select scamshield_web.me()));
create policy own_opinions on scamshield_web.opinions for all to scamshield_web using (user_id = (select scamshield_web.me())) with check (user_id = (select scamshield_web.me()));
-- The website can add an address, but cannot read any back.
grant insert on scamshield_web.interest to scamshield_web;
create policy add_interest on scamshield_web.interest for insert to scamshield_web with check (true);
grant select, insert, delete on scamshield_web.stripe_events to scamshield_web;
create policy see_events on scamshield_web.stripe_events for all to scamshield_web using (true) with check (true);

-- Counts one action in a window of p_seconds. False when p_limit is used up.
create function scamshield_web.take(p_key text, p_limit integer, p_seconds integer) returns boolean
language plpgsql security definer set search_path = '' as $$
declare s bigint := floor(extract(epoch from clock_timestamp()) / p_seconds) * p_seconds;
begin
  delete from scamshield_web.rate where slot < extract(epoch from clock_timestamp()) - 86400;
  insert into scamshield_web.rate as r (key, slot, used) values (p_key, s, 1)
    on conflict (key, slot) do update set used = r.used + 1 where r.used < p_limit;
  return found;
end $$;
revoke all on all functions in schema scamshield_web from public;
grant execute on function scamshield_web.me(), scamshield_web.take(text, integer, integer) to scamshield_web;
