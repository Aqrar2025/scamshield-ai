-- The dashboard, the same on the website and in the app. Members who say yes also keep a list of their checks here: when, what kind
-- and the outcome. Never the text itself. The question is asked once, and the answer holds for the website and every phone.

alter table scamshield_web.members add column sync boolean;            -- null: not asked yet
alter table scamshield_web.opinions add column source text not null default 'web' check (source in ('web', 'app'));
-- A second opinion that scam.ai did not give is listed too, without a result, so that nothing disappears silently. It does not count.
alter table scamshield_web.opinions alter column level drop not null, alter column score drop not null, alter column category drop not null;
alter table scamshield_web.opinions add constraint all_or_nothing check (num_nulls(level, score, category) in (0, 3));

create table scamshield_web.checks (
  user_id text not null references scamshield_web.members on delete cascade,
  id uuid not null,                                                     -- made on the phone or in the browser, so sending twice adds nothing
  source text not null check (source in ('web', 'app')),
  kind text not null check (kind in ('message', 'url', 'phone', 'qr')),
  level text not null check (level in ('low', 'caution', 'high', 'critical')),
  score integer not null check (score between 0 and 100),
  category text not null check (category ~ '^[a-z_]{1,40}$'),
  checked_at timestamptz not null,
  primary key (user_id, id)
);
create index on scamshield_web.checks (user_id, checked_at desc);
alter table scamshield_web.checks enable row level security;
grant select, insert, update, delete on scamshield_web.checks to scamshield_web;
create policy own_checks on scamshield_web.checks for all to scamshield_web using (user_id = (select scamshield_web.me())) with check (user_id = (select scamshield_web.me()));
grant delete on scamshield_web.opinions to scamshield_web;
