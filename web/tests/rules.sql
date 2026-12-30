-- Run as the owner on a fresh database with both migrations applied. Any broken rule stops the script.
\set ON_ERROR_STOP on
create function pg_temp.refused(q text) returns void language plpgsql as $$ begin
  begin execute q; exception when insufficient_privilege or check_violation then return; end;
  raise exception 'This should have been refused: %', q; end $$;
create function pg_temp.is(what text, got bigint, want bigint) returns void language plpgsql as $$ begin
  if got is distinct from want then raise exception '%: got %, wanted %', what, got, want; end if; end $$;
grant scamshield_web to current_user;
set role scamshield_web;

select set_config('scamshield.user', 'user_aaaaaaaaaaaa', false);
insert into scamshield_web.members (user_id) values ('user_aaaaaaaaaaaa');
insert into scamshield_web.monthly_use values ('user_aaaaaaaaaaaa', '2026-12-01', 1);
insert into scamshield_web.opinions (user_id, kind, level, score, category) values ('user_aaaaaaaaaaaa', 'url', 'high', 60, 'phishing');
select pg_temp.refused($q$insert into scamshield_web.members (user_id, plan) values ('user_bbbbbbbbbbbb', 'plus')$q$);
select pg_temp.refused($q$insert into scamshield_web.opinions (user_id, kind, level, score, category) values ('user_bbbbbbbbbbbb', 'url', 'high', 60, 'phishing')$q$);
select pg_temp.refused($q$update scamshield_web.members set plan = 'gold'$q$);
select pg_temp.refused($q$select * from scamshield_web.interest$q$);
select pg_temp.refused($q$select * from scamshield_web.rate$q$);
insert into scamshield_web.feedback (kind, level, score, category, answer, model) values ('url', 'high', 60, 'phishing', 'too_high', 'm');
select pg_temp.refused($q$select * from scamshield_web.feedback$q$);
select pg_temp.refused($q$insert into scamshield_web.feedback (kind, level, score, category, answer, model) values ('url', 'high', 60, 'phishing', 'hello', 'm')$q$);
insert into scamshield_web.checks values ('user_aaaaaaaaaaaa', '00000000-0000-4000-8000-000000000001', 'app', 'qr', 'high', 70, 'phishing', now());
insert into scamshield_web.opinions (user_id, kind) values ('user_aaaaaaaaaaaa', 'url');
select pg_temp.refused($q$insert into scamshield_web.opinions (user_id, kind, level) values ('user_aaaaaaaaaaaa', 'url', 'high')$q$);
select pg_temp.refused($q$insert into scamshield_web.checks values ('user_bbbbbbbbbbbb', '00000000-0000-4000-8000-000000000002', 'app', 'url', 'high', 70, 'phishing', now())$q$);
select pg_temp.refused($q$insert into scamshield_web.checks values ('user_aaaaaaaaaaaa', '00000000-0000-4000-8000-000000000003', 'app', 'url', 'high', 70, 'http://a.top', now())$q$);
select pg_temp.refused($q$select * from scamshield.reports$q$);
select pg_temp.refused($q$select * from scamshield.official_entries$q$);
select pg_temp.refused($q$create table scamshield_web.mine (a int)$q$);

update scamshield_web.members set plan = 'pro';
select pg_temp.refused($q$update scamshield_web.members set plan = 'gold'$q$);
select pg_temp.is('asked today', scamshield_web.asked_today(), 0);
select pg_temp.refused($q$select scamshield.paid_today()$q$);
update scamshield_web.members set customer = 'cus_aaaaa';
select pg_temp.is('found by customer', (select count(*) from scamshield_web.member_of('cus_aaaaa') w where w = 'user_aaaaaaaaaaaa'), 1);
select pg_temp.is('unknown customer', (select count(*) from scamshield_web.member_of('cus_zzzzz') w where w is not null), 0);

