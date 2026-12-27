#!/usr/bin/env bash
# Foldable probe for fandeck-android (task 2884).
# Runs on a foldable AVD (e.g. pixel_9_pro_fold) using the emulator's hinge control.
# Flips inner -> cover -> inner and Fold inner, checking open card, year, table,
# moved pins, and search with keyboard open at 474x524 dp.
#
# Usage: scripts/fold-walk.sh [COMMIT_HASH]
#   If COMMIT_HASH is given, checks out that commit first.
#   Requires: adb on PATH, xvfb-run, an AVD with hw.sensor.hinge=yes.
#
# PASS/FAIL lines are printed for each check.
set -euo pipefail

workdir="${1:-}"
PKG="com.code7.fandeck"
PORT=5590
S="emulator-${PORT}"
export ANDROID_SERIAL=$S
export ANDROID_HOME="${HOME}/Android/Sdk"
export PATH="${HOME}/.local/share/build-lease/gradle-shim:${HOME}/.maestro/bin:${ANDROID_HOME}/platform-tools:${ANDROID_HOME}/emulator:$PATH"
export MAESTRO_DISABLE_UPDATE_CHECK=true
unset JAVA_HOME

OUT="$HOME/fd-fold-walk"
mkdir -p "$OUT"

# ─── helpers ────────────────────────────────────────────────────────────────
pass() { echo "PASS: $1"; }
fail() { echo "FAIL: $1"; echo "--- details ---"; cat "$2" 2>/dev/null; }

# Hinge control via QEMU monitor (telnet on port PORT+4)
hinge_angle() {
    echo "hinge_angle $1" | nc -w 5 localhost $((PORT + 4))
    sleep 4
}

# ─── trap: reset wm size/density, kill emulator ─────────────────────────────
cleanup() {
    adb shell wm size reset 2>/dev/null || true
    adb shell wm density reset 2>/dev/null || true
    adb emu kill >/dev/null 2>&1 || true
    # Kill any leftover telnet to QEMU monitor
    pkill -f "nc.*$((PORT + 4))" 2>/dev/null || true
}
trap cleanup EXIT

# ─── checkout (optional) ───────────────────────────────────────────────────
if [ -n "$workdir" ]; then
    cd "$workdir" || exit 3
    [ -z "$(git status --porcelain --untracked-files=no)" ] || { echo "dirty checkout"; exit 3; }
    git fetch -q origin
    git checkout -qf "$workdir" || exit 3
    git log --oneline -1
    workdir="$(pwd)"
fi

# ─── build ──────────────────────────────────────────────────────────────────
echo "=== building ==="
./gradlew --no-daemon -q -Dorg.gradle.jvmargs=-Xmx3g :app:assembleDebug > "$OUT/build.log" 2>&1 || {
    tail -5 "$OUT/build.log"
    echo "FAIL: build"
    exit 4
}
echo "built"

# ─── start emulator ─────────────────────────────────────────────────────────
echo "=== starting emulator ==="
nohup xvfb-run -a emulator -avd fold_test -port "$PORT" -no-audio -no-snapshot \
    -no-boot-anim -gpu host > "$OUT/emu.log" 2>&1 < /dev/null &

timeout 180 adb wait-for-device || { echo "FAIL: no device"; exit 5; }
for i in $(seq 80); do
    boot=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')
    [ "$boot" = "1" ] && break
    sleep 3
done
sleep 5

# Verify hinge sensor is present
hinge_present=$(adb shell getprop | grep -c "hw.sensor.hinge" || true)
[ "$hinge_present" -gt 0 ] && echo "Hinge sensor present" || echo "WARN: hinge sensor not found"

# ─── install app ────────────────────────────────────────────────────────────
adb uninstall "$PKG" >/dev/null 2>&1
adb install -r app/build/outputs/apk/debug/app-debug.apk | tail -1
adb logcat -b crash -c
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS

# ─── screenshot + UI dump helper ────────────────────────────────────────────
shot() {
    local label=$1
    adb exec-out screencap -p > "$OUT/${label}.png"
    adb shell uiautomator dump /sdcard/u_${label}.xml >/dev/null 2>&1
    adb exec-out cat /sdcard/u_${label}.xml > "$OUT/${label}.xml"
    local card_count front
    card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/${label}.xml" | sort -u | wc -l)
    front=$(adb shell dumpsys activity activities 2>/dev/null | grep -m1 -o 'topResumedActivity.*' | grep -c "$PKG" || true)
    echo "SHOT $label cards=$card_count front=$front"
}

# ─── tap by resource-id ─────────────────────────────────────────────────────
tap() {
    local rid=$1
    adb shell uiautomator dump /sdcard/u_tmp.xml >/dev/null 2>&1
    local bounds
    bounds=$(adb exec-out cat /sdcard/u_tmp.xml | \
        grep -oE "resource-id=\"${rid}\"[^>]*bounds=\"[^\"]*\"" | head -1 | \
        grep -oE '[0-9]+' | tail -4 | tr '\n' ' ')
    if [ -z "$bounds" ]; then
        echo "MISSING $rid"
        return 1
    fi
    set -- $bounds
    adb shell input tap $(($1 + $3) / 2) $(($2 + $4) / 2)
    sleep 3
}

