# iOS release: TestFlight

`.github/workflows/ios-release.yml` builds a signed Release archive of `com.code7.fandeck` on our
self-hosted Mac (`[self-hosted, macOS, ARM64, ios]`) and uploads it to App Store Connect, where it shows up
in TestFlight.

- **Signing:** automatic provisioning through an App Store Connect API key
  (`xcodebuild -allowProvisioningUpdates -authenticationKeyPath/-authenticationKeyID/-authenticationKeyIssuerID`).
  The repository holds no certificates or profiles. Any certificate Xcode creates goes into a temporary
  keychain that the job creates and deletes. The `.p8` key is written to `$RUNNER_TEMP` with mode 600 and
  deleted in an `always()` step.
- **Upload:** `xcodebuild -exportArchive` with `method=app-store-connect` and `destination=upload`, so no
  IPA is left on the runner. No fastlane and no `altool`.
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

Automatic provisioning registers the bundle ID `com.code7.fandeck` on the first run if it does not
exist yet. It does **not** create the app record, and an upload fails until there is one:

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

- **"No Accounts" / "No signing certificate 'iOS Distribution' found" at export:** the API key can't
  create or use a distribution certificate. Check that the key's role is App Manager (or Admin) and that
  `APPLE_TEAM_ID` is the team the key belongs to.
- **Certificate limit reached:** a run whose signing falls back to a local certificate creates a new one
  ("Created via API"), and it is deleted with the temporary keychain. If developer.apple.com →
  Certificates lists many of those, revoke the old ones there. Installed TestFlight builds keep working.
- **"No suitable application records were found":** the app record above is missing, or its bundle ID
  is different.
- **Export logs:** the run uploads `build/release/export` as the `ios-release-export` artifact
  (DistributionSummary, logs).

## Checking the Release build without secrets

The Release configuration builds without signing (this is how the workflow was verified):

```sh
cd iosApp && xcodegen
xcodebuild archive -project iosApp.xcodeproj -scheme iosApp -configuration Release \
  -destination generic/platform=iOS -archivePath ../build/release/iosApp.xcarchive \
  -derivedDataPath ../build/release/dd CODE_SIGNING_ALLOWED=NO \
  MARKETING_VERSION=0.1.0 CURRENT_PROJECT_VERSION=1
```
