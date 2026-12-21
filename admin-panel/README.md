# Astra Admin Panel

This is a separate static admin dashboard for user counts, verification status, plans, credits, account status, and usage events.

## Setup

1. Run `supabase/migrations/001_admin_billing_and_usage.sql` in the Supabase SQL Editor.
2. Deploy `supabase/functions/admin-dashboard/index.ts` as the `admin-dashboard` Edge Function.
3. Confirm the publishable key in `app.js` matches the project. Never put a secret/service-role key in this folder.
4. Promote the first administrator from the Supabase SQL Editor:

   ```sql
   update public.profiles set role = 'admin' where email = 'your-admin-email@example.com';
   ```

5. Push the repository to GitHub. The `Deploy Astra Admin Panel` workflow publishes this folder automatically through GitHub Pages.
6. In the repository, open **Settings → Pages** and confirm **Source: GitHub Actions** if GitHub asks for a source.
7. Your panel URL will be:

   `https://aspectzavi.github.io/Astra/`

   The first deployment can take a few minutes. The browser never receives the Supabase service-role key.

The Edge Function validates the signed-in user and checks `profiles.role` server-side before returning data or applying actions. The browser never receives the Supabase service-role key.
