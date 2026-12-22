# Astra operations guide

Use this guide when configuring, rotating, deploying, or troubleshooting Astra. Never store real secret values in this file, source code, GitHub, screenshots, or chat.

## Project details

```text
GitHub repository: aspectzavi/Astra
Supabase project: xsjdoveqifhnwgzjbumo
Supabase URL: https://xsjdoveqifhnwgzjbumo.supabase.co
Admin panel: https://aspectzavi.github.io/Astra/admin-panel/
```

## Public Supabase configuration

These identify the project and may be used by the app. They are not server secrets.

```properties
NEXT_PUBLIC_SUPABASE_URL=https://xsjdoveqifhnwgzjbumo.supabase.co
NEXT_PUBLIC_SUPABASE_PUBLISHABLE_KEY=your_supabase_publishable_key
```

For Android, use uncommitted `local.properties`:

```properties
supabase.url=https://xsjdoveqifhnwgzjbumo.supabase.co
supabase.key=your_supabase_publishable_key
```

Get the URL and publishable/anon key from Supabase Dashboard → Project Settings → API. Never put the service-role key in the APK.

## Supabase Edge Function secrets

Run from the Astra project directory:

```powershell
npx supabase link --project-ref xsjdoveqifhnwgzjbumo
npx supabase secrets set `
  PAYSTACK_SECRET_KEY="your_paystack_secret_key" `
  PAYSTACK_MOBILE_MONEY_PROVIDER="mpesa" `
  NVIDIA_API_KEY="your_nvidia_api_key" `
  NVIDIA_MODEL="nvidia/nemotron-3.5-bolt-e4b"
```

Change one secret later:

```powershell
npx supabase secrets set NVIDIA_MODEL="new-model-id"
npx supabase secrets list
```

`NVIDIA_MODEL` controls the production LLM used by `astra-ai`. If absent, the function uses its fallback model. After changing a secret, redeploy the affected function:

```powershell
npx supabase functions deploy astra-ai --no-verify-jwt
npx supabase functions deploy paystack-mpesa-charge --no-verify-jwt
npx supabase functions deploy paystack-webhook --no-verify-jwt
```

## Edge Functions

```powershell
npx supabase functions deploy astra-ai --no-verify-jwt
npx supabase functions deploy admin-dashboard --no-verify-jwt
npx supabase functions deploy paystack-mpesa-charge --no-verify-jwt
npx supabase functions deploy paystack-payment-status --no-verify-jwt
npx supabase functions deploy paystack-webhook --no-verify-jwt
npx supabase functions deploy referrals --no-verify-jwt
```

## Database migrations

Apply new migrations to the linked production project:

```powershell
npx supabase db push --remote --yes
```

Never edit an already-applied migration. Add a new numbered migration for every database change. Recent migrations include `008` admin access, `009` packages, `010` settings, `011` settings enforcement, and `012` live monitoring.

## Paystack

Webhook URL:

```text
https://xsjdoveqifhnwgzjbumo.supabase.co/functions/v1/paystack-webhook
```

Keep the Paystack secret only in `PAYSTACK_SECRET_KEY`. Enable the required Paystack events and test with a small amount before live customer payments. Never use a Paystack secret as a Supabase `apikey` or bearer token.

## GitHub Actions signing secrets

In GitHub: Repository → Settings → Secrets and variables → Actions, create exactly:

```text
ASTRA_KEYSTORE_BASE64
ASTRA_KEYSTORE_PASSWORD
ASTRA_KEY_ALIAS
ASTRA_KEY_PASSWORD
```

Values:

- `ASTRA_KEYSTORE_BASE64`: Base64 contents of the existing upload keystore.
- `ASTRA_KEYSTORE_PASSWORD`: the keystore password.
- `ASTRA_KEY_ALIAS`: normally `astra` if that was used when creating the key.
- `ASTRA_KEY_PASSWORD`: the alias password.

Create the Base64 value without changing the keystore:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$env:USERPROFILE\astra-upload.jks"))
```

Check the alias:

```powershell
keytool -list -v -keystore "$env:USERPROFILE\astra-upload.jks"
```

Use the same keystore, alias, and passwords for every release. Do not run `keytool -genkeypair` again for upgrades; a different signing key can prevent existing installations from accepting updates.

## Android releases

Before every release:

- Increase `versionCode` by at least 1.
- Update the user-facing `versionName`.
- Keep the existing signing keystore.

Test and build:

```powershell
.\gradlew.bat :app:compileDebugKotlin
.\gradlew.bat :app:assembleRelease
```

Commit and tag:

```powershell
git add .
git commit -m "Release Astra 1.0.1"
git push origin main
git tag v1.0.1
git push origin v1.0.1
```

Confirm the GitHub release workflow is green and the signed APK is attached before publishing the update manifest.

## Update manifest

Update the website manifest after a successful release. `latestVersionCode` must equal Android's `versionCode`:

```json
{
  "latestVersionCode": 101,
  "latestVersionName": "1.0.1",
  "apkUrl": "https://github.com/aspectzavi/Astra/releases/download/v1.0.1/astra-release.apk",
  "releasePageUrl": "https://github.com/aspectzavi/Astra/releases/tag/v1.0.1",
  "mandatory": false,
  "minSupportedVersionCode": 0,
  "notes": "Describe the important changes here."
}
```

## Admin settings

The dashboard Settings page controls free trial credits, referral rewards, default AI credit cost, maintenance mode, and the maintenance message. Existing balances are not rewritten; new values apply to future grants, referrals, and access checks.

## Secret rotation

If a secret may have leaked:

1. Revoke or rotate it at the provider immediately.
2. Set the replacement in Supabase or GitHub Actions.
3. Redeploy the affected function or rerun the release workflow.
4. Test the affected flow with a controlled request.
5. Search Git history and remove the exposed value from tracked files; rotation is still required because old history may remain accessible.

## Health checks

```powershell
npx supabase projects list
npx supabase functions list
git status --short
gh run list --limit 10
```

For the admin panel, confirm GitHub Pages is green and open `https://aspectzavi.github.io/Astra/admin-panel/`. For payments, verify the function response, Supabase logs, Paystack transaction status, webhook delivery, and the user's credit ledger entry.

