#!/usr/bin/env bash
# The app on the iPhone Duo simulator: table, card and search, closed, then opened. Fails if the app crashed or
# stopped, or if the display in use stays black. simctl cannot fold the simulator, so
# scripts/third_party/hinge/hinge_helper.m (MIT) sends the fold event from inside it.
#
# usage: scripts/ios-duo-screenshots.sh [app] [out-dir]
#   SCREEN_WAIT  seconds to let each screen load (default 10)
#   FOLD_WAIT    seconds the new display may stay black after a fold (default 60; it takes 5 to 20 s, in
#                Apple's own apps too)
set -euo pipefail

APP="${1:-build/dd/Build/Products/Debug-iphonesimulator/iosApp.app}"
OUT="${2:-build/ios-duo-screenshots}"
BUNDLE_ID="com.code7.fandeck"
WAIT="${SCREEN_WAIT:-10}"
FOLD_WAIT="${FOLD_WAIT:-60}"
HERE="$(cd "$(dirname "$0")" && pwd)"
mkdir -p "$OUT"
TMP="$(mktemp -d)"
UDID=""

# shellcheck source=scripts/ios-sim.sh
. "$HERE/ios-sim.sh"
cleanup() {
  local rc=$?
  if [ -n "$UDID" ]; then
    xcrun simctl spawn "$UDID" "$TMP/hinge_helper" set 0 >/dev/null 2>&1 || true
    ios_sim_release "$UDID"
  fi
  rm -rf "$TMP"
  return "$rc"
}
trap cleanup EXIT

xcrun --sdk iphonesimulator clang -arch arm64 -mios-simulator-version-min=27.1 -fobjc-arc \
  -framework Foundation -framework CoreFoundation -framework IOKit -framework CoreMotion \
  "$HERE/third_party/hinge/hinge_helper.m" -o "$TMP/hinge_helper"
codesign -s - -f "$TMP/hinge_helper"

UDID="$(ios_sim_reuse fandeck "iPhone Duo")" || { echo "FAIL: no iPhone Duo simulator"; exit 1; }
echo "Simulator: iPhone Duo ($UDID)"
xcrun simctl boot "$UDID"
xcrun simctl bootstatus "$UDID" -b >/dev/null
xcrun simctl spawn "$UDID" defaults write com.apple.keyboard.preferences DidShowContinuousPathIntroduction -bool true
xcrun simctl uninstall "$UDID" "$BUNDLE_ID" >/dev/null 2>&1 || true
xcrun simctl install "$UDID" "$APP"

fold() { # degrees: 0 closed, 180 open; fails when the simulator does not report the angle back
  xcrun simctl spawn "$UDID" "$TMP/hinge_helper" set "$1" 10 || { echo "FAIL: the simulator did not fold to $1"; exit 1; }
}

# True when no pixel of the picture, scaled down, is brighter than near-black.
is_black() {
  sips -s format bmp -z 64 64 "$1" --out "$TMP/small.bmp" >/dev/null
  python3 -I -c 'import struct, sys
b = open(sys.argv[1], "rb").read()
start, bits = struct.unpack_from("<I", b, 10)[0], struct.unpack_from("<H", b, 28)[0]
step = bits // 8
px = b[start:]
sys.exit(0 if max(max(px[i:i + 3]) for i in range(0, len(px) - 2, step)) < 24 else 1)' "$TMP/small.bmp"
}

shot() { # name, display in use: primary (closed) or primary-1 (open); the other one is always black
  local file="$OUT/duo-$1.png" until=$((SECONDS + FOLD_WAIT))
  while :; do
    xcrun simctl io "$UDID" screenshot --display="$2" "$file" >/dev/null 2>&1
    is_black "$file" || break
    [ "$SECONDS" -lt "$until" ] || { echo "FAIL: $1 is still black after ${FOLD_WAIT}s"; exit 1; }
    sleep 3
  done
  sleep 3 # the fold's animation may still run
  xcrun simctl io "$UDID" screenshot --display="$2" "$file" >/dev/null 2>&1
  if ! grep -q "$BUNDLE_ID" <<<"$(xcrun simctl spawn "$UDID" launchctl list)"; then
    echo "FAIL: $BUNDLE_ID is not running at $1"
    exit 1
  fi
  echo "duo-$1.png"
}

STARTED="$(date '+%Y-%m-%d %H:%M:%S')"
fold 0
# A start that is not kept: it downloads the other sports' packs.
xcrun simctl launch "$UDID" "$BUNDLE_ID" -screen table >/dev/null
sleep "${PACK_WAIT:-40}"
for route in table "card/${CARD_ID:-Q11571}" search/Ronaldo; do
  name="${route%%/*}"
  xcrun simctl terminate "$UDID" "$BUNDLE_ID" 2>/dev/null || true
  xcrun simctl launch "$UDID" "$BUNDLE_ID" -screen "$route" >/dev/null
  sleep "$WAIT"
  shot "$name-closed" primary
  fold 180
  shot "$name-open" primary-1
  fold 0
  shot "$name-closed-again" primary
done

xcrun simctl spawn "$UDID" log show --start "$STARTED" --predicate 'process == "iosApp"' --style compact \
  > "$OUT/ios-duo-app.log" 2>&1 || true
if grep -E "Uncaught Kotlin exception|Terminating app|EXC_|fatal error" "$OUT/ios-duo-app.log"; then
  echo "FAIL: the app crashed (see $OUT/ios-duo-app.log)"
  exit 1
fi
if find ~/Library/Logs/DiagnosticReports -name 'iosApp-*' -newermt "$STARTED" 2>/dev/null | grep .; then
  echo "FAIL: crash report written"
  exit 1
fi
echo "OK: 9 iPhone Duo screenshots in $OUT"
