#!/usr/bin/env bash
# Install the simulator build of the iOS app, open each main screen (via the `-screen` launch
# argument, see StartScreen in shared/src/commonMain/.../ui/navigation), screenshot it, and fail if the
# app crashed or is not running afterwards. Run on a Mac after the xcodebuild simulator build.
#
# usage: scripts/ios-screenshots.sh [app] [out-dir]
#   IOS_SIMULATOR  simulator device type (default: iPhone 18 Pro; e.g. iPhone 18 Pro Max,
#                  iPad Pro 13-inch (M5)); this runner's own simulator of that type is reused (scripts/ios-sim.sh)
#   SCREEN_WAIT    seconds to let each screen load (default 10)
set -euo pipefail

APP="${1:-build/dd/Build/Products/Debug-iphonesimulator/iosApp.app}"
OUT="${2:-mac-build-out}"
BUNDLE_ID="com.code7.fandeck"
WAIT="${SCREEN_WAIT:-10}"
mkdir -p "$OUT"

# This runner's own simulator of the device type IOS_SIMULATOR (default iPhone 18 Pro), kept between runs:
# a new simulator downloads about 650 MB of Siri assets on its first boot (task 1474). One per runner, so
# parallel jobs on one Mac still never share a device (tasks 1002/1005). See scripts/ios-sim.sh.
# shellcheck source=scripts/ios-sim.sh
. "$(dirname "$0")/ios-sim.sh"
SIM_TYPE="${IOS_SIMULATOR:-iPhone 18 Pro}"
UDID="$(ios_sim_reuse fandeck "$SIM_TYPE")" || { echo "FAIL: no '$SIM_TYPE' simulator"; exit 1; }
cleanup() {
  local rc=$?
  ios_sim_release "$UDID"
  return "$rc"
}
trap cleanup EXIT
echo "Simulator: $SIM_TYPE ($UDID)"
xcrun simctl boot "$UDID"
xcrun simctl bootstatus "$UDID" -b >/dev/null
# Skip the keyboard's one-time swipe-typing tip, which would cover the search screens.
xcrun simctl spawn "$UDID" defaults write com.apple.keyboard.preferences DidShowContinuousPathIntroduction -bool true
xcrun simctl status_bar "$UDID" override --time "9:41" --batteryState charged --batteryLevel 100 \
  --cellularBars 4 --wifiBars 3 || true
# Fresh install every run: the simulator is reused, so remove the last run's app and its data first.
xcrun simctl uninstall "$UDID" "$BUNDLE_ID" >/dev/null 2>&1 || true
xcrun simctl install "$UDID" "$APP"

# A bundled athlete (app/src/main/assets/content/soccer/pack.json) for the lifted card.
CARD_ID="${CARD_ID:-Q11571}"

STARTED="$(date '+%Y-%m-%d %H:%M:%S')"
shot() { # name, route
  xcrun simctl terminate "$UDID" "$BUNDLE_ID" 2>/dev/null || true
  xcrun simctl launch "$UDID" "$BUNDLE_ID" -screen "$2" >/dev/null
  sleep "$WAIT"
  # Not `| grep -q`: grep exiting early would break the pipe and fail under pipefail.
  if ! grep -q "$BUNDLE_ID" <<<"$(xcrun simctl spawn "$UDID" launchctl list)"; then
    echo "FAIL: $BUNDLE_ID is not running ${WAIT}s after opening $2"
    exit 1
  fi
  xcrun simctl io "$UDID" screenshot "$OUT/ios-$1.png" >/dev/null 2>&1
  echo "ios-$1.png <- $2"
}

# First a start that is not kept: it downloads the other sports' packs, so the table shows all six.
xcrun simctl launch "$UDID" "$BUNDLE_ID" -screen table >/dev/null
sleep "${PACK_WAIT:-40}"
shot table table
shot card "card/$CARD_ID"
shot search-empty search
shot search "search/Ronaldo"

xcrun simctl spawn "$UDID" log show --start "$STARTED" --predicate 'process == "iosApp"' --style compact \
  > "$OUT/ios-app.log" 2>&1 || true
if grep -E "Uncaught Kotlin exception|Terminating app|EXC_|fatal error" "$OUT/ios-app.log"; then
  echo "FAIL: the app crashed (see $OUT/ios-app.log)"
  exit 1
fi
if find ~/Library/Logs/DiagnosticReports -name 'iosApp-*' -newermt "$STARTED" 2>/dev/null | grep .; then
  echo "FAIL: crash report written"
  exit 1
fi
xcrun simctl status_bar "$UDID" clear || true
echo "OK: $(ls "$OUT"/ios-*.png | wc -l | tr -d ' ') screenshots in $OUT"
