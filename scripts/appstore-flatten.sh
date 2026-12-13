#!/usr/bin/env bash
# Turns simulator screenshots into App Store Connect uploads (task 1005): flattens each PNG onto an
# opaque RGB canvas (simctl writes RGBA and App Store Connect rejects any alpha channel), numbers the
# files in shot order and fails unless every file has no alpha and exactly the expected pixel size.
# Runs on a Mac (sips, swift). Sizes: https://developer.apple.com/help/app-store-connect/reference/app-information/screenshot-specifications
#
# usage: scripts/appstore-flatten.sh <out-root> <src-dir>:<set-name>:<WxH> [...]
#   e.g. scripts/appstore-flatten.sh build/appstore build/ios-screenshots:iphone-6.3in-1206x2622:1206x2622
#   writes <out-root>/<set-name>/01-<screen>.png ...
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT_ROOT="$1"
shift
fail=0
for spec in "$@"; do
  IFS=: read -r src set size <<<"$spec"
  want_w="${size%x*}"
  want_h="${size#*x}"
  out="$OUT_ROOT/$set"
  rm -rf "$out"
  mkdir -p "$out"
  # Shot order = modification order (the screenshot scripts take them one after another).
  shots=()
  while IFS= read -r f; do shots+=("$f"); done < <(ls -tr "$src"/ios-*.png 2>/dev/null)
  if [ "${#shots[@]}" -eq 0 ]; then
    echo "FAIL: no ios-*.png in $src" >&2
    fail=1
    continue
  fi
  args=()
  n=0
  for f in "${shots[@]}"; do
    n=$((n + 1))
    name="$(basename "$f" .png)"
    args+=("$f" "$(printf '%s/%02d-%s.png' "$out" "$n" "${name#ios-}")")
  done
  swift "$ROOT/scripts/flatten-png.swift" "${args[@]}" >/dev/null
  for f in "$out"/*.png; do
    props="$(sips -g hasAlpha -g pixelWidth -g pixelHeight "$f")"
    alpha="$(awk '/hasAlpha/ {print $2}' <<<"$props")"
    w="$(awk '/pixelWidth/ {print $2}' <<<"$props")"
    h="$(awk '/pixelHeight/ {print $2}' <<<"$props")"
    if [ "$alpha" != no ] || [ "$w" != "$want_w" ] || [ "$h" != "$want_h" ]; then
      echo "FAIL: $f is ${w}x${h} alpha=$alpha, want ${want_w}x${want_h} without alpha" >&2
      fail=1
    else
      echo "ok   $set/$(basename "$f") ${w}x${h} no alpha"
    fi
  done
done
exit "$fail"
