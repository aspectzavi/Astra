-- The admin dashboard reads product events through an authenticated bearer
-- token when no service-role key is available. Make that access explicit.
grant usage on schema public to authenticated;
grant select on public.app_events to authenticated;

drop policy if exists app_events_admin_read on public.app_events;
create policy app_events_admin_read on public.app_events
  for select using (public.is_admin());