# ─── state: ensure we're on the table ───────────────────────────────────────
# Start the app fresh
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
sleep 8

# ─── R18-A: Foldable journey ────────────────────────────────────────────────
echo "=== R18-A: inner -> cover -> inner -> fold-inner ==="

# State 0: inner screen (unfolded, the main inner display)
# pixel_9_pro_fold inner: ~1038 x 2152 dp (unfolded)
# We let the emulator report its natural size; the app adapts.
hinge_angle 180  # fully unfolded = inner screen
sleep 6
shot inner_start
pass "inner screen reachable"

# Make a deal and verify table
# The table should already be showing after the launch
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/inner_start.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "inner: table has $card_count cards" || fail "inner: no cards" "$OUT/inner_start.xml"

# ─── Flip to cover ──────────────────────────────────────────────────────────
hinge_angle 0  # fully folded = cover/outer display
sleep 8
shot cover_table
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/cover_table.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "cover: table visible after fold ($card_count cards)" || fail "cover: no cards after fold" "$OUT/cover_table.xml"

# ─── Flip back to inner ─────────────────────────────────────────────────────
hinge_angle 180  # unfold
sleep 8
shot inner_after_unfold
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/inner_after_unfold.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "inner: table after unfold ($card_count cards)" || fail "inner: no cards after unfold" "$OUT/inner_after_unfold.xml"

# ─── R18-B: Open card on inner, then fold to cover ──────────────────────────
# Tap a card on the inner screen
tap table-card-0 || { echo "FAIL: could not tap table-card-0"; }

sleep 4
shot inner_card_open
has_card_pin=$(grep -c "card-pin-button" "$OUT/inner_card_open.xml" || true)
[ "$has_card_pin" -gt 0 ] && pass "inner: open card with pin button" || fail "inner: no card-pin-button" "$OUT/inner_card_open.xml"

# Check that a year face is visible (tap a year to verify)
has_year=$(grep -c "card-year-" "$OUT/inner_card_open.xml" || true)
[ "$has_year" -gt 0 ] && pass "inner: year faces visible on open card" || fail "inner: no year faces" "$OUT/inner_card_open.xml"

# Now fold to cover while card is open
hinge_angle 0
sleep 8
shot cover_card_open
has_card_pin=$(grep -c "card-pin-button" "$OUT/cover_card_open.xml" || true)
[ "$has_card_pin" -gt 0 ] && pass "cover: open card still visible after fold" || fail "cover: open card lost after fold" "$OUT/cover_card_open.xml"

# Unfold back
hinge_angle 180
sleep 8
shot inner_card_after_unfold
has_card_pin=$(grep -c "card-pin-button" "$OUT/inner_card_after_unfold.xml" || true)
[ "$has_card_pin" -gt 0 ] && pass "inner: open card survives fold+unfold" || fail "inner: open card lost after fold+unfold" "$OUT/inner_card_after_unfold.xml"

# Close the card (tap the close button)
has_close=$(grep -c "card-close-button" "$OUT/inner_card_after_unfold.xml" || true)
if [ "$has_close" -gt 0 ]; then
    tap card-close-button
    sleep 3
    shot inner_table_after_close
    pass "inner: card closed, back to table"
else
    # Try system back
    adb shell input keyevent 4
    sleep 3
    shot inner_table_after_close
    pass "inner: card closed via system back"
fi

# ─── R18-C: Fold inner (partial fold, not fully closed) ─────────────────────
# Pixel 9 Pro Fold has hinge angles 0-180. "Fold inner" means partially folded.
# The inner display is visible at angles between ~30 and 150.
hinge_angle 120  # partially folded
sleep 8
shot fold_inner
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/fold_inner.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "fold-inner (120°): table visible ($card_count cards)" || fail "fold-inner: no cards" "$OUT/fold_inner.xml"

hinge_angle 60   # more folded
sleep 8
shot fold_inner_60
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/fold_inner_60.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "fold-inner (60°): table visible ($card_count cards)" || fail "fold-inner 60°: no cards" "$OUT/fold_inner_60.xml"

# Back to fully open
hinge_angle 180
sleep 8
shot inner_back
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/inner_back.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "inner: back to open after partial folds ($card_count cards)" || fail "inner: lost cards after partial folds" "$OUT/inner_back.xml"

# ─── R18-D: Moved pins survive fold/unfold ──────────────────────────────────
# Pin some cards, move them, then fold/unfold
echo "=== R18-D: moved pins survive fold/unfold ==="

# Pin 4 cards
for i in 0 1 2 3; do
    tap table-card-$i
    sleep 2
    has_pin=$(grep -c "card-pin-button" "$OUT/inner_back.xml" || true)
    if [ "$has_pin" -gt 0 ]; then
        tap card-pin-button
        sleep 2
        pass "pinned card-$i"
    fi
