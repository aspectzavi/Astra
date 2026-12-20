-- Managed Astra access: plans, trial credits, atomic credit consumption, and access snapshots.

create table if not exists public.plans (
  code text primary key,
  name text not null,
  description text not null default '',
  credits integer not null check (credits >= 0),
  duration_days integer not null check (duration_days > 0),
  price_kes integer not null default 0 check (price_kes >= 0),
  active boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

insert into public.plans (code, name, description, credits, duration_days, price_kes)
values
  ('free_trial', 'Free trial', 'Try Astra before choosing a package.', 10, 30, 0),
  ('student', 'Student', 'Focused study access for one month.', 100, 30, 299),
  ('standard', 'Standard', 'More credits for regular study.', 500, 30, 999),
  ('premium', 'Premium', 'High-volume access for intensive study.', 1500, 90, 1999)
on conflict (code) do update set
  name = excluded.name,
  description = excluded.description,
  credits = excluded.credits,
  duration_days = excluded.duration_days,
  price_kes = excluded.price_kes,
  updated_at = now();

alter table public.plans enable row level security;
drop policy if exists plans_authenticated_read on public.plans;
create policy plans_authenticated_read on public.plans for select using (active = true or public.is_admin());
grant select on public.plans to authenticated;

create or replace function public.grant_trial_credit()
returns trigger
language plpgsql
security definer set search_path = public
as $$
begin
  if not exists (
    select 1 from public.credit_ledger
    where user_id = new.id and reason = 'free_trial_grant'
  ) then
    insert into public.credit_ledger (user_id, amount, reason, reference_id)
    values (new.id, 10, 'free_trial_grant', new.id::text);
  end if;
  return new;
end;
$$;

drop trigger if exists on_profile_created_trial on public.profiles;
create trigger on_profile_created_trial
  after insert on public.profiles
  for each row execute procedure public.grant_trial_credit();

insert into public.credit_ledger (user_id, amount, reason, reference_id)
select p.id, 10, 'free_trial_grant', p.id::text
from public.profiles p
where not exists (
  select 1 from public.credit_ledger c
  where c.user_id = p.id and c.reason = 'free_trial_grant'
);

create or replace function public.get_access_snapshot()
returns jsonb
language plpgsql
security definer set search_path = public
as $$
declare
  current_user_id uuid := auth.uid();
  profile_row record;
  subscription_row record;
  credit_balance integer;
begin
  if current_user_id is null then
    return jsonb_build_object('allowed', false, 'reason', 'not_authenticated');
  end if;

  select status, email_verified_at into profile_row
  from public.profiles where id = current_user_id;

  select plan, status, current_period_end into subscription_row
  from public.subscriptions
  where user_id = current_user_id
    and status = 'active'
    and (current_period_end is null or current_period_end > now())
  order by created_at desc limit 1;

  select coalesce(sum(amount), 0)::integer into credit_balance
  from public.credit_ledger where user_id = current_user_id;

  return jsonb_build_object(
    'allowed', coalesce(profile_row.status = 'active', false) and profile_row.email_verified_at is not null,
    'verified', profile_row.email_verified_at is not null,
    'status', coalesce(profile_row.status, 'missing'),
    'plan', coalesce(subscription_row.plan, 'free_trial'),
    'credits', greatest(credit_balance, 0),
    'current_period_end', subscription_row.current_period_end
  );
end;
$$;

create or replace function public.consume_ai_credit(
  p_event_type text,
  p_credits integer,
  p_metadata jsonb default '{}'::jsonb
)
returns jsonb
language plpgsql
security definer set search_path = public
as $$
declare
  current_user_id uuid := auth.uid();
  profile_row record;
  current_balance integer;
  active_plan text := 'free_trial';
begin
  if current_user_id is null then
    return jsonb_build_object('allowed', false, 'reason', 'not_authenticated');
  end if;
  if p_credits is null or p_credits < 1 or p_credits > 50 then
    return jsonb_build_object('allowed', false, 'reason', 'invalid_credit_cost');
  end if;

  perform pg_advisory_xact_lock(hashtextextended(current_user_id::text, 0));

  select status, email_verified_at into profile_row
  from public.profiles where id = current_user_id;
  if profile_row.status is distinct from 'active' then
    return jsonb_build_object('allowed', false, 'reason', 'account_inactive');
  end if;
  if profile_row.email_verified_at is null then
    return jsonb_build_object('allowed', false, 'reason', 'email_not_verified');
  end if;

  select plan into active_plan from public.subscriptions
  where user_id = current_user_id and status = 'active'
    and (current_period_end is null or current_period_end > now())
  order by created_at desc limit 1;

  select coalesce(sum(amount), 0)::integer into current_balance
  from public.credit_ledger where user_id = current_user_id;
  if current_balance < p_credits then
    return jsonb_build_object('allowed', false, 'reason', 'insufficient_credits', 'credits', greatest(current_balance, 0));
  end if;

  insert into public.credit_ledger (user_id, amount, reason)
  values (current_user_id, -p_credits, 'ai_usage');
  insert into public.usage_events (user_id, event_type, credits_used, metadata)
  values (current_user_id, p_event_type, p_credits, coalesce(p_metadata, '{}'::jsonb));

  return jsonb_build_object(
    'allowed', true,
    'plan', coalesce(active_plan, 'free_trial'),
    'credits', current_balance - p_credits
  );
end;
$$;

grant execute on function public.get_access_snapshot() to authenticated;
grant execute on function public.consume_ai_credit(text, integer, jsonb) to authenticated;
