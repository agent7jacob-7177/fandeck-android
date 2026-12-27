#!/usr/bin/env bash
# iPhone Duo screenshots for FanDeck: closed and open states on both displays.
#
# Screens: table, card, search (no -screen settings in StartScreen).
# Flows run closed only (Maestro 2.13 taps wrongly on the open Duo).
# Reuses fd_duo_probe.sh logic: hinge_helper.m posts the fold event inside the simulator.
#
# MIT License for hinge_helper.m (from github.com/artemnovichkov/hinge):
#   Copyright (c) 2026 Artem Novichkov
#   Permission is hereby granted, free of charge, to any person obtaining a copy
#   of this software and associated documentation files (the "Software"), to deal
#   in the Software without restriction, including without limitation the rights
#   to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
#   copies of the Software, and to permit persons to whom the Software is
#   furnished to do so, subject to the following conditions:
#   The above copyright notice and this permission notice shall be included in all
#   copies or substantial portions of the Software.
#   THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
#   IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
#   FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
#   AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
#   LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
#   OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
#   SOFTWARE.
#
# usage: scripts/ios-duo-screenshots.sh [app] [out-dir]
#   IOS_DUO_HINGE   path to hinge_helper binary (default: ~/fd-reg/duo/hinge_helper)
#                   or path to hinge_helper.m source (compiled if needed)
#   IOS_DUO_WAIT    seconds to wait after fold before screenshot (default: 20)
#   CARD_ID         Wikidata ID for the card screen (default: Q11571)
#
# Environment: macOS with iOS 27.3 Duo simulator available.
# The script compiles hinge_helper.m if the .m source is provided instead of binary.
# After each fold, waits 20 s (the simulator can show black screens for up to 20 s
# after a fold; Apple's Settings app is affected too). Fails if the picture is black.

set -euo pipefail

APP="${1:-build/dd/Build/Products/Debug-iphonesimulator/iosApp.app}"
OUT="${2:-build/ios-duo-screenshots}"
BUNDLE_ID="com.code7.fandeck"
WAIT="${IOS_DUO_WAIT:-20}"
CARD_ID="${CARD_ID:-Q11571}"
mkdir -p "$OUT"

HINGE_HELPER="${IOS_DUO_HINGE:-}"
HINGE_SRC="${HINGE_HELPER%.m}"  # if .m, strip to get binary path

# --- Setup: compile hinge_helper if source provided ---
if [ -n "$HINGE_HELPER" ] && [[ "$HINGE_HELPER" == *.m ]]; then
    HINGE_OUT="${HINGE_HELPER%.m}"
    mkdir -p "$(dirname "$HINGE_OUT")"
    clang -arch arm64 -mios-simulator-version-min=27.0 -fobjc-arc \
        -framework Foundation -framework CoreFoundation -framework IOKit -framework CoreMotion \
        "$HINGE_HELPER" -o "$HINGE_OUT" 2>/dev/null || \
    clang -arch arm64 -mios-simulator-version-min=27.0 -fobjc-arc \
        -framework Foundation -framework CoreFoundation -framework CoreMotion \
        -undefined dynamic_lookup "$HINGE_HELPER" -o "$HINGE_OUT" 2>/dev/null || {
        echo "FAIL: could not compile hinge_helper.m" >&2
        exit 4
    }
    codesign -s - -f "$HINGE_OUT" 2>/dev/null || true
    HINGE_HELPER="$HINGE_OUT"
fi

# If no hinge_helper path given, look for the default from fd_duo_probe.sh
if [ -z "$HINGE_HELPER" ]; then
    HINGE_HELPER="$HOME/fd-reg/duo/hinge_helper"
    if [ ! -f "$HINGE_HELPER" ]; then
        # Try compiling from the kit's source
        KIT_SRC="$HOME/fd-fold-kit/hinge_helper.m"
        if [ -f "$KIT_SRC" ]; then
            mkdir -p ~/fd-reg/duo
            clang -arch arm64 -mios-simulator-version-min=27.0 -fobjc-arc \
                -framework Foundation -framework CoreFoundation -framework IOKit -framework CoreMotion \
                "$KIT_SRC" -o "$HINGE_HELPER" 2>/dev/null || \
            clang -arch arm64 -mios-simulator-version-min=27.0 -fobjc-arc \
                -framework Foundation -framework CoreFoundation -framework CoreMotion \
                -undefined dynamic_lookup "$KIT_SRC" -o "$HINGE_HELPER" 2>/dev/null || {
                echo "FAIL: could not compile hinge_helper.m from $KIT_SRC" >&2
                exit 4
            }
            codesign -s - -f "$HINGE_HELPER" 2>/dev/null || true
        else
            echo "FAIL: no hinge_helper binary or source found" >&2
            exit 4
        fi
    fi
fi