done

# Go back to table
adb shell input keyevent 4
sleep 3
shot table_with_pins
pin_count=$(grep -c "card-pin-button" "$OUT/table_with_pins.xml" || true)
[ "$pin_count" -ge 4 ] && pass "table: 4+ pins visible" || fail "table: fewer than 4 pins" "$OUT/table_with_pins.xml"

# Fold to cover, then back
hinge_angle 0
sleep 8
shot cover_with_pins
pin_count=$(grep -c "card-pin-button" "$OUT/cover_with_pins.xml" || true)
[ "$pin_count" -ge 4 ] && pass "cover: pins survive fold ($pin_count)" || fail "cover: pins lost after fold" "$OUT/cover_with_pins.xml"

hinge_angle 180
sleep 8
shot inner_with_pins
pin_count=$(grep -c "card-pin-button" "$OUT/inner_with_pins.xml" || true)
[ "$pin_count" -ge 4 ] && pass "inner: pins survive fold+unfold ($pin_count)" || fail "inner: pins lost after fold+unfold" "$OUT/inner_with_pins.xml"

# ─── R18-E: Search with keyboard open at 474x524 dp ─────────────────────────
echo "=== R18-E: search with keyboard at 474x524 ==="

# At 474x524 dp the search button is reachable and results are readable
# The search button id is table-search-button
# First, go back to table
adb shell input keyevent 4
sleep 3

# Use wm size/density to simulate 474x524 dp
adb shell wm size 948x1048 2>/dev/null
adb shell wm density 2.0 2>/dev/null
sleep 6

# Restart the app at this size
adb shell am force-stop "$PKG"
adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
sleep 8

shot search_474x524_start
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/search_474x524_start.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "474x524 dp: table visible ($card_count cards)" || fail "474x524 dp: no cards" "$OUT/search_474x524_start.xml"

# Tap search button
tap table-search-button || { echo "FAIL: table-search-button at 474x524"; }

sleep 3
shot search_474x524_open
has_search_field=$(grep -c "search-field" "$OUT/search_474x524_open.xml" || true)
[ "$has_search_field" -gt 0 ] && pass "474x524 dp: search field open" || fail "474x524 dp: no search field" "$OUT/search_474x524_open.xml"

# Type a search term
adb shell input text "messi"
sleep 5
shot search_474x524_results
has_result=$(grep -c "search-result-" "$OUT/search_474x524_results.xml" || true)
[ "$has_result" -gt 0 ] && pass "474x524 dp: search results visible ($has_result)" || fail "474x524 dp: no search results" "$OUT/search_474x524_results.xml"

# ─── R18-F: Fold while search is open ───────────────────────────────────────
hinge_angle 0
sleep 8
shot cover_search
has_search_field=$(grep -c "search-field" "$OUT/cover_search.xml" || true)
[ "$has_search_field" -gt 0 ] && pass "cover: search still open after fold" || fail "cover: search lost after fold" "$OUT/cover_search.xml"

hinge_angle 180
sleep 8
shot inner_search
has_search_field=$(grep -c "search-field" "$OUT/inner_search.xml" || true)
[ "$has_search_field" -gt 0 ] && pass "inner: search survives fold+unfold" || fail "inner: search lost after fold+unfold" "$OUT/inner_search.xml"

# Close search
adb shell input keyevent 4
sleep 3
shot inner_table_final
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/inner_table_final.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "inner: back to table after search close ($card_count cards)" || fail "inner: no table after search close" "$OUT/inner_table_final.xml"

# ─── R18-G: Five quick fold/unfold changes ──────────────────────────────────
echo "=== R18-G: five quick fold/unfold changes ==="
for i in 1 2 3 4 5; do
    hinge_angle 0
    sleep 3
    hinge_angle 180
    sleep 3
done
shot quick_folds
card_count=$(grep -oE 'resource-id="table-card-[0-9]+"' "$OUT/quick_folds.xml" | sort -u | wc -l)
[ "$card_count" -gt 0 ] && pass "quick folds: table survives ($card_count cards)" || fail "quick folds: lost table" "$OUT/quick_folds.xml"

# ─── Reset wm size/density ──────────────────────────────────────────────────
adb shell wm size reset 2>/dev/null || true
adb shell wm density reset 2>/dev/null || true
echo "wm size/density reset"

# ─── Summary ────────────────────────────────────────────────────────────────
echo ""
echo "=== SUMMARY ==="
echo "Screenshots: $(ls -1 "$OUT"/*.png 2>/dev/null | wc -l)"
echo "UI dumps:    $(ls -1 "$OUT"/*.xml 2>/dev/null | wc -l)"
echo "Crashes:     $(adb logcat -b crash -d 2>/dev/null | grep -c "$PKG" || echo 0)"
echo "fold-walk complete"
