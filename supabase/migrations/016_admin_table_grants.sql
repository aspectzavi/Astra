-- Ensure the admin Edge Function can access the control-plane tables.
-- These grants do not bypass RLS for end users; the existing policies remain
-- the source of authorization for anon/authenticated requests.

grant usage on schema public to service_role, authenticated;

grant select on public.profiles to authenticated;

grant select, insert, update, delete on public.profiles to service_role;
grant select, insert, update, delete on public.system_settings to service_role;
grant select, insert, update, delete on public.subscriptions to service_role;
grant select, insert, update, delete on public.credit_ledger to service_role;
grant select, insert, update, delete on public.usage_events to service_role;
grant select, insert, update, delete on public.payment_transactions to service_role;
grant select, insert, update, delete on public.referrals to service_role;
grant select, insert, update, delete on public.user_presence to service_role;
grant select, insert, update, delete on public.ai_call_activity to service_role;
grant select, insert, update, delete on public.plans to service_role;
grant select, insert, update, delete on public.plan_change_history to service_role;
grant select, insert, update, delete on public.admin_audit_log to service_role;
grant select, insert, update, delete on public.admin_role_history to service_role;
grant select on public.user_credit_balances to service_role;