select set_config('scamshield.user', 'user_bbbbbbbbbbbb', false);
insert into scamshield_web.members (user_id) values ('user_bbbbbbbbbbbb');
select pg_temp.is('members seen', (select count(*) from scamshield_web.members), 1);
select pg_temp.is('opinions seen', (select count(*) from scamshield_web.opinions), 0);
select pg_temp.is('checks seen', (select count(*) from scamshield_web.checks), 0);
with x as (delete from scamshield_web.checks where true returning 1) select pg_temp.is('checks of others deleted', (select count(*) from x), 0);
with x as (update scamshield_web.members set plan = 'plus' where user_id = 'user_aaaaaaaaaaaa' returning 1) select pg_temp.is('others changed', (select count(*) from x), 0);
with x as (delete from scamshield_web.members where user_id = 'user_aaaaaaaaaaaa' returning 1) select pg_temp.is('others deleted', (select count(*) from x), 0);
select set_config('scamshield.user', '', false);
select pg_temp.is('seen by nobody', (select count(*) from scamshield_web.members), 0);

insert into scamshield_web.interest (email_hash, email) values (repeat('a', 64), repeat('x', 40));
select pg_temp.is('takes allowed', (select count(*) from (select scamshield_web.take('o:' || repeat('b', 64), 3, 86400) ok from generate_series(1, 5)) t where ok), 3);

select set_config('scamshield.user', 'user_aaaaaaaaaaaa', false);
delete from scamshield_web.members;

-- The owner's page. B is a member, C is made an admin by the database owner.
select set_config('scamshield.user', 'user_bbbbbbbbbbbb', false);
select pg_temp.refused($q$insert into scamshield_web.admins values ('user_bbbbbbbbbbbb')$q$);
select pg_temp.refused($q$select * from scamshield_web.admins$q$);
select pg_temp.refused($q$update scamshield_web.members set gift = 'pro'$q$);
select pg_temp.refused($q$update scamshield_web.members set blocked = false$q$);
select pg_temp.refused($q$select scamshield_web.admin_overview()$q$);
select pg_temp.refused($q$select * from scamshield_web.admin_members(array['user_bbbbbbbbbbbb'])$q$);
select pg_temp.refused($q$select scamshield_web.admin_gift('user_bbbbbbbbbbbb', 'pro', 30)$q$);
select pg_temp.refused($q$select scamshield_web.admin_block('user_bbbbbbbbbbbb', true)$q$);
select pg_temp.refused($q$select scamshield_web.admin_notice('Hello there', 'Hai semua', 3)$q$);
select pg_temp.refused($q$select * from scamshield_web.notices$q$);
select pg_temp.refused($q$select * from scamshield_web.admin_log$q$);
select set_config('scamshield.user', '', false);
select pg_temp.refused($q$select scamshield_web.admin_overview()$q$);
select set_config('scamshield.user', 'user_cccccccccccc', false);
insert into scamshield_web.members (user_id) values ('user_cccccccccccc');
reset role;
insert into scamshield_web.admins (user_id) values ('user_cccccccccccc');
set role scamshield_web;
select pg_temp.is('admin', scamshield_web.is_admin()::int, 1);
select pg_temp.is('members counted', (scamshield_web.admin_overview()->>'members')::bigint, 2);
select pg_temp.is('given', scamshield_web.admin_gift('user_bbbbbbbbbbbb', 'pro', 30)::int, 1);
select pg_temp.is('given to nobody', scamshield_web.admin_gift('user_zzzzzzzzzzzz', 'pro', 30)::int, 0);
select pg_temp.is('blocked', scamshield_web.admin_block('user_bbbbbbbbbbbb', true)::int, 1);
select pg_temp.is('an admin cannot be blocked', scamshield_web.admin_block('user_cccccccccccc', true)::int, 0);
select pg_temp.is('seen by the admin', (select count(*) from scamshield_web.admin_members(array['user_bbbbbbbbbbbb']) where gift = 'pro' and blocked and not admin), 1);
select scamshield_web.admin_notice('First notice', 'Notis pertama', 3), scamshield_web.admin_notice('Second notice', 'Notis kedua', 3);
select pg_temp.is('one notice', (select count(*) from scamshield_web.notice_now() where en = 'Second notice'), 1);
select pg_temp.is('logged', jsonb_array_length(scamshield_web.admin_overview()->'log'), 4);
select scamshield_web.admin_notice(null, null, 1);
select pg_temp.is('no notice', (select count(*) from scamshield_web.notice_now()), 0);
select set_config('scamshield.user', 'user_aaaaaaaaaaaa', false);

