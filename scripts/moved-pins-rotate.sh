#!/bin/bash
# R17, the Android rotation check: rotating with moved pins loses no card and deals none.
# Run it on the table .maestro/r17-moved-pins.yaml leaves behind (or any table with a moved pin):
#   scripts/moved-pins-rotate.sh
#   scripts/moved-pins-rotate.sh --compare BEFORE.xml AFTER.xml   # two saved UI dumps, no device
# Environment:
#   OUT     a directory to keep the three UI dumps in (default: they are removed)
#   SLIVER  the share of a card, in percent, under which it may be covered on the way back (default 15)
#   NEAR    how far, in pixels, a card may lie from where it was (default 4)
# Needs python3. A card is known by its tag (table-card-N) and spoken name. A card that lies wholly
# under others is not in the UI dump. So after rotating back:
#   - every card seen before is there, under the same name, within NEAR pixels of its place (a side
#     that a neighbour's face covers may be trimmed: the dump cuts the box there);
#   - a card only seen after was covered before: its player must not be on the table already;
#   - a card that showed less than SLIVER percent before may be covered now. That is reported.
# In landscape a tag may be missing; a tag seen before must not carry another card.
set -euo pipefail

work=$(mktemp -d)
auto=
restore() {
    if [ -n "$auto" ]; then
        adb shell settings put system user_rotation 0
        adb shell settings put system accelerometer_rotation "$auto"
    fi
    rm -rf "$work"
}
trap restore EXIT

cat >"$work/compare.py" <<'PY'
import re, sys
import xml.etree.ElementTree as ET

def cards(path):
    """Tag number, spoken name and box of each table card, in drawing order."""
    out = []
    for n in ET.parse(path).getroot().iter("node"):
        tag = re.fullmatch(r"table-card-(\d+)", n.get("resource-id", ""))
        if tag:
            words = [v for m in n.iter("node") for v in (m.get("text"), m.get("content-desc")) if v]
            box = [int(v) for v in re.findall(r"-?\d+", n.get("bounds"))]
            out.append((int(tag[1]), next((w for w in words if "," in w), "?"), box))
    return out

def faces(path):
    """The boxes of everything inside each card, by tag: the card as drawn, turned by its tilt."""
    out = {}
    for n in ET.parse(path).getroot().iter("node"):
        tag = re.fullmatch(r"table-card-(\d+)", n.get("resource-id", ""))
        if tag:
            out[int(tag[1])] = [[int(v) for v in re.findall(r"-?\d+", m.get("bounds"))] for m in n.iter("node") if m is not n]
    return out

def stayed(tag, was, now, was_faces, now_faces, near):
    """
    Whether the card is where it was. The dump trims a card's box where another card covers a whole
    side of it, and how far a tilted neighbour reaches changes with its tilt. So one edge may differ
    if the opposite one did not move and, in the dump with the smaller box, another card ends on it.
    """
    for edge in range(4):
        if abs(was[edge] - now[edge]) <= near:
            continue
        opposite = (edge + 2) % 4
        if abs(was[opposite] - now[opposite]) > near:
            return False
        inward = 1 if edge < 2 else -1
        small, others = (was, was_faces) if (was[edge] - now[edge]) * inward > 0 else (now, now_faces)
        low, high = (1, 3) if edge % 2 == 0 else (0, 2)
        if not any(
            abs(f[opposite] - small[edge]) <= near and f[low] <= small[low] + near and f[high] >= small[high] - near
            for other, boxes in others.items() if other != tag
            for f in boxes
        ):
            return False
    return True

def shares(found):
    """The part of each card that shows, as in fold-walk.sh: by tag."""
    full = max(b[2] - b[0] for _, _, b in found) * max(b[3] - b[1] for _, _, b in found)
    out = {}
    for i, (tag, _, b) in enumerate(found):
        free = 0
        for a in range(20):
            for c in range(20):
                x, y = b[0] + (a + .5) * (b[2] - b[0]) / 20, b[1] + (c + .5) * (b[3] - b[1]) / 20
                free += not any(o[0] <= x < o[2] and o[1] <= y < o[3] for _, _, o in found[i + 1:])
        out[tag] = 100 * free / 400 * (b[2] - b[0]) * (b[3] - b[1]) / full
    return out

