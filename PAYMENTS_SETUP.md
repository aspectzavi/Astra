# Paystack payments setup

The Android app calls the Supabase Edge Function `paystack-mpesa-charge`; the Paystack secret never goes into the APK.

1. Confirm that Kenya mobile-money/M-Pesa charging is enabled for the Paystack account and confirm the provider value expected by that account.
2. Set the secrets in Supabase:

```text
supabase secrets set PAYSTACK_SECRET_KEY=sk_live_... PAYSTACK_MOBILE_MONEY_PROVIDER=mpesa
supabase functions deploy paystack-mpesa-charge
```

3. Configure Paystack webhooks and use the transaction reference to grant access only after a successful verification/webhook event. The initial mobile-money response can be asynchronous; do not grant credits merely because the prompt was sent.
4. Host `UPDATE_MANIFEST_EXAMPLE.json` as `https://envisio.co.ke/astra/update.json`, replacing the version and APK URL for every release.

Never commit `sk_live_...` or any other Paystack secret to this repository.
