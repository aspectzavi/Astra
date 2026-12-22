-- Student-facing profile fields used by the Profile & account screen.
alter table public.profiles add column if not exists first_name text;
alter table public.profiles add column if not exists last_name text;
alter table public.profiles add column if not exists phone text;
alter table public.profiles add column if not exists school text;
alter table public.profiles add column if not exists study_level text;

update public.profiles p
set first_name = coalesce(p.first_name, u.raw_user_meta_data->>'first_name'),
    last_name = coalesce(p.last_name, u.raw_user_meta_data->>'last_name'),
    phone = coalesce(p.phone, u.raw_user_meta_data->>'phone')
from auth.users u
where u.id = p.id;

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  insert into public.profiles (id, email, email_verified_at, referral_code, first_name, last_name, phone)
  values (new.id, new.email, new.email_confirmed_at, 'ASTRA' || upper(substr(md5(new.id::text), 1, 8)), new.raw_user_meta_data->>'first_name', new.raw_user_meta_data->>'last_name', new.raw_user_meta_data->>'phone')
  on conflict (id) do update set
    email = excluded.email,
    email_verified_at = excluded.email_verified_at,
    referral_code = coalesce(public.profiles.referral_code, excluded.referral_code),
    first_name = coalesce(public.profiles.first_name, excluded.first_name),
    last_name = coalesce(public.profiles.last_name, excluded.last_name),
    phone = coalesce(public.profiles.phone, excluded.phone),
    updated_at = now();
  return new;
end;
$$;

drop policy if exists profiles_self_update on public.profiles;
create policy profiles_self_update on public.profiles for update using (id = auth.uid()) with check (id = auth.uid());
