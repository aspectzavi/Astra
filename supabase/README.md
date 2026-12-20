# Supabase

This directory holds the local configuration for your Supabase project, along with the migrations, functions, and seed data you add over time. Commit it to version control, but leave out local CLI state such as `.temp/` and any file with secrets, like `functions/.env`.

Run `supabase --help` to see what the CLI can do, or read the [local development guide](https://supabase.com/docs/guides/local-development).

[Supabase](https://supabase.com) is an open source Postgres development platform.
# Astra Supabase backend

## Managed AI access setup

The Android app now calls the `astra-ai` Edge Function instead of calling NVIDIA directly. Apply the migrations and deploy the function from the project root:

```powershell
npx supabase db push --remote
npx supabase secrets set NVIDIA_API_KEY=your_private_nvidia_key NVIDIA_MODEL=nvidia/nemotron-3.5-bolt-e4b
npx supabase functions deploy astra-ai --no-verify-jwt
```

Never put `NVIDIA_API_KEY` in the Android app, `local.properties`, GitHub source, or the website.

The `002_managed_access_and_ai.sql` migration creates the package catalogue, grants the free trial, exposes the access snapshot, and atomically deducts credits for AI requests. Payment verification should add credits/subscriptions only from the server-side Paystack webhook/function.

## Package catalogue

The initial plans are stored in `public.plans`:

- `free_trial`: 10 credits
- `student`: 100 credits / 30 days
- `standard`: 500 credits / 30 days
- `premium`: 1,500 credits / 90 days

Adjust prices and credits in the database rather than shipping them in the APK.
