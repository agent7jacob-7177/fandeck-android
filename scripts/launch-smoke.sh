#!/usr/bin/env bash
# Cold-launch smoke test for fandeck-android.
# Builds, installs, launches the app, waits, then checks for FATAL crashes.
set -euo pipefail

PKG="com.code7.fandeck"
ADB="${ANDROID_HOME}/platform-tools/adb"

# Build and install
./gradlew installDebug --no-daemon -q

# Clear crash buffer, then launch
"$ADB" logcat -c -b crash
"$ADB" shell am start -W -n "$PKG/.MainActivity"

# Wait for the app to settle
sleep 20

# Take a screenshot
mkdir -p /tmp/fandeck-shots
"$ADB" exec-out screencap -p > /tmp/fandeck-shots/launch.png

# Count FATAL crashes
FATAL_COUNT=$("$ADB" logcat -d -b crash | grep -c FATAL || true)
echo "FATAL=${FATAL_COUNT}"
if [ "$FATAL_COUNT" -gt 0 ]; then
  echo "FAIL: $PKG crashed during launch"
  exit 1
fi
echo "OK: no FATAL crashes"
