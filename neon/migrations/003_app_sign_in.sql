-- Lets the Android app sign in to a website account. The person signs in on the website, in their own browser. The website then hands
-- the app a one-time code, and the app swaps it for a key of its own. Only hashes of codes and keys are stored, so a copy of this
-- database signs nobody in. A code works once, for two minutes, and only for the phone that asked for it (PKCE, RFC 7636).

create table scamshield_web.app_codes (
  code_hash text primary key check (code_hash ~ '^[0-9a-f]{64}$'),
  user_id text not null references scamshield_web.members on delete cascade,
  challenge text not null check (challenge ~ '^[A-Za-z0-9_-]{43}$'),
  expires_at timestamptz not null default now() + interval '2 minutes'
);
create table scamshield_web.app_sessions (
  key_hash text primary key check (key_hash ~ '^[0-9a-f]{64}$'),
  user_id text not null references scamshield_web.members on delete cascade,
  created_at timestamptz not null default now(),
  expires_at timestamptz not null default now() + interval '180 days'
);
create index on scamshield_web.app_codes (user_id);
create index on scamshield_web.app_sessions (user_id, created_at desc);
alter table scamshield_web.app_codes enable row level security;
alter table scamshield_web.app_sessions enable row level security;

-- A member can count and end their own phones. Nothing else can be read or written except through the functions below.
grant select (user_id, created_at, expires_at), delete on scamshield_web.app_sessions to scamshield_web;
create policy own_phones on scamshield_web.app_sessions for all to scamshield_web using (user_id = (select scamshield_web.me())) with check (false);

-- For the signed-in member named in this transaction.
create function scamshield_web.app_code(p_code text, p_challenge text) returns void
language plpgsql security definer set search_path = '' as $$
declare who text := scamshield_web.me();
begin
  if who is null then raise exception 'no member'; end if;
  delete from scamshield_web.app_codes where user_id = who or expires_at < now();
  insert into scamshield_web.app_codes (code_hash, user_id, challenge) values (p_code, who, p_challenge);
end $$;

-- Swaps a code for a key and says whose it is. The code is gone after the first try, right or wrong. Ten phones at most; the oldest makes room.
create function scamshield_web.app_start(p_code text, p_challenge text, p_key text) returns text
language plpgsql security definer set search_path = '' as $$
declare c scamshield_web.app_codes;
begin
  delete from scamshield_web.app_codes where code_hash = p_code returning * into c;
  if c.user_id is null or c.expires_at < now() or c.challenge <> p_challenge then return null; end if;
  delete from scamshield_web.app_sessions where expires_at < now()
    or (user_id = c.user_id and key_hash not in (select s.key_hash from scamshield_web.app_sessions s where s.user_id = c.user_id order by s.created_at desc limit 9));
  insert into scamshield_web.app_sessions (key_hash, user_id) values (p_key, c.user_id);
  return c.user_id;
end $$;

create function scamshield_web.app_member(p_key text) returns text
language sql stable security definer set search_path = '' as $$ select user_id from scamshield_web.app_sessions where key_hash = p_key and expires_at > now() $$;

create function scamshield_web.app_end(p_key text) returns void
language sql security definer set search_path = '' as $$ delete from scamshield_web.app_sessions where key_hash = p_key $$;

revoke all on function scamshield_web.app_code(text, text), scamshield_web.app_start(text, text, text), scamshield_web.app_member(text), scamshield_web.app_end(text) from public;
grant execute on function scamshield_web.app_code(text, text), scamshield_web.app_start(text, text, text), scamshield_web.app_member(text), scamshield_web.app_end(text) to scamshield_web;
