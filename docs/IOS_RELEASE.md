# iOS release: TestFlight

`.github/workflows/ios-release.yml` builds a Release archive of `com.code7.fandeck` on our self-hosted Macs
(`[self-hosted, macOS, ARM64, ios]`), signs it and uploads it to App Store Connect, where it shows up in
TestFlight. Signing and upload use only the App Store Connect API key (the secrets below); Xcode's own
automatic signing is not used, because on a launchd runner it cannot install a certificate
(`DVTSecErrorDomain -61 Write permissions error`).

- **Signing keychain:** each build Mac has a persistent keychain `~/Library/Keychains/signing.keychain-db`
  for the runner user (set up once with `code7/ios-builders/kc-setup.sh`); the job unlocks it with the
  password file on that Mac. No certificates or profiles are stored in the repository.
- **Certificate and profile:** `.github/scripts/asc_signing.py` (Python stdlib + `/usr/bin/openssl`) talks to
  the App Store Connect API. It keeps one Apple Distribution certificate per build Mac (the private key is
  created on that Mac and never leaves it), registers the bundle ID if it is missing, and creates a fresh
  App Store provisioning profile on every run.
- **Archive:** `xcodebuild archive` of the Release configuration with `CODE_SIGNING_ALLOWED=NO` (unsigned).
- **Sign and upload:** `.github/scripts/sign_and_upload.sh` signs the app with `/usr/bin/codesign` using the
  profile's entitlements, packages the `.ipa` and uploads it with `xcrun altool --upload-app` and the API key.
  `xcodebuild -exportArchive` is not used: on a launchd runner it reports "No signing certificate ... with a
  private key" even when the identity is in the keychain.
- **API key file:** `ASC_KEY_P8` is written to `$RUNNER_TEMP/AuthKey_<ASC_KEY_ID>.p8` with mode 600 and
  deleted in an `always()` step.
- **Version:** from the tag (`ios-v1.2.3` → `1.2.3`). On a manual run it comes from the `version` input,
  or from `MARKETING_VERSION` in `iosApp/project.yml` if the input is empty.
- **Build number:** `github.run_number` of this workflow.

## The four repository secrets

Add these under GitHub → repository → Settings → Secrets and variables → Actions → New repository secret.
The workflow stops in its first step, naming every secret that is empty.

| Secret | What it is | Where to get it |
|---|---|---|
| `APPLE_TEAM_ID` | The 10-character Team ID | [developer.apple.com/account](https://developer.apple.com/account) → Membership details → Team ID |
| `ASC_KEY_ID` | Key ID of the App Store Connect API key (10 characters) | App Store Connect → Users and Access → Integrations → App Store Connect API → Team Keys. Click **+** (Generate API Key), give it a name such as `GitHub TestFlight`, set Access to **App Manager**, then copy the Key ID from that row |
| `ASC_ISSUER_ID` | Issuer ID (a UUID) for the team's keys | The same page, above the key list ("Issuer ID", Copy) |
| `ASC_KEY_P8` | The whole private key file `AuthKey_<KEY_ID>.p8` | **Download** in the key's row. Apple only lets you download it once. Paste the whole file, from `-----BEGIN PRIVATE KEY-----` through `-----END PRIVATE KEY-----`, as the secret value |

After the upload, delete the downloaded `.p8` from your machine or put it in a password manager. If the
key leaks, revoke it on the same page and create a new one (that changes `ASC_KEY_ID` and `ASC_KEY_P8`).

## One-time setup in App Store Connect

`asc_signing.py` registers the bundle ID `com.code7.fandeck` on the first run if it does not exist
yet. It does **not** create the app record, and an upload fails until there is one:

1. App Store Connect → Apps → **+** → New App.
2. Platform iOS, Name `Fan Deck` (or any name that is free; the home-screen name stays `FanDeck`
   from `Info.plist`), primary language English,
   Bundle ID `com.code7.fandeck` (if it is not in the list yet, register it at developer.apple.com →
   Certificates, Identifiers & Profiles → Identifiers, or run the workflow once and come back), SKU e.g.
   `fandeck-ios`, User Access: Full Access.

Export compliance is already answered in the app's `Info.plist` (`ITSAppUsesNonExemptEncryption = NO`:
it only uses HTTPS through the system), so builds don't wait on the compliance question.

## Cutting a TestFlight build

From an up-to-date `main`:

```sh
git tag ios-v0.1.0          # X.Y.Z; App Store Connect wants 1 to 3 integers
git push origin ios-v0.1.0
```

