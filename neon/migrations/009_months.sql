-- One month of Plus or Pro, paid once. GrabPay cannot renew by itself, so it buys these. A month ends by its own date, and nothing has to
-- happen for that. The payment's number is the key, so the same news from Stripe twice adds one month only.
create table scamshield_web.months (
  payment text primary key check (payment ~ '^pi_[A-Za-z0-9_]{5,80}$'),
  user_id text not null references scamshield_web.members on delete cascade,
  plan text not null check (plan in ('plus', 'pro')),
  starts_at timestamptz not null,
  ends_at timestamptz not null,
  taken_back boolean not null default false
);
create index on scamshield_web.months (user_id, ends_at desc);
alter table scamshield_web.months enable row level security;
grant select on scamshield_web.months to scamshield_web;
create policy own_months on scamshield_web.months for select to scamshield_web using (user_id = (select scamshield_web.me()));

-- Adds a month for the member who is named. One that is bought early starts when the one before it ends. True when it is new.
create function scamshield_web.add_month(p_payment text, p_plan text, p_paid timestamptz) returns boolean language plpgsql security definer set search_path = '' as $$
declare who text := scamshield_web.me(); start timestamptz;
begin
  if who is null then raise insufficient_privilege using message = 'no member'; end if;
  perform 1 from scamshield_web.members where user_id = who for update;   -- two payments at once wait for each other
  if not found then return false; end if;
  select greatest(p_paid, max(ends_at)) into start from scamshield_web.months where user_id = who and plan = p_plan and not taken_back;
  insert into scamshield_web.months (payment, user_id, plan, starts_at, ends_at) values (p_payment, who, p_plan, start, start + interval '1 month') on conflict do nothing;
  return found;
end $$;
-- A payment was given back or disputed. Stripe names only the payment, so this answers whose month it was, once. The months after it move forward.
create function scamshield_web.end_month(p_payment text) returns table (user_id text, plan text) language plpgsql security definer set search_path = '' as $$
declare m scamshield_web.months;
begin
  update scamshield_web.months x set taken_back = true where x.payment = p_payment and not x.taken_back returning x.* into m;
  if m.payment is null then return; end if;
  update scamshield_web.months x set starts_at = x.starts_at - (m.ends_at - greatest(m.starts_at, least(now(), m.ends_at))), ends_at = x.ends_at - (m.ends_at - greatest(m.starts_at, least(now(), m.ends_at)))
    where x.user_id = m.user_id and x.plan = m.plan and not x.taken_back and x.starts_at >= m.ends_at;
  return query select m.user_id, m.plan;
end $$;
-- For the owner's page: who has a month now.
create function scamshield_web.admin_months() returns table (user_id text, plan text, ends_at timestamptz) language plpgsql stable security definer set search_path = '' as $$
begin
  perform scamshield_web.must_be_admin();
  return query select x.user_id, x.plan, max(x.ends_at) from scamshield_web.months x where not x.taken_back and x.ends_at > now() group by 1, 2;
end $$;
revoke all on function scamshield_web.add_month(text, text, timestamptz), scamshield_web.end_month(text), scamshield_web.admin_months() from public;
grant execute on function scamshield_web.add_month(text, text, timestamptz), scamshield_web.end_month(text), scamshield_web.admin_months() to scamshield_web;
