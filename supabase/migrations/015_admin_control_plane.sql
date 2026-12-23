-- Astra admin control-plane hardening.
-- Run after migrations 001-014 in the Supabase SQL editor.

-- Keep the legacy admin role working while introducing least-privilege staff roles.
alter table public.profiles drop constraint if exists profiles_role_check;
alter table public.profiles add constraint profiles_role_check
  check (role in ('user', 'admin', 'owner', 'billing', 'support', 'analyst'));
alter table public.profiles add column if not exists mfa_required boolean not null default false;

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer set search_path = public
as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid()
      and role in ('admin', 'owner')
      and status = 'active'
  );
$$;

-- A role change is itself a security event and must be reviewable.
create table if not exists public.admin_role_history (
  id uuid primary key default gen_random_uuid(),
  target_user_id uuid not null references public.profiles(id) on delete cascade,
  changed_by uuid not null references public.profiles(id),
  previous_role text not null,
  new_role text not null,
  previous_status text not null,
  new_status text not null,
  created_at timestamptz not null default now()
);

create table if not exists public.plan_change_history (
  id uuid primary key default gen_random_uuid(),
  plan_code text not null,
  changed_by uuid not null references public.profiles(id),
  previous_values jsonb not null default '{}'::jsonb,
  new_values jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);

alter table public.payment_transactions add column if not exists reconciliation_status text not null default 'unreviewed';
alter table public.payment_transactions add column if not exists reconciled_by uuid references public.profiles(id);
alter table public.payment_transactions add column if not exists reconciled_at timestamptz;
alter table public.payment_transactions add column if not exists reconciliation_note text;
alter table public.payment_transactions add column if not exists refund_requested_at timestamptz;
alter table public.payment_transactions add column if not exists refund_reason text;
alter table public.payment_transactions add column if not exists refunded_at timestamptz;

alter table public.ai_call_activity add column if not exists cost_usd numeric(12, 6) not null default 0;
create index if not exists ai_call_activity_user_started_idx on public.ai_call_activity(user_id, started_at desc);

alter table public.admin_role_history enable row level security;
alter table public.plan_change_history enable row level security;
create policy admin_role_history_read on public.admin_role_history for select using (public.is_admin());
create policy plan_change_history_read on public.plan_change_history for select using (public.is_admin());
create policy admin_role_history_insert on public.admin_role_history for insert with check (public.is_admin());
create policy plan_change_history_insert on public.plan_change_history for insert with check (public.is_admin());
grant select, insert on public.admin_role_history to authenticated;
grant select, insert on public.plan_change_history to authenticated;
grant update on public.payment_transactions to authenticated;

-- Audit records are append-only. Corrections must be represented by a new event.
create or replace function public.prevent_admin_audit_mutation()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  raise exception 'admin audit records are immutable';
end;
$$;
drop trigger if exists admin_audit_immutable on public.admin_audit_log;
create trigger admin_audit_immutable
  before update or delete on public.admin_audit_log
  for each row execute function public.prevent_admin_audit_mutation();

-- Only active staff can read these operational tables through RLS.
drop policy if exists payment_transactions_self_read on public.payment_transactions;
create policy payment_transactions_self_read on public.payment_transactions
  for select using (user_id = auth.uid() or public.is_admin());
drop policy if exists payment_transactions_admin_update on public.payment_transactions;
create policy payment_transactions_admin_update on public.payment_transactions
  for update using (public.is_admin()) with check (public.is_admin());
