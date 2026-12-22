-- Allow active admins to manage package configuration through the admin function.
drop policy if exists plans_admin_write on public.plans;
create policy plans_admin_write on public.plans for all
  using (public.is_admin()) with check (public.is_admin());
grant insert, update, delete on public.plans to authenticated;
