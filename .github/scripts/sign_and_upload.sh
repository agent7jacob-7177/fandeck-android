#!/bin/bash
# Sign an unsigned Xcode archive with this Mac's Apple Distribution identity + the App Store profile from
# asc_signing.py, package it as an .ipa and upload it to App Store Connect with altool and the API key.
#
# Why not xcodebuild -exportArchive: on a launchd runner (no login session) Xcode's own certificate lookup
# reports "No signing certificate ... with a private key" even when `security find-identity -v` lists a
# valid identity. /usr/bin/codesign and altool work fine there.
#
# Env: ARCHIVE_PATH EXPORT_PATH RELEASE_KEYCHAIN SIGN_IDENTITY_SHA1 SIGN_PROFILE_PATH BUNDLE_ID
#      APPLE_TEAM_ID ASC_KEY_ID ASC_ISSUER_ID ASC_KEY_PATH
set -euo pipefail

app=$(find "$ARCHIVE_PATH/Products/Applications" -maxdepth 1 -name '*.app' | head -1)
[ -n "$app" ] || { echo "no .app in the archive"; exit 1; }
work="$RUNNER_TEMP/sign"
rm -rf "$work" && mkdir -p "$work/Payload" "$EXPORT_PATH"

cp -R "$app" "$work/Payload/"
app="$work/Payload/$(basename "$app")"
cp "$SIGN_PROFILE_PATH" "$app/embedded.mobileprovision"

# Entitlements from the profile, with the wildcard keychain group made explicit (as Xcode does).
# (`security cms -D` tries to import the signer certs and fails with "Write permissions error" here;
#  the plist sits in the profile as plain bytes, so cut it out.)
/usr/bin/python3 -I -c 'import sys; b=open(sys.argv[1],"rb").read(); i=b.index(b"<?xml"); j=b.index(b"</plist>")+8; open(sys.argv[2],"wb").write(b[i:j])' \
  "$SIGN_PROFILE_PATH" "$work/profile.plist"
plutil -extract Entitlements xml1 -o "$work/ent.plist" "$work/profile.plist"
if plutil -extract keychain-access-groups raw "$work/ent.plist" >/dev/null 2>&1; then
  plutil -replace keychain-access-groups -json "[\"$APPLE_TEAM_ID.$BUNDLE_ID\"]" "$work/ent.plist"
fi
plutil -replace get-task-allow -bool NO "$work/ent.plist"

sign() { codesign --force --timestamp=none --keychain "$RELEASE_KEYCHAIN" -s "$SIGN_IDENTITY_SHA1" "$@"; }

# Nested code first (inside out), then the app with its entitlements.
if [ -d "$app/Frameworks" ]; then
  find "$app/Frameworks" -depth \( -name '*.framework' -o -name '*.dylib' \) -print0 |
    while IFS= read -r -d '' f; do sign "$f"; done
fi
find "$app" -depth -name '*.appex' -print0 | while IFS= read -r -d '' f; do sign "$f"; done
sign --entitlements "$work/ent.plist" --generate-entitlement-der "$app"
codesign --verify --deep --strict "$app"
codesign -d --entitlements :- "$app" 2>/dev/null | grep -A1 application-identifier | tail -1

ipa="$EXPORT_PATH/$(basename "$app" .app).ipa"
(cd "$work" && zip -qry "$ipa" Payload)
echo "ipa: $(du -h "$ipa" | cut -f1)"

# altool reads the key from API_PRIVATE_KEYS_DIR/AuthKey_<id>.p8
API_PRIVATE_KEYS_DIR="$(dirname "$ASC_KEY_PATH")" \
  xcrun altool --upload-app -f "$ipa" -t ios --apiKey "$ASC_KEY_ID" --apiIssuer "$ASC_ISSUER_ID" \
  --output-format normal 2>&1 | tee "$EXPORT_PATH/altool.log" | grep -vE '^\s*$' | tail -20
grep -qiE "UPLOAD SUCCEEDED|No errors uploading" "$EXPORT_PATH/altool.log"
rm -rf "$work"
