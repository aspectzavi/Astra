# Supabase authentication setup for Astra

The Android app uses this callback URL:

```text
astra://auth/callback
```

Configure it in the Supabase dashboard before sending real registration emails:

1. Open **Authentication → URL Configuration**.
2. Set **Site URL** to:

   ```text
   astra://auth/callback
   ```

3. Add this exact value to **Redirect URLs**:

   ```text
   astra://auth/callback
   ```

4. Open **Authentication → Email Templates → Confirm signup**.
5. Make sure the confirmation button uses the built-in confirmation URL:

   ```html
   <a href="{{ .ConfirmationURL }}">Confirm your Astra account</a>
   ```

Do not use `http://localhost:3000`, `{{ .SiteURL }}/...`, or a hard-coded local development URL in the confirmation or password-reset templates. The app passes the Android callback explicitly during signup and password recovery.

After changing these settings, send a new verification email. Previously issued links may still contain the old localhost destination and should be discarded.
