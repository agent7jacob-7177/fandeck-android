#!/usr/bin/env python3
"""Task 3476: is the signature heard on the first opening? Usage: drive.py VARIANT OUT_DIR APK_DIR

VARIANT is debug or release. results.tsv holds one line per point."""
from __future__ import annotations

import os
import re
import statistics
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.code7.fandeck"
VARIANT, OUT, APKS = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(OUT, exist_ok=True)
PLAYERS = {"ronaldo": "Ronaldo", "curry": "Curry", "lebron": "LeBron"}
TERMS = {"ronaldo": "Ronal", "curry": "Curry", "lebron": "LeBr"}
RUNS = 12


def adb(*args, timeout=300):
    p = subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    return p.stdout + p.stderr


def sh(cmd, timeout=180):
    return adb("shell", cmd, timeout=timeout)


def result(point, detail):
    print(point, detail, flush=True)
    with open(f"{OUT}/results.tsv", "a") as f:
        f.write(f"{point}\t{detail}\n")


def dump():
    for _ in range(6):
        sh("rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml")
        xml = sh("cat /sdcard/u.xml")
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml.encode()).iter("node"))
        time.sleep(1.5)
    raise RuntimeError("no UI dump")


def by_id(nodes, rid):
    return next((n for n in nodes if n.get("resource-id") == rid), None)


def centre(n):
    b = [int(v) for v in re.findall(r"-?\d+", n.get("bounds"))]
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def words(n):
    return " ".join(v for m in n.iter("node") for v in (m.get("text"), m.get("content-desc")) if v)


