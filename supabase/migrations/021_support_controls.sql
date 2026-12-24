-- Controlled customer-support tooling for the admin dashboard.
alter table public.profiles
  add column if not exists support_tags text[] not null default '{}',
  add column if not exists ai_disabled_until timestamptz,
  add column if not exists anonymized_at timestamptz;

alter table public.credit_ledger add column if not exists expires_at timestamptz;

create table if not exists public.user_sessions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  session_key text not null,
  platform text not null default 'android',
  app_version text,
  last_seen_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  revoked_at timestamptz,
  unique(user_id, session_key)
);
create index if not exists user_sessions_user_seen_idx on public.user_sessions(user_id, last_seen_at desc);
alter table public.user_sessions enable row level security;
drop policy if exists user_sessions_self on public.user_sessions;
create policy user_sessions_self on public.user_sessions for select using (user_id = auth.uid() or public.is_admin());
grant select, insert, update on public.user_sessions to authenticated;
grant all on public.user_sessions to service_role;

create or replace function public.record_user_session(p_session_key text, p_app_version text default null, p_platform text default 'android')
returns jsonb language plpgsql security definer set search_path = public
as $$
begin
  if auth.uid() is null or nullif(trim(p_session_key), '') is null then return jsonb_build_object('ok', false); end if;
  if exists (select 1 from public.user_sessions where user_id = auth.uid() and session_key = left(trim(p_session_key), 120) and revoked_at is not null) then
    return jsonb_build_object('ok', false, 'revoked', true);
  end if;
  insert into public.user_sessions(user_id, session_key, app_version, platform, last_seen_at, revoked_at)
  values (auth.uid(), left(trim(p_session_key), 120), left(nullif(trim(p_app_version), ''), 32), left(coalesce(nullif(trim(p_platform), ''), 'android'), 24), now(), null)
  on conflict (user_id, session_key) do update set app_version = excluded.app_version, platform = excluded.platform, last_seen_at = excluded.last_seen_at;
  return jsonb_build_object('ok', true, 'revoked', false);
end;
$$;
grant execute on function public.record_user_session(text, text, text) to authenticated;

create table if not exists public.support_notes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  author_id uuid not null references public.profiles(id),
  body text not null check (char_length(body) between 1 and 4000),
  created_at timestamptz not null default now()
);

create table if not exists public.support_requests (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  requested_by uuid not null references public.profiles(id),
  request_type text not null check (request_type in ('merge', 'impersonation')),
  target_user_id uuid references public.profiles(id),
  reason text not null check (char_length(reason) between 1 and 1000),
  status text not null default 'requested' check (status in ('requested', 'approved', 'rejected', 'expired')),
  approved_by uuid references public.profiles(id),
  created_at timestamptz not null default now(),
  resolved_at timestamptz
);

create index if not exists support_notes_user_idx on public.support_notes(user_id, created_at desc);
create index if not exists support_requests_user_idx on public.support_requests(user_id, created_at desc);
alter table public.support_notes enable row level security;
alter table public.support_requests enable row level security;
drop policy if exists support_notes_admin on public.support_notes;
create policy support_notes_admin on public.support_notes for all using (public.is_admin()) with check (public.is_admin());
drop policy if exists support_requests_admin on public.support_requests;
create policy support_requests_admin on public.support_requests for all using (public.is_admin()) with check (public.is_admin());
grant select, insert, update, delete on public.support_notes, public.support_requests to service_role;

create or replace view public.user_credit_balances
with (security_invoker = true)
as
select p.id as user_id,
       p.email,
       greatest(coalesce(sum(cl.amount) filter (where cl.expires_at is null or cl.expires_at > now()), 0), 0)::integer as credits
from public.profiles p
left join public.credit_ledger cl on cl.user_id = p.id
group by p.id, p.email;

