-- Signing in from the app, as the website's own narrow login sees it. Any failed check stops the script.
\set ON_ERROR_STOP 1
set role scamshield_web;
create function pg_temp.ok(b boolean, what text) returns void language plpgsql as $$ begin if b is not true then raise exception 'FAILED: %', what; end if; end $$;
create function pg_temp.refused(q text, what text) returns void language plpgsql as $$ begin execute q; raise exception 'ALLOWED: %', what; exception when insufficient_privilege or check_violation then null; end $$;

begin; select set_config('scamshield.user', 'user_aaaaaaaaaaaa', true); insert into scamshield_web.members (user_id) values ('user_aaaaaaaaaaaa');
select scamshield_web.app_code(repeat('a', 64), repeat('A', 43)); commit;
begin; select set_config('scamshield.user', 'user_bbbbbbbbbbbb', true); insert into scamshield_web.members (user_id) values ('user_bbbbbbbbbbbb'); commit;

select pg_temp.ok(scamshield_web.app_start(repeat('a', 64), repeat('B', 43), repeat('1', 64)) is null, 'another phone cannot use the code');
select pg_temp.ok(scamshield_web.app_start(repeat('a', 64), repeat('A', 43), repeat('1', 64)) is null, 'a code is burned by a wrong try');
begin; select set_config('scamshield.user', 'user_aaaaaaaaaaaa', true); select scamshield_web.app_code(repeat('c', 64), repeat('A', 43)); commit;
select pg_temp.ok(scamshield_web.app_start(repeat('c', 64), repeat('A', 43), repeat('1', 64)) = 'user_aaaaaaaaaaaa', 'the right phone gets in');
select pg_temp.ok(scamshield_web.app_start(repeat('c', 64), repeat('A', 43), repeat('2', 64)) is null, 'a code works once');
select pg_temp.ok(scamshield_web.app_member(repeat('1', 64)) = 'user_aaaaaaaaaaaa', 'the key is known');
select pg_temp.ok(scamshield_web.app_member(repeat('2', 64)) is null, 'an unknown key is nobody');

-- An expired code
begin; select set_config('scamshield.user', 'user_aaaaaaaaaaaa', true); select scamshield_web.app_code(repeat('d', 64), repeat('A', 43)); commit;
reset role; update scamshield_web.app_codes set expires_at = now() - interval '1 second'; set role scamshield_web;
select pg_temp.ok(scamshield_web.app_start(repeat('d', 64), repeat('A', 43), repeat('3', 64)) is null, 'an old code is refused');

-- What the website itself may see
begin; select set_config('scamshield.user', 'user_bbbbbbbbbbbb', true);
select pg_temp.ok((select count(created_at) from scamshield_web.app_sessions) = 0, 'other members cannot see the phone');
delete from scamshield_web.app_sessions where user_id = 'user_aaaaaaaaaaaa'; commit;
select pg_temp.ok(scamshield_web.app_member(repeat('1', 64)) = 'user_aaaaaaaaaaaa', 'other members cannot end it');
select pg_temp.refused('select key_hash from scamshield_web.app_sessions', 'reading key hashes');
select pg_temp.refused('select 1 from scamshield_web.app_codes', 'reading codes');
select pg_temp.refused($q$insert into scamshield_web.app_sessions (key_hash, user_id) values (repeat('9', 64), 'user_aaaaaaaaaaaa')$q$, 'making a key without a code');

-- At most ten phones
do $$ begin for i in 1..12 loop perform set_config('scamshield.user', 'user_bbbbbbbbbbbb', true); perform scamshield_web.app_code(lpad(i::text, 64, '0'), repeat('B', 43)); perform scamshield_web.app_start(lpad(i::text, 64, '0'), repeat('B', 43), 'b' || lpad(i::text, 63, '0')); end loop; end $$;
begin; select set_config('scamshield.user', 'user_bbbbbbbbbbbb', true); select pg_temp.ok((select count(created_at) from scamshield_web.app_sessions) <= 10, 'ten phones at most'); commit;

select scamshield_web.app_end(repeat('1', 64));
select pg_temp.ok(scamshield_web.app_member(repeat('1', 64)) is null, 'signing out ends the key');
begin; select set_config('scamshield.user', 'user_bbbbbbbbbbbb', true); delete from scamshield_web.members where user_id = 'user_bbbbbbbbbbbb'; commit;
reset role; select pg_temp.ok((select count(*) from scamshield_web.app_sessions) = 0, 'deleting the account ends every phone');
delete from scamshield_web.members;

