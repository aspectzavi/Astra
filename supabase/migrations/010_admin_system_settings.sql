create table if not exists public.system_settings (
  key text primary key,
  value jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now(),
  updated_by uuid references public.profiles(id)
);
alter table public.system_settings enable row level security;
drop policy if exists system_settings_admin_read on public.system_settings;
create policy system_settings_admin_read on public.system_settings for select using (public.is_admin());
drop policy if exists system_settings_admin_write on public.system_settings;
create policy system_settings_admin_write on public.system_settings for all using (public.is_admin()) with check (public.is_admin());
grant select, insert, update, delete on public.system_settings to authenticated;
insert into public.system_settings (key, value) values
  ('free_trial_credits', '{"value":10}'::jsonb), ('referral_referrer_credits', '{"value":50}'::jsonb),
  ('referral_welcome_credits', '{"value":25}'::jsonb), ('default_ai_credit_cost', '{"value":1}'::jsonb),
  ('maintenance_mode', '{"value":false}'::jsonb), ('maintenance_message', '{"value":"Astra is undergoing a short maintenance update."}'::jsonb)
on conflict (key) do nothing;
