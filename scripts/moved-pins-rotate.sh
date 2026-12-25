#!/usr/bin/env bash
# R17, the Android rotation check: rotating with moved pins loses no card and deals none.
# Run it on the table .maestro/r17-moved-pins.yaml leaves behind (or any table with a moved pin):
#   scripts/moved-pins-rotate.sh
# A card is known by its tag (table-card-N) and spoken name. A card that lies wholly under others is
# not in the UI dump, so in landscape a tag may be missing; it must be back, unchanged, in portrait.
set -euo pipefail

work=$(mktemp -d)
auto=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
restore() {
    adb shell settings put system user_rotation 0
    adb shell settings put system accelerometer_rotation "$auto"
    rm -rf "$work"
}
trap restore EXIT

# One line per card: "<index>|<spoken name>|<bounds of the tagged node>".
cards() {
    adb shell rm -f /sdcard/fandeck-ui.xml
    adb shell uiautomator dump /sdcard/fandeck-ui.xml >/dev/null
    adb exec-out cat /sdcard/fandeck-ui.xml |
        sed 's/<node /\n<node /g' |
        awk -F'"' '
            { for (i = 1; i < NF; i += 2) { key = $i; sub(/.* /, "", key); attr[key] = $(i + 1) } }
            attr["resource-id="] ~ /^table-card-[0-9]+$/ {
                card = attr["resource-id="]; sub(/table-card-/, "", card); bounds = attr["bounds="]; next
            }
            card != "" { print card "|" attr["content-desc="] "|" bounds; card = "" }' |
        sort -n
}
turn() {
    adb shell settings put system user_rotation "$1"
    sleep 8
}
fail() {
    echo "FAIL: $1"
    echo "--- before"; cat "$work/before"
    echo "--- now"; cat "$2"
    exit 1
}

adb shell settings put system accelerometer_rotation 0
turn 0
cards >"$work/before"
grep -q ', pinned' "$work/before" || fail "no pinned card on the table" "$work/before"

turn 1
cards >"$work/landscape"
# Every card that shows in landscape is the one that carried that tag before: nothing was dealt.
# A tag that was covered in portrait may show now; only a tag seen before may not change its card.
changed=$(awk -F'|' 'NR == FNR { name[$1] = $2; next } $1 in name && name[$1] != $2' "$work/before" "$work/landscape")
[ -z "$changed" ] || fail "another card carries a tag after the rotation (a new deal?)" "$work/landscape"
last=$(tail -1 "$work/before" | cut -d'|' -f1)
[ "$(tail -1 "$work/landscape" | cut -d'|' -f1)" = "$last" ] || fail "the last card, $last, is not the last in landscape" "$work/landscape"

turn 0
cards >"$work/after"
diff <(cut -d'|' -f1,2 "$work/before") <(cut -d'|' -f1,2 "$work/after") >/dev/null ||
    fail "the cards differ after rotating back" "$work/after"

echo "PASS: $(wc -l <"$work/before") cards in portrait, $(wc -l <"$work/landscape") seen in landscape, the same ones back in portrait"
