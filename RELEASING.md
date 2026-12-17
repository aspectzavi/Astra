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

4. The GitHub Actions release workflow builds the APK and attaches it to the GitHub release. Upload that APK to the URL used in `update.json`, or change `apkUrl` to the GitHub release asset URL.

## Website setup

Copy `website/astra/update.json` to the public website path:

```text
https://envisio.co.ke/astra/update.json
```

The server must return the file as `application/json` over HTTPS and must allow unauthenticated GET requests. Do not protect this file behind Supabase login.

## Important

For production updates, sign every APK with the same Android signing key. A differently signed APK cannot update an installed app. Keep the signing key outside GitHub and configure it through GitHub Actions secrets.