create or replace function public.get_access_snapshot()
returns jsonb language plpgsql security definer set search_path = public
as $$
declare current_user_id uuid := auth.uid(); profile_row record; subscription_row record; credit_balance integer; maintenance boolean; maintenance_message text;
begin
  if current_user_id is null then return jsonb_build_object('allowed', false, 'reason', 'not_authenticated'); end if;
  select status, email_verified_at, ai_disabled_until into profile_row from public.profiles where id = current_user_id;
  select plan, status, current_period_end into subscription_row from public.subscriptions where user_id = current_user_id and status = 'active' and (current_period_end is null or current_period_end > now()) order by created_at desc limit 1;
  select coalesce(sum(amount) filter (where expires_at is null or expires_at > now()), 0)::integer into credit_balance from public.credit_ledger where user_id = current_user_id;
  maintenance := coalesce((select (value->>'value')::boolean from public.system_settings where key = 'maintenance_mode'), false);
  maintenance_message := coalesce((select value->>'value' from public.system_settings where key = 'maintenance_message'), 'Astra is undergoing maintenance.');
  return jsonb_build_object('allowed', coalesce(profile_row.status = 'active', false) and profile_row.email_verified_at is not null and (profile_row.ai_disabled_until is null or profile_row.ai_disabled_until <= now()) and (not maintenance or public.is_admin()), 'verified', profile_row.email_verified_at is not null, 'status', coalesce(profile_row.status, 'missing'), 'plan', coalesce(subscription_row.plan, 'free_trial'), 'credits', greatest(credit_balance, 0), 'current_period_end', subscription_row.current_period_end, 'maintenanceMode', maintenance, 'maintenanceMessage', maintenance_message, 'aiDisabledUntil', profile_row.ai_disabled_until);
end;
$$;

create or replace function public.consume_ai_credit(p_event_type text, p_credits integer default null, p_metadata jsonb default '{}'::jsonb)
returns jsonb language plpgsql security definer set search_path = public
as $$
declare current_user_id uuid := auth.uid(); profile_row record; current_balance integer; active_plan text := 'free_trial'; requested_credits integer := coalesce(p_credits, (select (value->>'value')::integer from public.system_settings where key = 'default_ai_credit_cost'), 1);
begin
  if current_user_id is null then return jsonb_build_object('allowed', false, 'reason', 'not_authenticated'); end if;
  if requested_credits < 1 or requested_credits > 50 then return jsonb_build_object('allowed', false, 'reason', 'invalid_credit_cost'); end if;
  perform pg_advisory_xact_lock(hashtextextended(current_user_id::text, 0));
  select status, email_verified_at, ai_disabled_until into profile_row from public.profiles where id = current_user_id;
  if profile_row.status is distinct from 'active' then return jsonb_build_object('allowed', false, 'reason', 'account_inactive'); end if;
  if profile_row.email_verified_at is null then return jsonb_build_object('allowed', false, 'reason', 'email_not_verified'); end if;
  if profile_row.ai_disabled_until is not null and profile_row.ai_disabled_until > now() then return jsonb_build_object('allowed', false, 'reason', 'ai_disabled', 'until', profile_row.ai_disabled_until); end if;
  select plan into active_plan from public.subscriptions where user_id = current_user_id and status = 'active' and (current_period_end is null or current_period_end > now()) order by created_at desc limit 1;
  select coalesce(sum(amount) filter (where expires_at is null or expires_at > now()), 0)::integer into current_balance from public.credit_ledger where user_id = current_user_id;
  if current_balance < requested_credits then return jsonb_build_object('allowed', false, 'reason', 'insufficient_credits', 'credits', greatest(current_balance, 0)); end if;
  insert into public.credit_ledger (user_id, amount, reason) values (current_user_id, -requested_credits, 'ai_usage');
  insert into public.usage_events (user_id, event_type, credits_used, metadata) values (current_user_id, p_event_type, requested_credits, coalesce(p_metadata, '{}'::jsonb));
  return jsonb_build_object('allowed', true, 'plan', coalesce(active_plan, 'free_trial'), 'credits', current_balance - requested_credits);
end;
$$;
grant execute on function public.consume_ai_credit(text, integer, jsonb) to authenticated;
