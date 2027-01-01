#!/usr/bin/env bash
# R19, the Android foldable walk: fold and unfold a foldable emulator under the running app.
#
# Usage: scripts/fold-walk.sh [AVD] [OUTPUT_DIR]
#   AVD         a foldable AVD with hw.sensor.hinge=yes (env AVD, default "foldable")
#   OUTPUT_DIR  screenshots and logs (env OUT, default ${TMPDIR:-/tmp}/fold-walk)
# Environment:
#   APK            a debug APK to test (default: build the one of this checkout)
#   ANDROID_HOME   the SDK (default $HOME/Android/Sdk)
#   STEPS          which of the six steps to run (default "1 2 3 4 5 6"); the first start always runs
#   PORT           the emulator's console port (default 5590)
#   GPU            the emulator's -gpu mode (default swiftshader_indirect)
# Needs python3. The emulator is started without a window, and stopped at the end.
#
# A fold is the emulator's hinge sensor. Each change is read back: the device state, the display
# that is on and the window manager's size. Cards are known by the player's name. A card wholly under others is not in the UI dump,
# so it counts as missing.
#
# The launcher's taskbar draws the inner screen's navigation bar. After an unfold from a cover with a
# size override it sometimes keeps the cover's lower bar (24 dp for 32 dp) until the next fold, and
# the app then rightly lays the table out for a taller window (task 2943). So the override is taken
# off with time to settle, and each dump of the inner screen waits for the bar it had at the start.
#
# Exit: 0 all checks passed, 1 a check failed, 2 the emulator or a fold failed, 3 the first start
# failed, 4 the build failed.
set -uo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
AVD=${1:-${AVD:-foldable}}
OUT=${2:-${OUT:-${TMPDIR:-/tmp}/fold-walk}}
PORT=${PORT:-5590}
GPU=${GPU:-swiftshader_indirect}
export ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
export ANDROID_SERIAL=emulator-$PORT
PKG=com.code7.fandeck
# The cover of the AVD is a tall phone screen. SMALL is a flip phone's cover: 474x524 dp.
SMALL_SIZE=948x1048
SMALL_DENSITY=320
TERM_TYPED=messi
STEPS=${STEPS:-1 2 3 4 5 6}

