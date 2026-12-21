alter table public.profiles add column if not exists referral_code text;

update public.profiles
set referral_code = 'ASTRA' || upper(substr(md5(id::text), 1, 8))
where referral_code is null;

create unique index if not exists profiles_referral_code_idx on public.profiles(referral_code);

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  insert into public.profiles (id, email, email_verified_at, referral_code)
  values (new.id, new.email, new.email_confirmed_at, 'ASTRA' || upper(substr(md5(new.id::text), 1, 8)))
  on conflict (id) do update set
    email = excluded.email,
    email_verified_at = excluded.email_verified_at,
    referral_code = coalesce(public.profiles.referral_code, excluded.referral_code),
    updated_at = now();
  return new;
end;
$$;

create table if not exists public.referrals (
  id uuid primary key default gen_random_uuid(),
  referrer_user_id uuid not null references public.profiles(id) on delete cascade,
  referred_user_id uuid not null references public.profiles(id) on delete cascade,
  referral_code text not null,
  referrer_credits integer not null default 50,
  referred_credits integer not null default 25,
  created_at timestamptz not null default now(),
  unique(referred_user_id)
);

alter table public.referrals enable row level security;
drop policy if exists referrals_self_read on public.referrals;
create policy referrals_self_read on public.referrals for select
  using (referrer_user_id = auth.uid() or referred_user_id = auth.uid() or public.is_admin());
grant select on public.referrals to authenticated;

create or replace function public.redeem_referral(p_code text)
returns jsonb language plpgsql security definer set search_path = public
as $$
declare
  current_user_id uuid := auth.uid();
  referrer_id uuid;
  inserted_id uuid;
begin
  if current_user_id is null then
    return jsonb_build_object('ok', false, 'reason', 'not_authenticated');
  end if;
  select id into referrer_id from public.profiles where upper(referral_code) = upper(trim(p_code));
  if referrer_id is null then
    return jsonb_build_object('ok', false, 'reason', 'invalid_code');
  end if;
  if referrer_id = current_user_id then
    return jsonb_build_object('ok', false, 'reason', 'self_referral');
  end if;
  insert into public.referrals(referrer_user_id, referred_user_id, referral_code)
  values (referrer_id, current_user_id, upper(trim(p_code)))
  on conflict (referred_user_id) do nothing returning id into inserted_id;
  if inserted_id is null then
    return jsonb_build_object('ok', false, 'reason', 'already_redeemed');
  end if;
  insert into public.credit_ledger(user_id, amount, reason, reference_id)
  values (referrer_id, 50, 'referral_reward', inserted_id::text),
         (current_user_id, 25, 'referral_welcome', inserted_id::text);
  return jsonb_build_object('ok', true, 'referrerCredits', 50, 'welcomeCredits', 25);
end;
$$;
grant execute on function public.redeem_referral(text) to authenticated;
