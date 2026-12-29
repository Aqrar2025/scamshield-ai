-- The owner's side of the website. Who is an admin is written here by hand, as the database owner. The website can ask, but it has
-- no right to add anyone, and every function below refuses when the member named in the transaction is not an admin.
-- An admin sees totals, plans and how many second opinions were used. Never what anyone checked, or how a check came out.

create table scamshield_web.admins (user_id text primary key references scamshield_web.members on delete cascade, since timestamptz not null default now());
alter table scamshield_web.members add column gift text check (gift in ('plus', 'pro')), add column gift_until timestamptz, add column blocked boolean not null default false;
create table scamshield_web.admin_log (
  id bigint generated always as identity primary key,
  admin text not null, action text not null check (action in ('gift', 'gift_end', 'block', 'unblock', 'notice', 'notice_end')),
  member text, detail text not null default '' check (char_length(detail) <= 300), at timestamptz not null default now()
);
create table scamshield_web.notices (
  id bigint generated always as identity primary key,
  en text not null check (char_length(en) between 5 and 300), ms text not null check (char_length(ms) between 5 and 300),
  starts_at timestamptz not null default now(), ends_at timestamptz not null check (ends_at > starts_at)
);
alter table scamshield_web.admins enable row level security;
alter table scamshield_web.admin_log enable row level security;
alter table scamshield_web.notices enable row level security;
-- A member can see their own gift and block, but the website cannot change them outside the functions below.
revoke insert, update on scamshield_web.members from scamshield_web;
grant insert (user_id, sync, customer), update (plan, status, customer, subscription, paid_until, ends_at_period, sync) on scamshield_web.members to scamshield_web;

create function scamshield_web.is_admin() returns boolean language sql stable security definer set search_path = '' as $$
  select exists (select 1 from scamshield_web.admins where user_id = scamshield_web.me()) $$;
create function scamshield_web.must_be_admin() returns text language plpgsql stable security definer set search_path = '' as $$
begin
  if not scamshield_web.is_admin() then raise insufficient_privilege using message = 'admins only'; end if;
  return scamshield_web.me();
end $$;

create function scamshield_web.admin_overview() returns jsonb language plpgsql stable security definer set search_path = '' as $$
declare m0 timestamptz := date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur') at time zone 'Asia/Kuala_Lumpur';
begin
  perform scamshield_web.must_be_admin();
  return jsonb_build_object(
    'members', (select count(*) from scamshield_web.members), 'fresh', (select count(*) from scamshield_web.members where joined_at > now() - interval '7 days'),
    'plus', (select count(*) from scamshield_web.members where plan = 'plus'), 'pro', (select count(*) from scamshield_web.members where plan = 'pro'),
    'ending', (select count(*) from scamshield_web.members where plan <> 'free' and ends_at_period), 'past_due', (select count(*) from scamshield_web.members where status = 'past_due'),
    'gifts', (select count(*) from scamshield_web.members where gift is not null and (gift_until is null or gift_until > now())), 'blocked', (select count(*) from scamshield_web.members where blocked),
    'phones', (select count(*) from scamshield_web.app_sessions where expires_at > now()),
    'paid_today', scamshield.paid_today(), 'opinions', (select count(level) from scamshield_web.opinions where checked_at >= m0), 'unanswered', (select count(*) - count(level) from scamshield_web.opinions where checked_at >= m0),
    'saved', (select count(*) from scamshield_web.checks where checked_at >= m0), 'interest', (select count(*) from scamshield_web.interest),
    'feedback', (select coalesce(jsonb_object_agg(answer, n), '{}') from (select answer, count(*) n from scamshield_web.feedback group by answer) f),
    'stripe_last', (select max(seen_at) from scamshield_web.stripe_events),
    'log', (select coalesce(jsonb_agg(to_jsonb(l) - 'id' order by l.id desc), '[]') from (select * from scamshield_web.admin_log order by id desc limit 20) l));
