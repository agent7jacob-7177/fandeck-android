#!/usr/bin/env bash
# R18, Android: a rise in stats.json reaches a pinned card, its badge and the notification shade.
#   scripts/r18-stats-alert.sh          on one booted emulator or device with the debug APK installed
# It clears the app's data. The test file goes into the app's own storage with `adb shell run-as`,
# which Android allows for debuggable builds only: a release build has no such way in, and the app
# holds no test code.
set -euo pipefail

cd "$(dirname "$0")/.."
app=com.code7.fandeck
maestro=$(command -v maestro || echo "$HOME/.maestro/bin/maestro")
work=$(mktemp -d)
airplane=$(adb shell cmd connectivity airplane-mode | tr -d '\r')
restore() {
    [ "$airplane" = enabled ] || adb shell cmd connectivity airplane-mode disable
    adb shell rm -f /data/local/tmp/fandeck-stats
    rm -rf "$work"
}
trap restore EXIT

adb shell run-as "$app" true || { echo "Needs the debug build of $app installed." >&2; exit 1; }

# $1: the file's step (see r18_stats_file.py).
put_file() {
    python3 scripts/r18_stats_file.py "$1" "$work/stats.cache"
    adb shell am force-stop "$app"
    adb push "$work/stats.cache" /data/local/tmp/fandeck-stats >/dev/null
    adb shell run-as "$app" mkdir -p files/content
    adb shell run-as "$app" cp /data/local/tmp/fandeck-stats files/content/stats.cache
}

adb shell cmd connectivity airplane-mode enable
"$maestro" test .maestro/r18/pin.yaml

# The near-real-time job is booked for the pinned card (its worker's name is kept by R8).
adb shell dumpsys jobscheduler | grep -q "$app/androidx.work.impl.background.systemjob.SystemJobService" ||
    { echo "No job booked for $app." >&2; exit 1; }

# The app's start takes the numbers of the first file as the pin's baseline.
put_file 1
adb shell monkey -p "$app" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 15

hour=$(adb shell date +%H | tr -d '\r')
night=no
if [ "$((10#$hour))" -ge 22 ] || [ "$((10#$hour))" -lt 8 ]; then
    night=yes
    echo "It is night on the device: the alert must wait, which is what gets checked."
fi

put_file 2
"$maestro" test -e NIGHT="$night" .maestro/r18/alert.yaml
echo "R18 passed."
