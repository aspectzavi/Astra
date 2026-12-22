-- Grant authenticated users table access; RLS policies remain the security boundary.
grant select, insert, update, delete on public.profiles to authenticated;
grant select, insert, update, delete on public.subscriptions to authenticated;
grant select, insert, update, delete on public.credit_ledger to authenticated;
grant select, insert, update, delete on public.usage_events to authenticated;
grant select, insert on public.admin_audit_log to authenticated;
