-- The app's own account page. A phone may see when the member's phones signed in, which one it is itself, and sign out the others.
-- The hash of a key never leaves the database. Safe to run twice.

create or replace function scamshield_web.app_phones(p_key text) returns table (since timestamptz, this boolean)
language sql stable security definer set search_path = '' as $$
  select s.created_at, s.key_hash = p_key from scamshield_web.app_sessions s
  where s.expires_at > now() and s.user_id = (select m.user_id from scamshield_web.app_sessions m where m.key_hash = p_key and m.expires_at > now())
  order by s.created_at desc $$;

create or replace function scamshield_web.app_end_others(p_key text) returns integer
language sql security definer set search_path = '' as $$
  with gone as (delete from scamshield_web.app_sessions s where s.key_hash <> p_key
    and s.user_id = (select m.user_id from scamshield_web.app_sessions m where m.key_hash = p_key and m.expires_at > now()) returning 1)
  select count(*)::int from gone $$;

revoke all on function scamshield_web.app_phones(text), scamshield_web.app_end_others(text) from public;
grant execute on function scamshield_web.app_phones(text), scamshield_web.app_end_others(text) to scamshield_web;