Or run it by hand: GitHub → Actions → **iOS release** → Run workflow (choose the branch and, if you want,
a version).

The run's summary shows `Version X.Y.Z, build N`. App Store Connect then processes the build, which
usually takes 5 to 30 minutes. You get an email when it is done, and the build appears under the app →
TestFlight.

Notes:
- **Re-running** a failed run keeps its `run_number`. If the upload already went through, App Store
  Connect rejects the second one as a duplicate build. Start a new run (push a new tag or Run workflow)
  instead.
- Once a version has been approved for the App Store, later builds need a higher version: bump the tag.
- Bump `MARKETING_VERSION` in `iosApp/project.yml` too, so that manual runs and local builds match.

## Adding yourself as an internal tester

1. App Store Connect → Apps → Fan Deck → **TestFlight** → Internal Testing → **+** next to
   the heading → create a group (e.g. `Team`). Turn on "Enable automatic distribution" so every new build
   reaches the group.
2. In the group → Testers → **+** → pick yourself. Internal testers must be users of the App Store
   Connect team; the Account Holder already is.
3. On the iPhone, install **TestFlight** from the App Store and sign in with the same Apple ID. The
   invitation email ("View in TestFlight") or the TestFlight app lists Fan Deck → Install.
4. Builds uploaded before the group existed: in TestFlight → the build → Groups → add the group.

Internal builds don't need Beta App Review. External testers (people outside the team) do, and they
need the Test Information page filled in.

## Troubleshooting

- **Errors in "Set up signing" (HTTP 401/403 from the API):** the key's role must be App Manager (or
  Admin), and `ASC_KEY_ID`, `ASC_ISSUER_ID` and `ASC_KEY_P8` must all belong to the same key.
- **Certificate limit reached:** each build Mac keeps one Apple Distribution certificate, and Apple allows
  only a few per team. If a Mac cannot create its certificate, revoke a stale one at developer.apple.com →
  Certificates, or run the workflow by hand with `revoke_orphaned_certs` checked. That input revokes every
  distribution certificate whose private key is not in the running Mac's keychain, including the other
  Mac's, which then creates a new one on its next run. Installed TestFlight builds keep working.
- **"No suitable application records were found":** the app record above is missing, or its bundle ID
  is different.
- **Logs:** the run uploads `build/release/export` (signing and altool output) as the
  `ios-release-export` artifact.

## App Store screenshots (CI artifacts)

The `ios` job of `.github/workflows/ios.yml` produces the App Store Connect screenshot sets as artifacts,
already flattened to RGB PNG (App Store Connect rejects images with an alpha channel, and
`simctl io screenshot` writes RGBA). `scripts/appstore-flatten.sh` does the flattening with
`scripts/flatten-png.swift` (lossless) and fails the job unless every file has no alpha and the exact size.

| Artifact | Simulator | Size (portrait) | App Store Connect display | When |
|---|---|---|---|---|
| `appstore-iphone-6.3in-1206x2622` | iPhone 18 Pro | 1206 × 2622 | iPhone with Dynamic Island, medium (required for iPhone) | every run |
| `appstore-iphone-6.9in-1320x2868` | iPhone 18 Pro Max | 1320 × 2868 | iPhone with Dynamic Island, large (6.9") | push to `main`, Run workflow |
| `appstore-ipad-13in-2064x2752` | iPad Pro 13-inch (M5) | 2064 × 2752 | iPad 13" (required: the app supports iPad, `TARGETED_DEVICE_FAMILY "1,2"`) | push to `main`, Run workflow |

Files are numbered in the order the screens are taken (`01-<screen>.png`, ...). To get a fresh set from any
branch: Actions → **iOS** → Run workflow, then download the artifacts from the run. Each simulator is
created for the run and deleted afterwards, so parallel jobs on one Mac don't share a device. Apple's size
list: <https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications>.
Uploading the screenshots to App Store Connect is a manual step.

## Checking the Release build without secrets

The Release configuration builds without signing (this is how the workflow was verified):

```sh
cd iosApp && xcodegen
xcodebuild archive -project iosApp.xcodeproj -scheme iosApp -configuration Release \
  -destination generic/platform=iOS -archivePath ../build/release/iosApp.xcarchive \
  -derivedDataPath ../build/release/dd CODE_SIGNING_ALLOWED=NO \
  MARKETING_VERSION=0.1.0 CURRENT_PROJECT_VERSION=1
```