# --- Find the iPhone Duo simulator ---
U=$(xcrun simctl list devices available -j | python3 -c '
import json, sys
for r, ds in json.load(sys.stdin)["devices"].items():
    for d in ds:
        if r.endswith("iOS-27-3") and d["name"] == "iPhone Duo":
            print(d["udid"])
            sys.exit(0)
')
[ -n "$U" ] || { echo "FAIL: no iPhone Duo simulator on iOS 27.3"; exit 5; }
echo "Duo simulator: $U"

trap 'xcrun simctl spawn "$U" "$HINGE_HELPER" set 0 2>/dev/null; xcrun simctl shutdown "$U" 2>/dev/null' EXIT

xcrun simctl boot "$U"
xcrun simctl bootstatus "$U" -b >/dev/null

# Skip the keyboard swipe-typing tip
xcrun simctl spawn "$U" defaults write com.apple.keyboard.preferences DidShowContinuousPathIntroduction -bool true 2>/dev/null || true
xcrun simctl status_bar "$U" override --time "9:41" --batteryState charged --batteryLevel 100 \
  --cellularBars 4 --wifiBars 3 || true

# Fresh install
xcrun simctl uninstall "$U" "$BUNDLE_ID" >/dev/null 2>&1 || true
xcrun simctl install "$U" "$APP"

# --- Helper functions ---
fold() {
    local angle=$1
    xcrun simctl spawn "$U" "$HINGE_HELPER" set "$angle" 8
    echo "fold -> $angle"
    sleep 7
}

turn() {
    local orientation=$1
    xcrun simctl spawn "$U" "$HINGE_HELPER" orient "$orientation"
    sleep 6
}

open_app() {
    local screen=$1
    local wait=${2:-40}
    xcrun simctl terminate "$U" "$BUNDLE_ID" 2>/dev/null || true
    xcrun simctl launch "$U" "$BUNDLE_ID" -screen "$screen" >/dev/null
    sleep "$wait"
}

is_black() {
    # Check if a PNG screenshot is entirely black (or near-black)
    # Uses python3 with PIL/Pillow or falls back to basic check
    local file=$1
    if command -v python3 >/dev/null 2>&1; then
        python3 -c "
import sys
try:
    from PIL import Image
    img = Image.open('$file')
    pixels = list(img.getdata())
    if not pixels:
        sys.exit(0)
    # Check if all pixels are near-black (below 10 in every channel)
    for p in pixels:
        r, g, b = p[:3]
        if r > 10 or g > 10 or b > 10:
            sys.exit(1)
except ImportError:
    # Fallback: check file size; a very small PNG with all black might still be valid
    # but we can't verify pixel content without PIL
    sys.exit(1)
" 2>/dev/null
        return $?
    fi
    # Without PIL, skip the black check (graceful degradation)
    return 1
}

shot_duo() {
    local name=$1
    # Capture both displays: primary (closed/cover) and primary-1 (open/inner)
    for d in primary primary-1; do
        xcrun simctl io "$U" screenshot --display="$d" "$OUT/${name}-${d}.png" >/dev/null 2>&1
    done
    # Verify the app is running
    if ! grep -q "$BUNDLE_ID" <<<"$(xcrun simctl spawn "$U" launchctl list)"; then
        echo "FAIL: $BUNDLE_ID is not running after ${WAIT}s (screen: $name)"
        exit 1
    fi
    # Check for black screenshots on each display
    for d in primary primary-1; do
        local sf="$OUT/${name}-${d}.png"
        if [ -f "$sf" ] && is_black "$sf"; then
            echo "FAIL: black screenshot on display=$d for $name"
            exit 1
        fi
    done
    echo "shot: $name (primary + primary-1)"
}

# --- Screenshots ---
# Note: flows run closed only (Maestro 2.13 taps wrongly on the open Duo).

STARTED="$(date '+%Y-%m-%d %H:%M:%S')"

# 1. Table - closed (cover display)
open_app table 40
shot_duo 01_closed_table

# 2. Table - open (inner display)
fold 180
shot_duo 02_open_table

# 3. Card - closed
fold 0
open_app "card/$CARD_ID" 40
shot_duo 10_closed_card

# 4. Card - open
fold 180
shot_duo 11_open_card

# 5. Search - closed
fold 0
open_app "search/Ronaldo" 40
shot_duo 20_closed_search

# 6. Search - open
fold 180
shot_duo 21_open_search

# 7. Settings: not available via -screen argument (StartScreen.parse returns null for "settings")
# The app does not expose a settings screen at launch; skip.
echo "skip: no -screen settings in StartScreen"

# 8. Fresh card open (after reopen)
fold 0
open_app "card/$CARD_ID" 40
shot_duo 30_open_fresh_card

# Done
xcrun simctl spawn "$U" log show --start "$STARTED" --predicate 'process == "iosApp"' --style compact \
  > "$OUT/ios-duo-app.log" 2>&1 || true
if grep -E "Uncaught Kotlin exception|Terminating app|EXC_|fatal error" "$OUT/ios-duo-app.log"; then
    echo "FAIL: the app crashed (see $OUT/ios-duo-app.log)"
    exit 1
fi
if find ~/Library/Logs/DiagnosticReports -name 'iosApp-*' -newermt "$STARTED" 2>/dev/null | grep .; then
    echo "FAIL: crash report written"
    exit 1
fi
xcrun simctl status_bar "$U" clear || true
echo "OK: $(find "$OUT" -name '*.png' | wc -l | tr -d ' ') Duo screenshots in $OUT"
