-- Idempotency guard for Paystack webhook activation.
create unique index if not exists subscriptions_provider_reference_idx
  on public.subscriptions(provider, provider_reference)
  where provider_reference is not null;