fails=0
passes=0
started=0
emulator_pid=
mkdir -p "$OUT" || exit 2
rm -f "$OUT"/*.png "$OUT"/*.xml "$OUT"/*.tsv
work=$(mktemp -d)

pass() {
    passes=$((passes + 1))
    echo "PASS: $1"
}
fail() {
    fails=$((fails + 1))
    echo "FAIL: $1"
}
die() {
    echo "FAIL: $2"
    fails=$((fails + 1))
    exit "$1"
}

# ─── the UI dump reader ─────────────────────────────────────────────────────
cat >"$work/ui.py" <<'PY'
import re, sys
import xml.etree.ElementTree as ET

def box(node):
    return [int(v) for v in re.findall(r"-?\d+", node.get("bounds"))]

def words(node):
    return [v for n in node.iter("node") for v in (n.get("text"), n.get("content-desc")) if v]

def nodes(path):
    return list(ET.parse(path).getroot().iter("node"))

def find(path, tag):
    return next((n for n in nodes(path) if n.get("resource-id") == tag), None)

def cards(path):
    """Name, box and pin of each table card, in drawing order."""
    out = []
    for n in nodes(path):
        if re.fullmatch(r"table-card-\d+", n.get("resource-id", "")):
            desc = next((w for w in words(n) if "," in w), "?")
            out.append((desc.split(",")[0], box(n), ", pinned" in desc, n.get("resource-id")))
    return out

def area(b):
    return max(0, b[2] - b[0]) * max(0, b[3] - b[1])

def shares(found):
    """The part of each card that shows. The dump gives the bounds of what is left uncovered: a
    corner cut off shrinks them, an L-shaped rest does not, so the cards drawn later are taken off too."""
    full = max(c[1][2] - c[1][0] for c in found) * max(c[1][3] - c[1][1] for c in found)
    out = {}
    for i, (name, b, _, _) in enumerate(found):
        free = 0
        for a in range(20):
            for c in range(20):
                x, y = b[0] + (a + .5) * (b[2] - b[0]) / 20, b[1] + (c + .5) * (b[3] - b[1]) / 20
                free += not any(o[1][0] <= x < o[1][2] and o[1][1] <= y < o[1][3] for o in found[i + 1:])
        out[name] = free / 400 * area(b) / full
    return out

def problems(found):
    for p in found:
        print("      " + p)
    sys.exit(1 if found else 0)

cmd, args = sys.argv[1], sys.argv[2:]
if cmd == "center":  # file tag
    n = find(args[0], args[1])
    if n is None:
        sys.exit(1)
    b = box(n)
    print((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
elif cmd == "has":  # file tag
    sys.exit(0 if find(*args) is not None else 1)
elif cmd == "count":  # file
    print(len(cards(args[0])))
elif cmd == "name":  # file tag
    print(next((c[0] for c in cards(args[0]) if c[3] == args[1]), ""))
elif cmd == "card":  # file name: the card's box and whether it is pinned
    for c in cards(args[0]):
        if c[0] == args[1]:
            print(*c[1], int(c[2]))
            sys.exit(0)
    sys.exit(1)
elif cmd == "onscreen":  # before now width height least [prior]: every card of before is on the screen in now
    before, now = cards(args[0]), cards(args[1])
    w, h, wanted = int(args[2]), int(args[3]), float(args[4])
    found = []
    want, have = sorted(c[0] for c in before), sorted(c[0] for c in now)
    if want != have:
        found.append(f"cards missing: {sorted(set(want) - set(have))}, new: {sorted(set(have) - set(want))}")
    if not now:
        found.append("no card on the table")
        problems(found)
    full_w = max(c[1][2] - c[1][0] for c in now)
    full_h = max(c[1][3] - c[1][1] for c in now)
    showing, earlier = shares(now), shares(cards(args[5]) if len(args) > 5 else before)
    for name, b, _, _ in now:
        short_w, short_h = b[2] - b[0] < .95 * full_w, b[3] - b[1] < .95 * full_h
        if b[0] < 0 or b[1] < 0 or b[2] > w or b[3] > h or short_w and (b[0] == 0 or b[2] == w) or short_h and (b[1] == 0 or b[3] == h):
            found.append(f"{name} is cut off by the screen edge: {b} on {w}x{h}")
        if showing[name] < wanted:
            was = f"{earlier[name]:.0%}" if name in earlier else "none of it"
            found.append(f"{name} is under other cards: {showing[name]:.0%} of it shows (before the fold: {was})")
    least = min((v, k) for k, v in showing.items())
    print(f"      {len(now)} cards on {w}x{h}; least visible: {least[1]} {least[0]:.0%}")
    problems(found)
elif cmd == "samespots":  # before now: each card exactly where it was
    before = {c[0]: c for c in cards(args[0])}
    now = {c[0]: c for c in cards(args[1])}
    found = []
    if set(before) != set(now):
        found.append(f"cards missing: {sorted(set(before) - set(now))}, new: {sorted(set(now) - set(before))}")
    shared = sorted(set(before) & set(now))
    if not shared:
        problems(found + ["no card to compare"])
    for n in shared:
        a, b = before[n][1], now[n][1]
        if a != b or before[n][2] != now[n][2]:
            found.append(f"{n}: was {a} pinned={before[n][2]}, now {b} pinned={now[n][2]}")
    print(f"      largest vertical move: {max(abs(now[n][1][1] - before[n][1][1]) for n in shared)} px")
    problems(found)
elif cmd == "opencard":  # file name: the open card is this player's
    path, name = args
    found = [f"no {t}" for t in ("card-pin-button", "card-close-button") if find(path, t) is None]
    if not any(w.casefold() == name.casefold() for n in nodes(path) for w in [n.get("text", "")]):
        found.append(f"the open card does not show the name {name}")
    problems(found)
elif cmd == "year":  # file: the selected year of the open card
    for n in nodes(args[0]):
        if re.fullmatch(r"card-year-\d+", n.get("resource-id", "")) and n.get("selected") == "true":
            print(next((w for w in words(n) if re.fullmatch(r"(19|20)\d\d", w)), ""))
            sys.exit(0)
    sys.exit(1)
elif cmd == "pickyear":  # file: the tag of a year that is not selected, the second such if any
    free = [n.get("resource-id") for n in nodes(args[0])
            if re.fullmatch(r"card-year-\d+", n.get("resource-id", "")) and n.get("selected") != "true"]
    if not free:
        sys.exit(1)
    print(free[min(1, len(free) - 1)])
elif cmd == "search":  # file term keyboard-top density width: term and first result readable
    path, term = args[0], args[1]
    top, density, width = int(args[2]), int(args[3]), int(args[4])
    found = []
    field, first = find(path, "search-field"), find(path, "search-result-0")
    if field is None:
        found.append("no search field")
    else:
        b = box(field)
        if field.get("text") != term:
            found.append(f"the field reads {field.get('text')!r}, not {term!r}")
        if b[3] > top or b[2] > width or b[0] < 0:
            found.append(f"the field {b} is not whole above the keyboard (top {top})")
    if first is None:
        found.append("no first result")
    else:
        b = box(first)
        text = " / ".join(words(first))
        if term.casefold() not in text.casefold():
            found.append(f"the first result does not name the term: {text}")
        # A clipped row is reported at its clipped height, so it must be a full touch target.
        if b[3] > top or b[3] - b[1] < 48 * density / 160 or b[2] > width or b[0] < 0:
            found.append(f"the first result {b} is not whole above the keyboard (top {top})")
        print(f"      first result {b}, keyboard top {top}")
    problems(found)
PY
ui() { python3 -I "$work/ui.py" "$@"; }

# ─── device helpers ─────────────────────────────────────────────────────────
sh_() { adb shell "$@" </dev/null | tr -d '\r'; }

# "<display id> <width> <height>" of each built-in display, and whether it is on.
displays() {
    sh_ dumpsys display | grep -E '^ *DisplayDeviceInfo\{' |
        sed -nE 's/.*uniqueId="local:([0-9]+)", ([0-9]+) x ([0-9]+),.* state (ON|OFF),.*/\1 \2 \3 \4/p' | sort -u
}

