-- Free, Plus and Pro.
alter table scamshield_web.members drop constraint members_plan_check;
alter table scamshield_web.members add constraint members_plan_check check (plan in ('free', 'plus', 'pro'));

-- How many paid scam.ai checks have been made today, for everyone together. The website uses it to keep room for Plus and Pro when the
-- shared daily limit runs low. It returns one number and nothing about who asked.
create function scamshield_web.asked_today() returns integer language sql stable security definer set search_path = '' as $$ select scamshield.paid_today() $$;
revoke all on function scamshield_web.asked_today() from public;
grant execute on function scamshield_web.asked_today() to scamshield_web;
