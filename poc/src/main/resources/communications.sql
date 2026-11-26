create table if not exists plan_notices (
  event_id uuid primary key, plan_id uuid not null, owner_id bigint not null,
  message text not null, created_at timestamptz not null default now()
);

create table if not exists plan_reminders (
  plan_id uuid primary key, owner_id bigint not null, due_date date not null,
  label varchar(120) not null, delivered boolean not null default false
);

alter table plan_notices add column if not exists push_sent_at timestamptz;
alter table plan_notices add column if not exists push_attempts integer not null default 0;
alter table plan_notices add column if not exists push_next_attempt timestamptz not null default now();
