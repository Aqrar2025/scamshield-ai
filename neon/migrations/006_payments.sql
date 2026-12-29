-- Which member a Stripe customer belongs to. Stripe's messages name the customer, not the member, and row-level security hides every
-- member until one is named, so this small function looks it up. It returns one id and nothing else.
create function scamshield_web.member_of(p_customer text) returns text
language sql stable security definer set search_path = '' as $$ select user_id from scamshield_web.members where customer = p_customer $$;
revoke all on function scamshield_web.member_of(text) from public;
grant execute on function scamshield_web.member_of(text) to scamshield_web;