# posture ANGLE: fold to it and read it back. Sets DISPLAY_ID, WIDTH, HEIGHT, DENSITY.
posture() {
    local angle=$1 state want got i
    case $angle in
        0) state=0 want=$COVER ;;
        90) state=1 want=$INNER ;;
        *) state=2 want=$INNER ;;
    esac
    adb emu sensor set hinge-angle0 "$angle" >/dev/null || die 2 "the console refused hinge angle $angle"
    for i in $(seq 40); do
        got=$(displays | awk '$4 == "ON" { print $1, $2, $3 }')
        if [ "$(sh_ cmd device_state print-state)" = "$state" ] && [ "$got" = "$want" ] &&
            [[ $(sh_ wm size) == *"Physical size: $(cut -d' ' -f2 <<<"$want")x$(cut -d' ' -f3 <<<"$want")"* ]]; then
            read -r DISPLAY_ID WIDTH HEIGHT <<<"$got"
            DENSITY=$(sh_ wm density | awk 'END { print $NF }')
            echo "  fold: hinge $angle -> device state $state, display ${WIDTH}x$HEIGHT on"
            return 0
        fi
        sleep 0.5
    done
    die 2 "hinge $angle: device state $(sh_ cmd device_state print-state), display on '$got', $(sh_ wm size | head -1), wanted state $state and '$want'"
}

# The height of the navigation bar on the display that is on, in pixels.
bar() {
    sh_ dumpsys window | grep -m1 -oE 'type=navigationBars frame=\[[0-9,]+\]\[[0-9,]+\]' |
        sed -E 's/.*\[[0-9]+,([0-9]+)\]\[[0-9]+,([0-9]+)\]/\1 \2/' | awk '{ print $2 - $1 }'
}

