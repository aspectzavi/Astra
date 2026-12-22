-- Astra account, access, billing, credits, and usage foundation.
-- Run this in Supabase SQL Editor before deploying the admin function.

create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  email text,
  email_verified_at timestamptz,
  role text not null default 'user' check (role in ('user', 'admin')),
  status text not null default 'active' check (status in ('active', 'suspended')),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
alter table public.profiles add column if not exists email_verified_at timestamptz;

create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer set search_path = public
as $$
begin
  insert into public.profiles (id, email, email_verified_at)
  values (new.id, new.email, new.email_confirmed_at)
  on conflict (id) do update set
    email = excluded.email,
    email_verified_at = excluded.email_verified_at,
    updated_at = now();
  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert or update of email, email_confirmed_at on auth.users
  for each row execute procedure public.handle_new_user();

insert into public.profiles (id, email, email_verified_at)
select id, email, email_confirmed_at from auth.users
on conflict (id) do update set
  email = excluded.email,
  email_verified_at = excluded.email_verified_at,
  updated_at = now();

create table if not exists public.subscriptions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  provider text not null,
  provider_reference text,
  plan text not null default 'free',
  status text not null default 'active' check (status in ('active', 'past_due', 'cancelled', 'expired')),
  current_period_end timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create unique index if not exists subscriptions_active_user_idx
  on public.subscriptions(user_id) where status = 'active';

create table if not exists public.credit_ledger (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  amount integer not null check (amount <> 0),
  reason text not null,
  reference_id text,
  created_at timestamptz not null default now()
);

create table if not exists public.usage_events (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  event_type text not null,
  credits_used integer not null default 0 check (credits_used >= 0),
  metadata jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create table if not exists public.admin_audit_log (
  id uuid primary key default gen_random_uuid(),
  admin_user_id uuid not null references public.profiles(id),
  target_user_id uuid references public.profiles(id),
  action text not null,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

create or replace view public.user_credit_balances
with (security_invoker = true)
as
select p.id as user_id,
       p.email,
       coalesce(sum(cl.amount), 0)::integer as credits
from public.profiles p
left join public.credit_ledger cl on cl.user_id = p.id
group by p.id, p.email;

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer set search_path = public
as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid() and role = 'admin' and status = 'active'
  );
$$;

alter table public.profiles enable row level security;
alter table public.subscriptions enable row level security;
alter table public.credit_ledger enable row level security;
alter table public.usage_events enable row level security;
alter table public.admin_audit_log enable row level security;

drop policy if exists profiles_self_read on public.profiles;
create policy profiles_self_read on public.profiles for select using (id = auth.uid() or public.is_admin());
drop policy if exists profiles_admin_write on public.profiles;
create policy profiles_admin_write on public.profiles for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists subscriptions_self_read on public.subscriptions;
create policy subscriptions_self_read on public.subscriptions for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists subscriptions_admin_write on public.subscriptions;
create policy subscriptions_admin_write on public.subscriptions for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists credits_self_read on public.credit_ledger;
create policy credits_self_read on public.credit_ledger for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists credits_admin_write on public.credit_ledger;
create policy credits_admin_write on public.credit_ledger for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists usage_self_read on public.usage_events;
create policy usage_self_read on public.usage_events for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists usage_admin_write on public.usage_events;
create policy usage_admin_write on public.usage_events for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists audit_admin_read on public.admin_audit_log;
create policy audit_admin_read on public.admin_audit_log for select using (public.is_admin());
drop policy if exists audit_admin_write on public.admin_audit_log;
create policy audit_admin_write on public.admin_audit_log for insert with check (public.is_admin());

grant select on public.user_credit_balances to authenticated;
-- Required for the admin Edge Function when it uses the authenticated session
-- with RLS policies. Policies still control which rows admins can access.
grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.subscriptions to authenticated;
grant select, insert, update, delete on public.credit_ledger to authenticated;
grant select, insert, update, delete on public.usage_events to authenticated;
grant select, insert on public.admin_audit_log to authenticated;
