# Android release (Play upload bundle)

Workflow: `.github/workflows/android-release.yml` (task 907).

## Cut a release

```bash
git checkout main && git pull
git tag android-v1.2.3 && git push origin android-v1.2.3
```

Or start it from the Actions tab (`workflow_dispatch`, input `version`), which builds the current main head.

- `versionName` = `1.2.3`, `versionCode` = major x 10000 + minor x 100 + patch (`10203`). Minor and patch are 0-99. Play rejects a versionCode it has seen before, so every upload needs a new version.
- **Gate:** the tagged commit must be on `main` and every other check on that commit (CI build, emulator/instrumented tests, coverage, iOS) must have passed. The workflow waits up to 60 min for checks still running. It does not rebuild or retest.
- **Output:** a signed AAB plus its sha256 and `mapping.txt`, as the `release-aab` artifact and, for tag runs, a draft GitHub release.
- **Play upload (task 909):** the `play` job uploads the AAB with the `PLAY_SERVICE_ACCOUNT_JSON` service account. Tag pushes go to **Internal testing**; a manual run picks the track: `internal`, `alpha` (= Closed testing) or `none` (build only). Each upload needs a new version, so to move a build to Closed testing, run it manually with the next version and track `alpha`. Non-internal uploads arrive as a **draft** release: open it in Play Console (Closed testing > Alpha), check it, and *Send for review* (Publishing overview).

## Signing

- Play App Signing holds the app signing key. CI signs with this app's **upload key**, a PKCS12 keystore stored in repo secrets:
  `ANDROID_UPLOAD_KEYSTORE_BASE64`, `ANDROID_UPLOAD_KEYSTORE_PASSWORD`, `ANDROID_UPLOAD_KEY_ALIAS`, `ANDROID_UPLOAD_KEY_PASSWORD`.
- The workflow fails if the AAB's certificate differs from the upload key's.
- `app/build.gradle.kts` reads `ANDROID_UPLOAD_KEYSTORE` (path) and the passwords from the environment. Without them, release builds are not signed with the upload key.
- The originals live on agent07 in `~/.config/play-upload-keys/` (mode 600). Jacob keeps the offline backup (task 905). A lost upload key can be reset in Play Console (App integrity), but that takes a support request and a few days.

## Local signed build (agent07)

```bash
set -a; . <(sed -n 's/^store_password=/ANDROID_UPLOAD_KEYSTORE_PASSWORD=/p; s/^key_password=/ANDROID_UPLOAD_KEY_PASSWORD=/p; s/^alias=/ANDROID_UPLOAD_KEY_ALIAS=/p; s/^keystore=/ANDROID_UPLOAD_KEYSTORE=/p' ~/.config/play-upload-keys/<app>-upload.properties); set +a
ANDROID_VERSION_NAME=0.1.0 ANDROID_VERSION_CODE=100 ./gradlew :app:bundleRelease
keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab
```
