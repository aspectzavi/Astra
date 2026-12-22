-- Keep sensitive staff access separate from ordinary customer management.
alter table public.profiles add column if not exists permissions jsonb not null default '{"view_dashboard":true,"manage_users":false,"manage_billing":false,"manage_packages":false,"manage_settings":false,"manage_team":false}'::jsonb;

update public.profiles
set permissions = case when role = 'admin' then
  '{"view_dashboard":true,"manage_users":true,"manage_billing":true,"manage_packages":true,"manage_settings":true,"manage_team":true}'::jsonb
  else permissions end;

grant select, update on public.profiles to authenticated;
