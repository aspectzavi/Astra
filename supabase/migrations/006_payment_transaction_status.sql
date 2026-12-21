-- Track the complete payment lifecycle independently from subscriptions.
create table if not exists public.payment_transactions (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  provider text not null default 'paystack',
  provider_reference text not null,
  plan_code text not null,
  amount_kes integer not null check (amount_kes > 0),
  status text not null default 'pending' check (status in ('pending', 'success', 'failed', 'cancelled')),
  provider_message text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  unique(provider, provider_reference)
);

alter table public.payment_transactions enable row level security;
drop policy if exists payment_transactions_self_read on public.payment_transactions;
create policy payment_transactions_self_read on public.payment_transactions
  for select using (user_id = auth.uid() or public.is_admin());
grant select on public.payment_transactions to authenticated;

create index if not exists payment_transactions_user_created_idx
  on public.payment_transactions(user_id, created_at desc);
