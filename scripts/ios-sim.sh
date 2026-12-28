# Sourced by the iOS screenshot scripts: this runner's own simulator, kept between runs (tasks 1473-1476).
#
# A brand-new simulator downloads Siri speech assets (about 650 MB) the first time it boots, so creating a
# throw-away simulator per run cost the build Macs several GB of internet a day. Each GitHub runner
# (RUNNER_NAME) now keeps one simulator per device type and iOS version and reuses it. A runner runs one job
# at a time, so parallel jobs on one Mac still never share a device (the flake of tasks 1002/1005). Outside
# CI the owner is the login user. When Xcode brings a newer iOS runtime, a new simulator is created for it
# once and the runner's older one for that device type is deleted.
#
#   UDID="$(ios_sim_reuse <prefix> "<device type>")"   # shut down and ready to boot
#   ios_sim_install "$UDID" <app> <bundle id> [launch arguments]   # after booting: fresh install and first launch
#   ios_sim_release "$UDID"                             # in the EXIT trap: shut down, keep the device

ios_sim_reuse() {
  local prefix="$1" type="$2" owner rt runtime version name found udid state
  owner="${RUNNER_NAME:-local-$(id -un)}"
  # The newest installed iOS runtime that supports this device type (what `simctl create` picks by default).
  rt="$(xcrun simctl list runtimes -j | python3 -c '
import json, sys
want, best = sys.argv[1], None
for r in json.load(sys.stdin)["runtimes"]:
    if r.get("platform") != "iOS" or not r.get("isAvailable"):
        continue
    if not any(d.get("name") == want for d in r.get("supportedDeviceTypes", [])):
        continue
    key = (tuple(int(x) for x in r["version"].split(".")), -len(r["identifier"]))
    if best is None or key > best[0]:
        best = (key, r["identifier"], r["version"])
if best is None:
    sys.exit(1)
print(best[1], best[2])
' "$type")" || { echo "ios-sim: no installed iOS runtime supports '$type'" >&2; return 1; }
  runtime="${rt% *}"
  version="${rt#* }"
  name="ci-$prefix-$owner-$type-iOS$version"
  # "<udid> <state>" of an available device with that name; also deletes this owner's older ones of the type.
  found="$(xcrun simctl list devices -j | python3 -c '
import json, subprocess, sys
name, stem, hit = sys.argv[1], sys.argv[2], None
for devs in json.load(sys.stdin)["devices"].values():
    for d in devs:
        if d["name"] == name and d.get("isAvailable") and hit is None:
            hit = d
        elif d["name"].startswith(stem) and d["name"] != name:
            subprocess.run(["xcrun", "simctl", "delete", d["udid"]], check=False)
            print("ios-sim: deleted old simulator " + d["name"], file=sys.stderr)
if hit:
    print(hit["udid"], hit["state"])
' "$name" "ci-$prefix-$owner-$type-iOS")" || return 1
  if [ -n "$found" ]; then
    udid="${found%% *}"
    state="${found#* }"
    # A job that was killed can leave it booted.
    if [ "$state" != "Shutdown" ]; then
      xcrun simctl shutdown "$udid" >/dev/null 2>&1 || true
    fi
    echo "ios-sim: reusing $name ($udid)" >&2
  else
    udid="$(xcrun simctl create "$name" "$type" "$runtime")" || { echo "ios-sim: cannot create '$type' on $runtime" >&2; return 1; }
    echo "ios-sim: created $name ($udid); its first boot downloads the simulator's assets once" >&2
  fi
  echo "$udid"
}

# Removes the last run's app and its data, installs the app and launches it once. A simulator on its very first
# boot can take the install and still answer the launch with "Unknown application display identifier", so a
# failed launch waits and installs again, for at most LAUNCH_WAIT seconds (default 180). Only for the first
# launch: a later one that fails is a fault of the app.
ios_sim_install() {
  local udid="$1" app="$2" bundle="$3" until=$((SECONDS + ${LAUNCH_WAIT:-180})) out
  shift 3
  while :; do
    xcrun simctl uninstall "$udid" "$bundle" >/dev/null 2>&1 || true
    if out="$(xcrun simctl install "$udid" "$app" 2>&1 && xcrun simctl launch "$udid" "$bundle" "$@" 2>&1)"; then
      return 0
    fi
    if [ "$SECONDS" -ge "$until" ]; then
      echo "$out" >&2
      echo "FAIL: $bundle did not install and launch" >&2
      return 1
    fi
    echo "ios-sim: the first launch failed, installing again: $(tail -n 1 <<<"$out")" >&2
    sleep 10
  done
}

ios_sim_release() {
  xcrun simctl shutdown "$1" >/dev/null 2>&1 || true
}
