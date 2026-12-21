# Astra release guide

This repository is configured to publish signed Astra APK releases through GitHub Actions and to notify installed Astra users when a newer version is available.

## What happens automatically

When a tag matching `v*.*.*` is pushed:

1. GitHub Actions checks out the code and restores the signing keystore from the repository secrets.
2. Gradle builds a signed release APK using `version.properties`.
3. A GitHub Release is created and the APK is uploaded as `astra-VERSION.apk`.
4. `website/astra/update.json` is updated with the version, APK download URL, release date, and release history.
5. The Astra app and the Envisio website read that manifest and can show the update to users.

The APK is not installed silently. Astra can notify the user and open the APK download; Android still asks the user to approve the installation.

## What you change for every release

You must update both values in `version.properties`:

```properties
versionCode=2
versionName=1.1.0
```

Rules:

- `versionCode` must be a larger integer than the previous release. Android uses it to decide whether an update is newer.
- `versionName` is the user-facing version. Keep it aligned with the tag, for example `versionName=1.1.0` and tag `v1.1.0`.
- Do not reuse a `versionCode` for a different APK.
- Do not create a release with a different tag and `versionName`; the generated download URL depends on both values.

The release manifest does not need to be edited manually. The release workflow updates it after the APK is uploaded.

## Normal release steps

From the repository root:

```powershell
git pull origin main

# Edit version.properties, then review and commit the app changes
git add .
git commit -m "Prepare Astra 1.1.0"
git push origin main

# Create the matching release tag
git tag v1.1.0
git push origin v1.1.0
```

Then open the **Actions** tab on GitHub and watch **Build Astra release**. When it succeeds, check the **Releases** page and download the APK from the new release.

## Before releasing

- Confirm the GitHub secrets still exist: `ASTRA_KEYSTORE_BASE64`, `ASTRA_KEYSTORE_PASSWORD`, `ASTRA_KEY_ALIAS`, and `ASTRA_KEY_PASSWORD`.
- Build and test locally with `./gradlew :app:assembleDebug` or `.\gradlew.bat :app:assembleDebug` on Windows.
- Make sure the release tag exactly matches `versionName`.
- Never replace or regenerate the signing keystore. Every upgrade must use the original keystore and alias, otherwise Android will reject the update as a different application.

## If an update must be forced

Set `minSupportedVersionCode` in `website/astra/update.json` to the lowest version that is still allowed to run. Normally the release workflow preserves this value. Only change it when older versions must be blocked, then commit and push that manifest change.

## If the workflow fails

Check the failed step in GitHub Actions. Common causes are missing signing secrets, a tag that does not match `version.properties`, or an invalid version code. Fix the cause and create a new version/tag rather than reusing an APK or version code.
