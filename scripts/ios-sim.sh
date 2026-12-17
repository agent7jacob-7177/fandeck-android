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
#   ios_sim_release "$UDID"                             # in the EXIT trap: shut down, keep the device
# After booting, uninstall the app before installing it, so no data carries over from the last run.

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

ios_sim_release() {
  xcrun simctl shutdown "$1" >/dev/null 2>&1 || true
}
