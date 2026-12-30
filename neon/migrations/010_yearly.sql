-- Whether the plan is paid by the year. Stripe decides it; this copy is for the account page.
alter table scamshield_web.members add column yearly boolean not null default false;
grant update (yearly) on scamshield_web.members to scamshield_web;
