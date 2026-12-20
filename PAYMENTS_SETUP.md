# Paystack payments setup

The Android app calls the Supabase Edge Function `paystack-mpesa-charge`; the Paystack secret never goes into the APK.

1. Confirm that Kenya mobile-money/M-Pesa charging is enabled for the Paystack account and confirm the provider value expected by that account.
2. Set the secrets in Supabase:

```text
supabase secrets set PAYSTACK_SECRET_KEY=sk_live_... PAYSTACK_MOBILE_MONEY_PROVIDER=mpesa
supabase functions deploy paystack-mpesa-charge
```

3. Deploy both payment functions and configure this Paystack webhook URL:

```text
npx supabase functions deploy paystack-mpesa-charge --no-verify-jwt
npx supabase functions deploy paystack-webhook --no-verify-jwt
https://xsjdoveqifhnwgzjbumo.supabase.co/functions/v1/paystack-webhook
```

The app now sends a package code; the server ignores any client amount and uses the configured package price. Credits and access are granted only after Paystack sends a signed `charge.success` webhook.
4. Host `UPDATE_MANIFEST_EXAMPLE.json` as `https://envisio.co.ke/astra/update.json`, replacing the version and APK URL for every release.

Never commit `sk_live_...` or any other Paystack secret to this repository.
