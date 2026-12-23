# Astra Admin Panel

This is a separate static admin dashboard for user counts, verification status, plans, credits, account status, and usage events.

## Setup

1. Run all migrations in order, including `supabase/migrations/015_admin_control_plane.sql`, in the Supabase SQL Editor or with `npx supabase db push --remote`.
2. Deploy `supabase/functions/admin-dashboard/index.ts` as the `admin-dashboard` Edge Function.
3. Confirm the publishable key in `app.js` matches the project. Never put a secret/service-role key in this folder.
4. Verify and promote the first administrator from the Supabase SQL Editor. First run this check, replacing the email:

   ```sql
   select u.id as auth_user_id, u.email, u.email_confirmed_at,
          p.id as profile_id, p.role, p.status
   from auth.users u
   left join public.profiles p on p.id = u.id
   where lower(u.email) = lower('your-admin-email@example.com');
   ```

   The `auth_user_id` and `profile_id` must be identical, the email confirmation must be non-null, and the role/status must be a staff role (`owner`, `admin`, `billing`, `support`, or `analyst`) and `active`. If the profile exists with the correct ID, promote the first owner with:

   ```sql
   update public.profiles p
   set role = 'owner', status = 'active', updated_at = now()
   from auth.users u
   where p.id = u.id and lower(u.email) = lower('your-admin-email@example.com');
   ```

   If the check returns no `profile_id`, repair the profile link with:

   ```sql
   insert into public.profiles (id, email, email_verified_at, role, status)
   select id, email, email_confirmed_at, 'owner', 'active'
   from auth.users
   where lower(email) = lower('your-admin-email@example.com')
   on conflict (id) do update set
     role = 'owner', status = 'active', email = excluded.email,
     email_verified_at = excluded.email_verified_at, updated_at = now();
   ```

5. Push the repository to GitHub. The `Deploy Astra Admin Panel` workflow publishes this folder automatically through GitHub Pages.
6. In the repository, open **Settings → Pages** and confirm **Source: GitHub Actions** if GitHub asks for a source.
7. Your panel URL will be:

   `https://aspectzavi.github.io/Astra/`

   The first deployment can take a few minutes. The browser never receives the Supabase service-role key.

The Edge Function validates the signed-in user and checks `profiles.role` server-side before returning data or applying actions. The browser never receives the Supabase service-role key.

## Staff roles

- `owner`: full control, including staff access and MFA policy.
- `admin`: legacy full-access role; migrate it to `owner` when practical.
- `billing`: payments, reconciliation, packages, and credit operations when granted.
- `support`: customer account support operations when granted.
- `analyst`: dashboard and reporting access only.

Sensitive staff changes require a reason and are recorded in the append-only audit log. The team editor can mark an account as MFA-required; enroll that user in Supabase Auth MFA before enabling the requirement, otherwise the Edge Function will correctly block dashboard access.
