# Astra release and update workflow

The installed app checks `https://envisio.co.ke/astra/update.json` on launch and then every six hours. It compares the manifest `versionCode` with the installed app. The manifest also keeps the release history shown to future update tooling.

## Release a new version

1. Edit `version.properties` and increase both values, for example:

```properties
versionCode=2
versionName=1.1.0
```

2. Add the new release at the top of `website/astra/update.json` under `releases`, and update the top-level `versionCode`, `versionName`, `apkUrl`, `notes`, and optionally `minSupportedVersionCode`.

3. Commit and push the changes, then create a matching tag:

```powershell
git add version.properties website/astra/update.json
git commit -m "Release Astra 1.1.0"
git push origin main
git tag v1.1.0
git push origin v1.1.0
```

4. The GitHub Actions release workflow builds the signed APK and attaches it to the GitHub release. The workflow uses the same keystore secrets for every tag. Change `apkUrl` to the GitHub release asset URL if needed.

## Website setup

Copy `website/astra/update.json` to the public website path:

```text
https://envisio.co.ke/astra/update.json
```

The server must return the file as `application/json` over HTTPS and must allow unauthenticated GET requests. Do not protect this file behind Supabase login.

## Important

## One-time signing setup

If you do not already have a production keystore, create one once and preserve it securely:

```powershell
keytool -genkeypair -v -keystore astra-upload.jks -alias astra -keyalg RSA -keysize 2048 -validity 10000
```

Add these GitHub repository secrets. Never commit the keystore or these values:

- `ASTRA_KEYSTORE_BASE64`: base64 contents of `astra-upload.jks`
- `ASTRA_KEYSTORE_PASSWORD`
- `ASTRA_KEY_ALIAS`
- `ASTRA_KEY_PASSWORD`

For local release builds, put the equivalent `astra.*` values in `local.properties`, which is ignored by Git. The exact same keystore must be used for every future release; losing it means existing installations cannot be upgraded in place.
