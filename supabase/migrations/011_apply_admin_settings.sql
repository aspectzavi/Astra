-- Make admin-controlled values effective in the product database functions.
create or replace function public.grant_trial_credit()
returns trigger language plpgsql security definer set search_path = public
as $$
declare trial_credits integer := coalesce((select (value->>'value')::integer from public.system_settings where key = 'free_trial_credits'), 10);
begin
  if not exists (select 1 from public.credit_ledger where user_id = new.id and reason = 'free_trial_grant') then
    insert into public.credit_ledger (user_id, amount, reason, reference_id) values (new.id, greatest(trial_credits, 0), 'free_trial_grant', new.id::text);
  end if;
  return new;
end;
$$;

create or replace function public.get_access_snapshot()
returns jsonb language plpgsql security definer set search_path = public
as $$
declare current_user_id uuid := auth.uid(); profile_row record; subscription_row record; credit_balance integer; maintenance boolean; maintenance_message text;
begin
  if current_user_id is null then return jsonb_build_object('allowed', false, 'reason', 'not_authenticated'); end if;
  select status, email_verified_at into profile_row from public.profiles where id = current_user_id;
  select plan, status, current_period_end into subscription_row from public.subscriptions where user_id = current_user_id and status = 'active' and (current_period_end is null or current_period_end > now()) order by created_at desc limit 1;
  select coalesce(sum(amount), 0)::integer into credit_balance from public.credit_ledger where user_id = current_user_id;
  maintenance := coalesce((select (value->>'value')::boolean from public.system_settings where key = 'maintenance_mode'), false);
  maintenance_message := coalesce((select value->>'value' from public.system_settings where key = 'maintenance_message'), 'Astra is undergoing maintenance.');
  return jsonb_build_object('allowed', coalesce(profile_row.status = 'active', false) and profile_row.email_verified_at is not null and (not maintenance or public.is_admin()), 'verified', profile_row.email_verified_at is not null, 'status', coalesce(profile_row.status, 'missing'), 'plan', coalesce(subscription_row.plan, 'free_trial'), 'credits', greatest(credit_balance, 0), 'current_period_end', subscription_row.current_period_end, 'maintenanceMode', maintenance, 'maintenanceMessage', maintenance_message);
end;
$$;

create or replace function public.consume_ai_credit(
  p_event_type text,
  p_credits integer default null,
  p_metadata jsonb default '{}'::jsonb
)
returns jsonb language plpgsql security definer set search_path = public
as $$
declare
  current_user_id uuid := auth.uid();
  profile_row record;
  current_balance integer;
  active_plan text := 'free_trial';
  requested_credits integer := coalesce(p_credits, (select (value->>'value')::integer from public.system_settings where key = 'default_ai_credit_cost'), 1);
begin
  if current_user_id is null then
    return jsonb_build_object('allowed', false, 'reason', 'not_authenticated');
  end if;
  if requested_credits < 1 or requested_credits > 50 then
    return jsonb_build_object('allowed', false, 'reason', 'invalid_credit_cost');
  end if;
  perform pg_advisory_xact_lock(hashtextextended(current_user_id::text, 0));
  select status, email_verified_at into profile_row from public.profiles where id = current_user_id;
  if profile_row.status is distinct from 'active' then
    return jsonb_build_object('allowed', false, 'reason', 'account_inactive');
  end if;
  if profile_row.email_verified_at is null then
    return jsonb_build_object('allowed', false, 'reason', 'email_not_verified');
  end if;
  select plan into active_plan from public.subscriptions
  where user_id = current_user_id and status = 'active'
    and (current_period_end is null or current_period_end > now())
  order by created_at desc limit 1;
  select coalesce(sum(amount), 0)::integer into current_balance
  from public.credit_ledger where user_id = current_user_id;
  if current_balance < requested_credits then
    return jsonb_build_object('allowed', false, 'reason', 'insufficient_credits', 'credits', greatest(current_balance, 0));
  end if;
  insert into public.credit_ledger (user_id, amount, reason)
  values (current_user_id, -requested_credits, 'ai_usage');
  insert into public.usage_events (user_id, event_type, credits_used, metadata)
  values (current_user_id, p_event_type, requested_credits, coalesce(p_metadata, '{}'::jsonb));
  return jsonb_build_object('allowed', true, 'plan', coalesce(active_plan, 'free_trial'), 'credits', current_balance - requested_credits);
end;
$$;

grant execute on function public.consume_ai_credit(text, integer, jsonb) to authenticated;

create or replace function public.redeem_referral(p_code text)
returns jsonb language plpgsql security definer set search_path = public
as $$
declare current_user_id uuid := auth.uid(); referrer_id uuid; inserted_id uuid; referrer_reward integer := coalesce((select (value->>'value')::integer from public.system_settings where key = 'referral_referrer_credits'), 50); welcome_reward integer := coalesce((select (value->>'value')::integer from public.system_settings where key = 'referral_welcome_credits'), 25);
begin
  if current_user_id is null then return jsonb_build_object('ok', false, 'reason', 'not_authenticated'); end if;
  select id into referrer_id from public.profiles where upper(referral_code) = upper(trim(p_code));
  if referrer_id is null then return jsonb_build_object('ok', false, 'reason', 'invalid_code'); end if;
  if referrer_id = current_user_id then return jsonb_build_object('ok', false, 'reason', 'self_referral'); end if;
  insert into public.referrals(referrer_user_id, referred_user_id, referral_code, referrer_credits, referred_credits) values (referrer_id, current_user_id, upper(trim(p_code)), greatest(referrer_reward, 0), greatest(welcome_reward, 0)) on conflict (referred_user_id) do nothing returning id into inserted_id;
  if inserted_id is null then return jsonb_build_object('ok', false, 'reason', 'already_redeemed'); end if;
  insert into public.credit_ledger(user_id, amount, reason, reference_id) values (referrer_id, greatest(referrer_reward, 0), 'referral_reward', inserted_id::text), (current_user_id, greatest(welcome_reward, 0), 'referral_welcome', inserted_id::text);
  return jsonb_build_object('ok', true, 'referrerCredits', greatest(referrer_reward, 0), 'welcomeCredits', greatest(welcome_reward, 0));
end;
$$;
