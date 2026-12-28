-- "Was this result right?" on the website. Only the kind, score and answer: never the text, and nothing about who answered.
create table scamshield_web.feedback (
  id bigint generated always as identity primary key,
  kind text not null check (kind in ('message', 'url', 'phone')),
  level text not null check (level in ('low', 'caution', 'high', 'critical')),
  score integer not null check (score between 0 and 100),
  category text not null check (category ~ '^[a-z_]{1,40}$'),
  answer text not null check (answer in ('right', 'too_high', 'too_low')),
  model text not null check (char_length(model) between 1 and 40),
  created_on date not null default (now() at time zone 'Asia/Kuala_Lumpur')::date
);
alter table scamshield_web.feedback enable row level security;
grant insert (kind, level, score, category, answer, model) on scamshield_web.feedback to scamshield_web;
create policy add_feedback on scamshield_web.feedback for insert to scamshield_web with check (true);