def wait_id(rid, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        n = by_id(dump(), rid)
        if n is not None:
            return n
        time.sleep(1)
    raise RuntimeError(f"not seen: {rid}")


def tap(n):
    sh("input tap %d %d" % centre(n))


def launch():
    return sh(f"am start -W -n {PKG}/.MainActivity")


def install(name):
    r = adb("install", "-r", f"{APKS}/{name}-{VARIANT}.apk")
    if "Success" not in r:
        raise RuntimeError(f"install {name}: {r}")


def fresh(name):
    install(name)
    sh(f"pm clear {PKG}; pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    launch()
    wait_id("sport-picker", 120)
    for _ in range(6):
        n = by_id(dump(), "sport-picker-start")
        if n is not None:
            break
        sh("input swipe 500 1600 500 600 400")
        time.sleep(1)
    tap(n)
    wait_id("table-card-0")
    wait_id("sport-chip-basketball", 300)
    time.sleep(8)


def places():
    """Where the search button and each player's first result lie, with the keyboard up."""
    found = {}
    for key, term in TERMS.items():
        for attempt in range(3):
            try:
                found[key] = place(key, term)
                break
            except RuntimeError as e:
                with open(f"{OUT}/error-{key}-{attempt}.png", "wb") as f:
                    subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
                result("RETRY", repr(e)[:300])
        if key not in found:
            raise RuntimeError(f"no place for {key}")
    return found


def place(key, term):
        sh(f"am force-stop {PKG}")
        launch()
        button = wait_id("table-search-button")
        time.sleep(8)
        tap(button)
        time.sleep(4)
        sh(f"input text {term}")
        time.sleep(10)
        hit = wait_id("search-result-0")
        if PLAYERS[key] not in words(hit):
            raise RuntimeError(f"first result of {term}: {words(hit)}")
        return centre(button), centre(hit)


def seconds(stamp):
    h, m, s = stamp.split(":")
    return int(h) * 3600 + int(m) * 60 + float(s)


def open_once(key, button, hit, wait):
    """A clean start, search, tap. Returns (opened, sound track added, ms from tap to the track, ms from start)."""
    sh(f"am force-stop {PKG}; logcat -c")
    time.sleep(1)
    out = sh(
        f"echo START $(date +%T.%3N); am start -W -n {PKG}/.MainActivity >/dev/null; sleep 0.3; "
        f"input tap {button[0]} {button[1]}; sleep 0.4; input text {TERMS[key]}; sleep {wait}; "
        f"echo TAP $(date +%T.%3N); input tap {hit[0]} {hit[1]}"
    )
    stamps = dict(re.findall(r"(START|TAP) (\S+)", out))
    time.sleep(4)
    pid = sh(f"pidof {PKG}").strip()
    flinger = sh("dumpsys media.audio_flinger")
    # Every signature file is 24 kHz and no other sound of the app is.
    added = re.findall(
        r"(\d\d:\d\d:\d\d\.\d+) AT::add\s+\(\w+\)\s+\S+\s+\d+\s+\S+\s+" + pid + r"\s[^|\n]*?\b24000\b", flinger
    )
    line = by_id(dump(), "card-signature-line")
    opened = line is not None
    tapped = seconds(stamps["TAP"])
    after = [round((seconds(a) - tapped) * 1000) for a in added if seconds(a) >= tapped]
    if OPENING == "timing":
        with open(f"{OUT}/timing-open-{key}.txt", "a") as f:
            f.write(out + sh("logcat -d -v time -s SIG3476") + "END\n")
    return opened, bool(after), min(after, default=None), round((tapped - seconds(stamps["START"])) * 1000), flinger


OPENING = ""


def proof(name, runs=RUNS):
    global OPENING
    OPENING = name
    fresh(name)
    at = places()
    for key in PLAYERS:
        done = played = tries = 0
        delays, starts = [], []
        wait = 1.5
        while done < runs and tries < runs * 2:
            tries += 1
            opened, sounded, delay, since, flinger = open_once(key, *at[key], wait)
            if not opened:
                wait += 0.2  # The result was not there yet.
                result(f"{name}\t{key}\tnot opened", f"try {tries}, not counted, waiting {wait:.1f} s now")
                continue
            done += 1
            played += sounded
            starts.append(since)
            if sounded:
                delays.append(delay)
            result(f"{name}\t{key}\trun {done}", f"24 kHz track={sounded} tap-to-track={delay} ms start-to-tap={since} ms")
            if done == 1:
                with open(f"{OUT}/{name}-{key}-flinger.txt", "w") as f:
                    f.write(flinger)
        med = statistics.median(delays) if delays else None
        result(
            f"COUNT\t{name}\t{key}",
            f"{played} of {done} clean starts played; tap-to-track median {med} ms, max {max(delays, default=None)} ms; "
            f"start-to-tap median {statistics.median(starts) if starts else None} ms",
        )


def start_and_deal():
    """am start -W and the frames of the first 5 s, before and after in turns."""
    data = {"before": [], "after": []}
    for round_ in range(5):
        for name in ("before", "after") if round_ % 2 == 0 else ("after", "before"):
            install(name)
            sh(f"am force-stop {PKG}")
            launch()  # The first start after an install is not measured.
            time.sleep(6)
            for _ in range(6):
                sh(f"am force-stop {PKG}")
                time.sleep(2)
                started = launch()
                time.sleep(5)
                gfx = sh(f"dumpsys gfxinfo {PKG}")

                found = [
                    re.search(label + r": (\d+)", text)
                    for label, text in (
                        ("TotalTime", started),
                        ("Total frames rendered", gfx),
                        ("Janky frames", gfx),
                        ("50th percentile", gfx),
                        ("90th percentile", gfx),
                    )
                ]
                if all(found):
                    data[name].append(tuple(int(m.group(1)) for m in found))
                else:
                    result("SKIPPED", f"{name}: a reading is missing: {started[:200]!r}")
    for name, rows in data.items():
        cols = list(zip(*rows))
        result(
            f"START\t{name}",
            "n=%d medians: TotalTime %s ms, frames %s, janky %s, p50 %s ms, p90 %s ms; TotalTime min %s max %s"
            % (len(rows), *[statistics.median(c) for c in cols], min(cols[0]), max(cols[0])),
        )


def load_times():
    """The timing build: read and decode of every sound, by the queue on a quiet app and by a tap at once."""
    fresh("timing")
    samples = []
    for run in range(5):
        sh(f"am force-stop {PKG}; logcat -c")
        launch()
        time.sleep(15)
        log = sh("logcat -d -v time -s SIG3476")
        with open(f"{OUT}/timing-run{run}.txt", "w") as f:
            f.write(log)
        rows = re.findall(r"loaded (\S+) dispatch=(\d+) read=(\d+) write=(\d+) decode=(\d+) total=(\d+)", log)
        samples += [tuple(map(int, r[1:])) for r in rows]
        result(f"TIMING\trun {run}", f"{len(rows)} sounds loaded within 15 s of the start")
    for i, label in enumerate(("dispatch", "read", "write", "decode", "total")):
        col = sorted(s[i] for s in samples)
        result(f"TIMING\t{label}", f"n={len(col)} median {statistics.median(col)} p90 {col[int(len(col) * .9)]} max {col[-1]} ms")


for step in (lambda: proof("after"), lambda: proof("before"), lambda: proof("timing", 4), load_times, start_and_deal):
    try:
        step()
    except Exception as e:  # noqa: BLE001
        result("ERROR", repr(e)[:400])
with open(f"{OUT}/crash.txt", "w") as f:
    f.write(sh("logcat -b crash -d"))