def player(name):
    return name.split(",")[0]

def fail(found):
    for line in found:
        print("FAIL: " + line)
    if found:
        sys.exit(1)

mode, before = sys.argv[1], cards(sys.argv[2])
now = cards(sys.argv[3]) if len(sys.argv) > 3 else []
if mode == "pinned":
    fail([] if any(", pinned" in name for _, name, _ in before) else ["no pinned card on the table"])
elif mode == "landscape":
    names = {tag: name for tag, name, _ in before}
    found = [f"tag {t} carried {names[t]!r}, now {n!r} (a new deal?)" for t, n, _ in now if t in names and names[t] != n]
    last = max(names)
    if not now or max(t for t, _, _ in now) != last:
        found.append(f"the last card, tag {last}, is not the last in landscape")
    fail(found)
    print(len(now))
else:
    sliver, near = float(sys.argv[4]), int(sys.argv[5])
    after = {tag: (name, box) for tag, name, box in now}
    showed = shares(before)
    was_faces, now_faces = faces(sys.argv[2]), faces(sys.argv[3])
    found = []
    for tag, name, box in before:
        if tag not in after:
            if showed[tag] < sliver:
                print(f"NOTE: {player(name)} (tag {tag}) showed {showed[tag]:.0f}% before, under {sliver:.0f}%, and is covered now")
            else:
                found.append(f"{player(name)} (tag {tag}) is lost: it showed {showed[tag]:.0f}% before")
        elif after[tag][0] != name:
            found.append(f"tag {tag} carried {name!r}, now {after[tag][0]!r} (a new deal?)")
        elif not stayed(tag, box, after[tag][1], was_faces, now_faces, near):
            found.append(f"{player(name)} (tag {tag}) moved: {box} to {after[tag][1]}")
    seen = {tag for tag, _, _ in before}
    for tag, name, _ in now:
        if tag in seen:
            continue
        others = [t for t, n, _ in before + now if t != tag and player(n) == player(name)]
        if others:
            found.append(f"tag {tag}, seen only after, carries {player(name)}, as tag {others[0]} does")
        else:
            print(f"NOTE: {player(name)} (tag {tag}) was covered before and shows now")
    fail(found)
PY
compare() { python3 -I "$work/compare.py" "$@"; }
back() { compare after "$1" "$2" "${SLIVER:-15}" "${NEAR:-4}"; }

if [ "${1:-}" = --compare ]; then
    back "$2" "$3" || exit 1
    echo "PASS: every card of $2 is in its place in $3"
    exit 0
fi

out=${OUT:-$work}
mkdir -p "$out"
dump() {
    adb shell rm -f /sdcard/fandeck-ui.xml
    adb shell uiautomator dump /sdcard/fandeck-ui.xml >/dev/null
    adb exec-out cat /sdcard/fandeck-ui.xml >"$out/$1.xml"
}
turn() {
    adb shell settings put system user_rotation "$1"
    sleep 8
}

auto=$(adb shell settings get system accelerometer_rotation | tr -d '\r')
adb shell settings put system accelerometer_rotation 0
turn 0
dump before
compare pinned "$out/before.xml"

turn 1
dump landscape
# Every card that shows in landscape is the one that carried that tag before: nothing was dealt.
# A tag that was covered in portrait may show now; only a tag seen before may not change its card.
seen=$(compare landscape "$out/before.xml" "$out/landscape.xml") || {
    echo "$seen"
    exit 1
}

turn 0
dump after
back "$out/before.xml" "$out/after.xml" || exit 1

echo "PASS: $(grep -o 'resource-id="table-card-[0-9]*"' "$out/before.xml" | wc -l) cards in portrait, $seen seen in landscape, the same ones back in portrait"