-- A month that is paid once: only through its function, once for each payment, one after the other, and the owner of the payment is found.
select set_config('scamshield.user', 'user_cccccccccccc', false);
select pg_temp.refused($q$insert into scamshield_web.months values ('pi_aaaaaaaa', 'user_cccccccccccc', 'pro', now(), now() + interval '9 years')$q$);
select pg_temp.refused($q$update scamshield_web.months set ends_at = now() + interval '9 years'$q$);
select pg_temp.is('month added', scamshield_web.add_month('pi_aaaaaaaa', 'plus', now())::int, 1);
select pg_temp.is('same payment again', scamshield_web.add_month('pi_aaaaaaaa', 'plus', now())::int, 0);
select pg_temp.is('second month', scamshield_web.add_month('pi_bbbbbbbb', 'plus', now())::int, 1);
select pg_temp.is('ends after two months', (select count(*) from scamshield_web.months b join scamshield_web.months a on a.payment = 'pi_aaaaaaaa' where b.payment = 'pi_bbbbbbbb' and b.starts_at = a.ends_at and b.ends_at = b.starts_at + interval '1 month'), 1);
select pg_temp.is('seen by the admin', (select count(*) from scamshield_web.admin_months() where plan = 'plus'), 1);
select set_config('scamshield.user', 'user_bbbbbbbbbbbb', false);
select pg_temp.is('hidden from others', (select count(*) from scamshield_web.months), 0);
select pg_temp.refused($q$select * from scamshield_web.admin_months()$q$);
select set_config('scamshield.user', '', false);
select pg_temp.refused($q$select scamshield_web.add_month('pi_cccccccc', 'pro', now())$q$);
select pg_temp.is('given back', (select count(*) from scamshield_web.end_month('pi_aaaaaaaa') where user_id = 'user_cccccccccccc' and plan = 'plus'), 1);
select pg_temp.is('given back once', (select count(*) from scamshield_web.end_month('pi_aaaaaaaa')) + (select count(*) from scamshield_web.end_month('pi_unknown1')), 0);
select set_config('scamshield.user', 'user_cccccccccccc', false);
select pg_temp.is('the next one moves forward', (select count(*) from scamshield_web.months where payment = 'pi_bbbbbbbb' and starts_at <= now() and ends_at between now() + interval '27 days' and now() + interval '33 days'), 1);

-- Phones: a key sees its own member's phones and ends the others, and an unknown one does nothing.
select set_config('scamshield.user', 'user_cccccccccccc', false);
select scamshield_web.app_code(repeat('a', 64), repeat('c', 43)); select scamshield_web.app_start(repeat('a', 64), repeat('c', 43), repeat('1', 64));
select scamshield_web.app_code(repeat('b', 64), repeat('c', 43)); select scamshield_web.app_start(repeat('b', 64), repeat('c', 43), repeat('2', 64));
select set_config('scamshield.user', 'user_bbbbbbbbbbbb', false);
select scamshield_web.app_code(repeat('d', 64), repeat('c', 43)); select scamshield_web.app_start(repeat('d', 64), repeat('c', 43), repeat('3', 64));
select set_config('scamshield.user', '', false);
select pg_temp.is('own phones', (select count(*) from scamshield_web.app_phones(repeat('1', 64))), 2);
select pg_temp.is('this phone', (select count(*) from scamshield_web.app_phones(repeat('1', 64)) where this), 1);
select pg_temp.is('unknown key', (select count(*) from scamshield_web.app_phones(repeat('9', 64))) + scamshield_web.app_end_others(repeat('9', 64)), 0);
select pg_temp.is('others ended', scamshield_web.app_end_others(repeat('1', 64)), 1);
select pg_temp.is('this one stays', (select count(*) from scamshield_web.app_member(repeat('1', 64)) w where w is not null), 1);
select pg_temp.is('someone else stays', (select count(*) from scamshield_web.app_member(repeat('3', 64)) w where w is not null), 1);

reset role;
select pg_temp.is('left after deleting', (select count(*) from scamshield_web.opinions) + (select count(*) from scamshield_web.monthly_use) + (select count(*) from scamshield_web.checks), 0);
select 'All database rules hold' as result;
