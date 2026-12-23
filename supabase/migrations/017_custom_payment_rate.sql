-- Align package value and add the server-authoritative custom payment rate.
update public.plans set credits = 400, updated_at = now() where code = 'student';
update public.plans set credits = 1500, updated_at = now() where code = 'standard';
update public.plans set credits = 3500, updated_at = now() where code = 'premium';

insert into public.system_settings (key, value)
values ('custom_credits_per_kes', '{"value":1.5}'::jsonb)
on conflict (key) do nothing;
