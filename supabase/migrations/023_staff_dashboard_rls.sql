-- Keep dashboard RLS aligned with the staff roles accepted by
-- supabase/functions/admin-dashboard. The Edge Function still enforces the
-- finer-grained permissions for sensitive writes.
create or replace function public.is_admin()
returns boolean
language sql
stable
security definer set search_path = public
as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid()
      and role in ('admin', 'owner', 'billing', 'support', 'analyst')
      and status = 'active'
  );
$$;