wait_bar() { # seconds
    local i
    for i in $(seq "$1"); do
        [ "$(bar)" = "$INNER_BAR" ] && return 0
        sleep 1
    done
    return 1
}

restart_launcher() {
    local home
    home=$(sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)
    sh_ am force-stop "${home%%/*}"
    sleep 3
}

# The inner screen's navigation bar as at the start: see the top of this file.
own_bar() {
    [ "$WIDTH $HEIGHT" = "${INNER#* }" ] || return 0
    wait_bar 5 && return 0
    echo "  (the taskbar kept a $(bar) px bar for $INNER_BAR px: restarting the launcher)"
    restart_launcher
    wait_bar 20 || fail "the inner navigation bar stays $(bar) px, not $INNER_BAR px"
}

# The dump of the current screen, retried: the app may be busy or between two windows.
dump() {
    local i
    for i in 1 2 3 4 5; do
        adb shell rm -f /sdcard/fold-walk.xml </dev/null
        adb shell uiautomator dump /sdcard/fold-walk.xml </dev/null >/dev/null 2>&1
        adb exec-out cat /sdcard/fold-walk.xml </dev/null >"$1" 2>/dev/null
        grep -q '</hierarchy>' "$1" && return 0
        sleep 1
    done
    return 1
}

# settle FILE: dump until two dumps in a row are the same and as wide as the screen.
settle() {
    local i
    rm -f "$work/last"
    for i in $(seq 15); do
        if dump "$1" && grep -q "bounds=\"\[0,0\]\[$WIDTH,$HEIGHT\]\"" "$1"; then
            cmp -s "$1" "$work/last" && return 0
            cp "$1" "$work/last"
        fi
        sleep 1
    done
    echo "  (the screen did not settle)"
    return 1
}

# No "| grep -q" on adb: with pipefail, grep leaving early fails the pipe.
front() { [[ $(sh_ dumpsys activity activities | grep 'topResumedActivity') == *"$PKG/"* ]]; }

# state NAME: settle, keep the dump and a picture of the display that is on. Sets UI.
state() {
    UI=$OUT/$1.xml
    own_bar
    settle "$UI" || fail "$1: the screen never settled at ${WIDTH}x$HEIGHT"
    adb exec-out screencap -d "$DISPLAY_ID" -p </dev/null >"$OUT/$1.png"
    front || fail "$1: FanDeck is not in front"
}