end $$;

create function scamshield_web.admin_members(p_ids text[]) returns table (user_id text, plan text, status text, paid_until timestamptz, ends_at_period boolean, gift text, gift_until timestamptz, blocked boolean, admin boolean, used integer)
language plpgsql stable security definer set search_path = '' as $$
begin
  perform scamshield_web.must_be_admin();
  return query select m.user_id, m.plan, m.status, m.paid_until, m.ends_at_period, m.gift, m.gift_until, m.blocked, exists (select 1 from scamshield_web.admins a where a.user_id = m.user_id),
    coalesce((select u.used from scamshield_web.monthly_use u where u.user_id = m.user_id and u.month = date_trunc('month', now() at time zone 'Asia/Kuala_Lumpur')::date), 0)
    from scamshield_web.members m where m.user_id = any(p_ids[1:100]);
end $$;

-- Changes and their log line are saved together or not at all.
create function scamshield_web.admin_gift(p_user text, p_plan text, p_days integer) returns boolean language plpgsql security definer set search_path = '' as $$
declare who text := scamshield_web.must_be_admin(); until timestamptz := case when p_plan is not null and p_days is not null then now() + make_interval(days => least(greatest(p_days, 1), 3650)) end;
begin
  update scamshield_web.members set gift = p_plan, gift_until = until where user_id = p_user;
  if not found then return false; end if;
  insert into scamshield_web.admin_log (admin, action, member, detail) values (who, case when p_plan is null then 'gift_end' else 'gift' end, p_user, coalesce(p_plan || case when p_days is null then ', no end' else ', ' || p_days || ' days' end, ''));
  return true;
end $$;
create function scamshield_web.admin_block(p_user text, p_on boolean) returns boolean language plpgsql security definer set search_path = '' as $$
declare who text := scamshield_web.must_be_admin();
begin
  if exists (select 1 from scamshield_web.admins where user_id = p_user) then return false; end if;
  update scamshield_web.members set blocked = p_on where user_id = p_user;
  if not found then return false; end if;
  if p_on then delete from scamshield_web.app_sessions where user_id = p_user; end if;
  insert into scamshield_web.admin_log (admin, action, member) values (who, case when p_on then 'block' else 'unblock' end, p_user);
  return true;
end $$;
-- One notice at a time. A new one takes the place of the old one.
create function scamshield_web.admin_notice(p_en text, p_ms text, p_days integer) returns void language plpgsql security definer set search_path = '' as $$
declare who text := scamshield_web.must_be_admin();
begin
  delete from scamshield_web.notices where ends_at > now();
  if p_en is null then insert into scamshield_web.admin_log (admin, action) values (who, 'notice_end'); return; end if;
  insert into scamshield_web.notices (en, ms, ends_at) values (p_en, p_ms, now() + make_interval(days => least(greatest(p_days, 1), 60)));
  insert into scamshield_web.admin_log (admin, action, detail) values (who, 'notice', p_en);
end $$;
create function scamshield_web.notice_now() returns table (id bigint, en text, ms text, ends_at timestamptz) language sql stable security definer set search_path = '' as $$
  select id, en, ms, ends_at from scamshield_web.notices where starts_at <= now() and ends_at > now() order by id desc limit 1 $$;

revoke all on function scamshield_web.is_admin(), scamshield_web.must_be_admin(), scamshield_web.admin_overview(), scamshield_web.admin_members(text[]), scamshield_web.admin_gift(text, text, integer), scamshield_web.admin_block(text, boolean), scamshield_web.admin_notice(text, text, integer), scamshield_web.notice_now() from public;
grant execute on function scamshield_web.is_admin(), scamshield_web.admin_overview(), scamshield_web.admin_members(text[]), scamshield_web.admin_gift(text, text, integer), scamshield_web.admin_block(text, boolean), scamshield_web.admin_notice(text, text, integer), scamshield_web.notice_now() to scamshield_web;
