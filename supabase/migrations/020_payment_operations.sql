-- Payment operations: preserve the complete M-Pesa prompt and access lifecycle.
alter table public.payment_transactions add column if not exists initiated_at timestamptz;
alter table public.payment_transactions add column if not exists prompt_sent_at timestamptz;
alter table public.payment_transactions add column if not exists resolved_at timestamptz;
alter table public.payment_transactions add column if not exists customer_email text;
alter table public.payment_transactions add column if not exists customer_name text;
alter table public.payment_transactions add column if not exists customer_phone text;
alter table public.payment_transactions add column if not exists gateway_code text;
alter table public.payment_transactions add column if not exists prompt_status text;
alter table public.payment_transactions add column if not exists credits_granted integer not null default 0;
alter table public.payment_transactions add column if not exists access_granted_at timestamptz;
alter table public.payment_transactions add column if not exists access_revoked_at timestamptz;

update public.payment_transactions set initiated_at = coalesce(initiated_at, created_at) where initiated_at is null;
create index if not exists payment_transactions_status_created_idx on public.payment_transactions(status, created_at desc);
create index if not exists payment_transactions_prompt_status_idx on public.payment_transactions(prompt_status, created_at desc);

comment on column public.payment_transactions.customer_phone is 'Normalized phone supplied to Paystack; never expose in public analytics.';
comment on column public.payment_transactions.gateway_code is 'Provider error or response code, safe for operations diagnostics.';
