#!/usr/bin/env bash
# One job of the release check, on the booted emulator. Usage: run.sh JOB
set -uo pipefail
job=$1
out=$PWD/out
mkdir -p "$out"
apks=$PWD/apks
export PATH="$HOME/.maestro/bin:$ANDROID_HOME/platform-tools:$PATH" MAESTRO_DISABLE_UPDATE_CHECK=true MAESTRO_CLI_NO_ANALYTICS=1
adb logcat -G 8M

# $1 name, rest: maestro arguments. A failed flow is run a second time; both results are kept.
flow() {
    local name=$1 try rc
    shift
    for try in 1 2; do
        timeout 900 maestro test --debug-output "$out/$name-$try" --flatten-debug-output "$@" >"$out/$name-$try.log" 2>&1 </dev/null
        rc=$?
        echo "$name try$try rc=$rc" | tee -a "$out/flows.txt"
        [ $rc = 0 ] && return 0
        adb exec-out screencap -p >"$out/$name-$try-end.png"
        grep -vE "COMPLETED|^ *$" "$out/$name-$try.log" | tail -8
    done
    return 1
}

case $job in
api26)
    adb install -r "$apks/cand-debug.apk"
    for f in r1-first-launch-offline r2-card-career r3-search r4-search-offline r5-pin r17-moved-pins; do
        flow "$f" -e PERMISSION_PROMPT=none ".maestro/$f.yaml"
    done
    python3 check3454/drive.py api26 "$out" "$apks"
    ;;
flows)
    adb install -r "$apks/cand-debug.apk"
    adb shell monkey -p com.code7.fandeck -c android.intent.category.LAUNCHER 1
    sleep 40
    adb exec-out screencap -p >"$out/first-launch.png"
    for f in .maestro/r*.yaml; do
        n=$(basename "$f" .yaml)
        flow "$n" "$f"
        if [ "$n" = r17-moved-pins ]; then
            OUT="$out/rotate" bash scripts/moved-pins-rotate.sh >"$out/rotate.log" 2>&1
            echo "moved-pins-rotate rc=$?" | tee -a "$out/flows.txt"
        fi
    done
    adb shell wm size
    bash scripts/r18-stats-alert.sh >"$out/r18.log" 2>&1
    echo "r18-stats-alert rc=$?" | tee -a "$out/flows.txt"
    adb exec-out screencap -p >"$out/r18-end.png"
    adb logcat -b crash -d >"$out/crash.txt"
    echo "app crash lines: $(grep -c com.code7.fandeck "$out/crash.txt")" | tee -a "$out/flows.txt"
    ;;
*)
    python3 check3454/drive.py "$job" "$out" "$apks"
    ;;
esac
cat "$out/results.tsv" 2>/dev/null
# Artifact paths may not hold a colon or the like (Maestro names folders after the flow).
find "$out" -depth -name '*[:"<>|*?]*' | while IFS= read -r f; do mv "$f" "$(dirname "$f")/$(basename "$f" | tr ':"<>|*?' '-')"; done
exit 0