# cover small|native: fold shut, on the cover as it is or at a flip phone's size.
cover() {
    posture 0
    if [ "$1" = small ]; then
        sh_ wm size $SMALL_SIZE
        sh_ wm density $SMALL_DENSITY
        [[ $(sh_ wm size) == *"Override size: $SMALL_SIZE"* ]] || die 2 "the cover did not take $SMALL_SIZE"
        WIDTH=${SMALL_SIZE%x*} HEIGHT=${SMALL_SIZE#*x} DENSITY=$SMALL_DENSITY
        echo "  cover override: $SMALL_SIZE at density $SMALL_DENSITY (474x524 dp)"
    fi
}

# open_to ANGLE: an override belongs to the display it was set on, so take it off before leaving.
open_to() {
    local override
    override=$(sh_ wm size)
    sh_ wm size reset
    sh_ wm density reset
    # Unfolding while the taskbar still follows the reset is what leaves its bar behind.
    [[ $override != *"Override size"* ]] || sleep 5
    posture "$1"
}

tap_xy() { adb shell input tap "$1" "$2" </dev/null; }

# tap TAG: dump, then tap the middle of the tagged node.
tap() {
    local xy
    dump "$work/tap.xml" && xy=$(ui center "$work/tap.xml" "$1") || {
        fail "nothing to tap: $1"
        return 1
    }
    # shellcheck disable=SC2086
    tap_xy $xy
    sleep 1
}

wait_for() { # tag, seconds
    local i
    for i in $(seq "$2"); do
        dump "$work/wait.xml" && ui has "$work/wait.xml" "$1" && return 0
        sleep 1
    done
    return 1
}

# Back until the bare table shows: no open card, no search.
to_table() {
    local i
    for i in 1 2 3 4 5 6; do
        dump "$work/table.xml" &&
            ui has "$work/table.xml" table-search-button &&
            ! ui has "$work/table.xml" card-pin-button && return 0
        adb shell input keyevent 4 </dev/null
        sleep 2
    done
    fail "could not get back to the table"
    return 1
}

# Are the two dumps' tables the same and on screen? A card may not show less than the given part of
# itself (default a quarter); 0 where the cards lie as on the flat screen, which samespots proves.
check_cards() { # label before now [least] [the screen just before, where that is not "before"]
    if ui onscreen "$2" "$3" "$WIDTH" "$HEIGHT" "${4:-0.25}" ${5:+"$5"}; then pass "$1: the same cards, all on screen"; else fail "$1: cards"; fi
}
check_spots() { # label before now
    if ui samespots "$2" "$3"; then pass "$1: every card where it was"; else fail "$1: cards moved"; fi
}
check_card_open() { # label name year
    local year
    year=$(ui year "$UI") || year=none
    if ui opencard "$UI" "$2" && [ "$year" = "$3" ]; then
        pass "$1: $2 open, year $3 selected"
    else
        fail "$1: wanted $2 open with $3 selected, selected year: $year"
    fi
}
check_search() { # label
    local top shown
    top=$(sh_ dumpsys window | grep -oE 'type=ime frame=\[0,[0-9]+\]\[[0-9]+,[0-9]+\] [^ ]*.* visible=true' |
        head -1 | sed -E 's/.*type=ime frame=\[0,([0-9]+)\].*/\1/')
    shown=$(sh_ dumpsys input_method | grep -c 'mInputShown=true')
    if [ -z "$top" ] || [ "$shown" = 0 ]; then
        fail "$1: the keyboard is not open"
        top=$HEIGHT
    fi
    if ui search "$UI" $TERM_TYPED "$top" "$DENSITY" "$WIDTH"; then
        pass "$1: term and first result readable, keyboard top $top"
    else
        fail "$1: search"
    fi
}

# ─── cleanup: overrides off both displays, emulator stopped ─────────────────
cleanup() {
    local code=$?
    trap - EXIT
    if [ "$started" = 1 ]; then
        adb shell wm size reset </dev/null >/dev/null 2>&1
        adb shell wm density reset </dev/null >/dev/null 2>&1
        adb emu sensor set hinge-angle0 0 >/dev/null 2>&1
        sleep 3
        adb shell wm size reset </dev/null >/dev/null 2>&1
        adb shell wm density reset </dev/null >/dev/null 2>&1
        echo "cover: $(sh_ wm size | tr '\n' ' ')$(sh_ wm density | tr '\n' ' ')"
        adb emu sensor set hinge-angle0 180 >/dev/null 2>&1
        sleep 3
        adb shell wm size reset </dev/null >/dev/null 2>&1
        adb shell wm density reset </dev/null >/dev/null 2>&1
        echo "inner: $(sh_ wm size | tr '\n' ' ')$(sh_ wm density | tr '\n' ' ')"
        adb shell cmd connectivity airplane-mode disable </dev/null >/dev/null 2>&1
        adb logcat -b crash -d </dev/null >"$OUT/crash.log" 2>/dev/null
        adb emu kill >/dev/null 2>&1
        for _ in $(seq 30); do
            kill -0 "$emulator_pid" 2>/dev/null || break
            sleep 1
        done
        kill "$emulator_pid" 2>/dev/null
        # adb lists it a little longer, and a walk started now would find it running.
        for _ in $(seq 30); do
            [[ $(adb devices) == *"$ANDROID_SERIAL"$'\t'* ]] || break
            sleep 1
        done
        echo "emulator stopped"
    fi
    rm -rf "$work"
    echo "=== $passes passed, $fails failed; ${SECONDS}s; pictures and dumps in $OUT"
    [ "$code" = 0 ] && [ "$fails" -gt 0 ] && code=1
    echo "exit $code"
    exit "$code"
}
trap cleanup EXIT

# ─── build, boot, first start ───────────────────────────────────────────────
echo "=== fold-walk: steps $STEPS, AVD $AVD, commit $(git -C "$root" rev-parse --short HEAD 2>/dev/null)"
if [ -z "${APK:-}" ]; then
    echo "=== building"
    (cd "$root" && ./gradlew --no-daemon -q -Dorg.gradle.jvmargs=-Xmx3g :app:assembleDebug) >"$OUT/build.log" 2>&1 || {
        tail -20 "$OUT/build.log"
        die 4 "build"
    }
    APK=$root/app/build/outputs/apk/debug/app-debug.apk
fi
[ -f "$APK" ] || die 4 "no APK at $APK"
command -v python3 >/dev/null || die 2 "python3 is needed"

echo "=== booting"
[[ $(adb devices) == *"$ANDROID_SERIAL"$'\t'* ]] && die 2 "$ANDROID_SERIAL is already running: not mine to stop"
emulator -avd "$AVD" -port "$PORT" -no-window -no-audio -no-snapshot -no-boot-anim -gpu "$GPU" \
    >"$OUT/emulator.log" 2>&1 </dev/null &
emulator_pid=$!
started=1
booted=
for _ in $(seq 100); do
    kill -0 "$emulator_pid" 2>/dev/null || break
    [ "$(timeout 5 adb shell getprop sys.boot_completed 2>/dev/null </dev/null | tr -d '\r')" = 1 ] && booted=1 && break
    sleep 3
done
[ -n "$booted" ] || {
    tail -5 "$OUT/emulator.log"
    die 2 "the emulator did not boot"
}
# The launcher and its services come up a little after the boot flag.
for _ in $(seq 30); do
    [[ $(sh_ cmd device_state print-state 2>/dev/null) == [0-9] && $(sh_ pm path android) == *package:* ]] && break
    sleep 2
done

# The smaller built-in display is the cover.
both=$(displays | awk '{ print $2 * $3, $1, $2, $3 }' | sort -n)
[ "$(wc -l <<<"$both")" = 2 ] || die 2 "not a foldable: $(wc -l <<<"$both") built-in display(s)"
COVER=$(head -1 <<<"$both" | cut -d' ' -f2-)
INNER=$(tail -1 <<<"$both" | cut -d' ' -f2-)
echo "cover ${COVER#* }, inner ${INNER#* }"
sh_ svc power stayon true
# Take off overrides an interrupted run may have left, on both displays.
posture 0
open_to 180
restart_launcher # a taskbar made for this screen, to measure its bar
# A slow host needs more than the launcher restart's 3 s to draw its taskbar again.
for _ in $(seq 60); do
    INNER_BAR=$(bar)
    [ "${INNER_BAR:-0}" -gt 0 ] && break
    sleep 2
done
[ "${INNER_BAR:-0}" -gt 0 ] || die 2 "no navigation bar on the inner screen"
echo "inner navigation bar: $INNER_BAR px"

adb uninstall $PKG </dev/null >/dev/null 2>&1
adb install -r "$APK" </dev/null >"$work/install" 2>&1 || die 3 "install: $(tail -2 "$work/install")"
sh_ pm grant $PKG android.permission.POST_NOTIFICATIONS
sh_ cmd connectivity airplane-mode enable # bundled data only
adb logcat -b crash -c </dev/null
sh_ am start -W -n $PKG/.MainActivity >/dev/null
wait_for sport-picker-start 40 || die 3 "first start: no sport picker"
for sport in cricket basketball tennis baseball american_football; do
    tap "sport-tile-$sport" || die 3 "first start: no tile for $sport"
done
dump "$work/picker.xml"
grep -q 'Start with 1 sport' "$work/picker.xml" || die 3 "first start: the other five sports are not all off"
tap sport-picker-start || die 3 "first start: no start button"
wait_for table-card-9 40 || die 3 "first start: no table"
sleep 5 # the deal flies in
pass "first start: sports picker passed, table dealt"

# ─── 1. the table ───────────────────────────────────────────────────────────
if [[ " $STEPS " == *" 1 "* ]]; then
    echo "=== 1. table: inner, cover, inner"
    for kind in native small; do
        open_to 180
        state "1-$kind-inner"
        before=$UI
        check_cards "1 $kind, inner" "$before" "$before"
        cover $kind
        state "1-$kind-cover"
        check_cards "1 $kind, folded" "$before" "$UI"
        open_to 180
        state "1-$kind-inner-again"
        check_cards "1 $kind, unfolded" "$before" "$UI"
        check_spots "1 $kind, unfolded" "$before" "$UI"
    done
fi

# ─── 2. open card with a year ───────────────────────────────────────────────
if [[ " $STEPS " == *" 2 "* ]]; then
    echo "=== 2. open card with a selected year"
    for kind in native small; do
        open_to 180
        to_table
        dump "$work/t.xml"
        name=$(ui name "$work/t.xml" table-card-3)
        tap table-card-3 && wait_for card-pin-button 15 || fail "2 $kind: the card did not open"
        state "2-$kind-inner-opened"
        if tag=$(ui pickyear "$UI"); then tap "$tag"; else fail "2 $kind: no year to select"; fi
        sleep 2
        state "2-$kind-inner"
        year=$(ui year "$UI") || year=none
        check_card_open "2 $kind, inner" "$name" "$year"
        [ "$year" != none ] || fail "2 $kind: no year is selected"
        cover $kind
        state "2-$kind-cover"
        check_card_open "2 $kind, folded" "$name" "$year"
        open_to 180
        state "2-$kind-inner-again"
        check_card_open "2 $kind, unfolded" "$name" "$year"
        tap card-close-button
        sleep 2
    done
fi

# ─── 3. moved pins ──────────────────────────────────────────────────────────
if [[ " $STEPS " == *" 3 "* ]]; then
    echo "=== 3. four pinned cards dragged by hand"
    open_to 180
    to_table
    dump "$work/t.xml"
    dealt=$OUT/3-dealt.xml # a drop may bury a card whole: the names are taken before the drags
    dump "$dealt"
    pins=()
    for i in 0 1 2 3; do pins+=("$(ui name "$work/t.xml" "table-card-$i")"); done
    for name in "${pins[@]}"; do
        dump "$work/t.xml"
        if ! spot=$(ui card "$work/t.xml" "$name"); then
            fail "3: $name is not on the table to pin"
            continue
        fi
        read -r x1 y1 x2 y2 _ <<<"$spot"
        x=$(((x1 + x2) / 2)) y=$(((y1 + y2) / 2))
        adb shell input swipe $x $y $x $y 1800 </dev/null # a hold pins
        sleep 3
        dump "$work/t.xml"
        spot=$(ui card "$work/t.xml" "$name") && [ "${spot##* }" = 1 ] && pass "3: $name pinned by a hold" ||
            fail "3: $name is not pinned after a hold"
    done
    # Where each pin is dragged, in percent of the inner screen.
    targets=("8 72" "36 46" "63 74" "91 47")
    for i in 0 1 2 3; do
        name=${pins[$i]}
        dump "$work/t.xml"
        spot=$(ui card "$work/t.xml" "$name") || {
            fail "3: $name is not on the table to drag"
            continue
        }
        read -r x1 y1 x2 y2 _ <<<"$spot"
        read -r px py <<<"${targets[$i]}"
        adb shell input swipe $(((x1 + x2) / 2)) $(((y1 + y2) / 2)) $((WIDTH * px / 100)) $((HEIGHT * py / 100)) 700 </dev/null
        sleep 2
        dump "$work/t.xml"
        after=$(ui card "$work/t.xml" "$name") || after=$spot
        read -r ax ay _ <<<"$after"
        dx=$((ax - x1)) dy=$((ay - y1))
        if [ $((dx * dx + dy * dy)) -gt 10000 ]; then
            pass "3: $name dragged from $x1,$y1 to $ax,$ay"
        else
            fail "3: $name did not move ($x1,$y1 to $ax,$ay)"
        fi
    done
    state 3-inner
    moved=$UI
    for kind in native small; do
        cover $kind
        state "3-$kind-cover"
        check_cards "3 $kind, folded" "$dealt" "$UI" 0.25 "$moved"
        for name in "${pins[@]}"; do
            spot=$(ui card "$UI" "$name") && [ "${spot##* }" = 1 ] || fail "3 $kind, folded: $name is not there as a pin"
        done
        open_to 180
        state "3-$kind-inner-again"
        check_spots "3 $kind, unfolded" "$moved" "$UI"
    done
fi

# ─── 4. search with the keyboard open ───────────────────────────────────────
if [[ " $STEPS " == *" 4 "* ]]; then
    echo "=== 4. search with a typed term, cover at 474x524 dp"
    open_to 180
    to_table
    tap table-search-button && wait_for search-field 10 || fail "4: search did not open"
    adb shell input text $TERM_TYPED </dev/null
    wait_for search-result-0 20 || fail "4: no result for $TERM_TYPED"
    state 4-inner
    check_search "4, inner"
    cover small
    state 4-small-cover
    check_search "4, folded"
    open_to 180
    state 4-inner-again
    check_search "4, unfolded"
    cover small
    state 4-small-cover-again
    check_search "4, folded again"
    tap search-result-0 && wait_for card-pin-button 15 || fail "4, folded: the result did not open"
    state 4-small-cover-result
    ui opencard "$UI" "Lionel Messi" && pass "4, folded: the result opens" || fail "4, folded: wrong card from the result"
    open_to 180
    state 4-inner-result
    ui opencard "$UI" "Lionel Messi" && pass "4, unfolded: the opened result stays" || fail "4, unfolded: the card is lost"
    tap card-close-button
    sleep 2
    to_table
    tap table-search-button && wait_for search-field 10 || fail "4: search did not open again"
    adb shell input text $TERM_TYPED </dev/null # the field may still hold the term
    wait_for search-result-0 20 || fail "4: no result on the second search"
    tap search-result-0 && wait_for card-pin-button 15 || fail "4, inner: the result did not open"
    state 4-inner-result-2
    ui has "$UI" card-pin-button && pass "4, inner: a result opens" || fail "4, inner: no card from the result"
    tap card-close-button
    sleep 2
fi

# ─── 5. half-folded ─────────────────────────────────────────────────────────
if [[ " $STEPS " == *" 5 "* ]]; then
    echo "=== 5. half-folded"
    open_to 180
    to_table
    state 5-inner
    flat=$UI
    usable() { # label file-name
        state "$2"
        check_cards "$1" "$flat" "$UI" 0
        check_spots "$1" "$flat" "$UI"
        for tag in table-deck table-search-button table-overflow-button; do
            ui has "$UI" $tag || fail "$1: no $tag"
        done
        local name
        name=$(ui name "$UI" table-card-10)
        tap table-card-10 && wait_for card-pin-button 15 || fail "$1: a card does not open"
        state "$2-card"
        ui opencard "$UI" "$name" && pass "$1: $name opens" || fail "$1: the card of $name is not usable"
        tap card-close-button
        sleep 2
    }
    posture 90
    usable "5, half from open" 5-half-from-open
    posture 180
    state 5-open-again
    check_spots "5, open again" "$flat" "$UI"
    posture 0
    posture 90
    usable "5, half from shut" 5-half-from-shut
    posture 180
fi

# ─── 6. five quick changes ──────────────────────────────────────────────────
if [[ " $STEPS " == *" 6 "* ]]; then
    echo "=== 6. five quick changes"
    to_table
    state 6-before
    before=$UI
    pid=$(sh_ pidof $PKG)
    for i in 1 2 3 4 5; do
        posture 0
        posture 180
    done
    state 6-after
    check_cards "6: no new deal" "$before" "$UI" 0
    check_spots "6" "$before" "$UI"
    [ -n "$pid" ] && [ "$(sh_ pidof $PKG)" = "$pid" ] && pass "6: the same process ($pid)" ||
        fail "6: the process changed: $pid, now $(sh_ pidof $PKG)"
fi

crashes=$(adb logcat -b crash -d </dev/null | grep -c "$PKG")
[ "$crashes" = 0 ] && pass "no crash of $PKG in the whole walk" || fail "$crashes crash log lines of $PKG (crash.log)"
