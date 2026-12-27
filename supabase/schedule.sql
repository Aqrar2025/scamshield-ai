-- Run once after the functions are deployed. Needs two Vault secrets: scamshield_url (https://PROJECT.supabase.co/functions/v1)
-- and scamshield_daily_key (the same value as the functions' DAILY_KEY).
create extension if not exists pg_cron;
create extension if not exists pg_net with schema extensions;

create or replace function scamshield.run_daily(job text) returns bigint
language sql security definer set search_path = '' as $$
  select net.http_post(
    url := (select decrypted_secret from vault.decrypted_secrets where name = 'scamshield_url') || '/daily/' || job,
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-daily-key', (select decrypted_secret from vault.decrypted_secrets where name = 'scamshield_daily_key')),
    body := '{}'::jsonb, timeout_milliseconds := 120000)
$$;
revoke all on function scamshield.run_daily(text) from public, anon, authenticated, service_role;

-- Times are UTC: just after 3 in the morning in Malaysia.
select cron.schedule('scamshield-bnm', '11 19 * * *', $$select scamshield.run_daily('bnm_fca')$$);
select cron.schedule('scamshield-sc', '14 19 * * *', $$select scamshield.run_daily('sc_ial')$$);
select cron.schedule('scamshield-tidy', '17 19 * * *', $$select scamshield.run_daily('tidy')$$);
-- Request counts are gone within about two minutes, also when nobody is using the server.
select cron.schedule('scamshield-rate', '* * * * *', $$delete from scamshield.rate where minute < floor(extract(epoch from now()) / 60)$$);
-- The scheduler's own log of runs is kept for a week.
select cron.schedule('scamshield-log', '23 19 * * *', $$delete from cron.job_run_details where end_time < now() - interval '7 days'$$);
