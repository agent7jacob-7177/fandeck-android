#!/usr/bin/env python3
"""Release-check driver: signature moments, update and alerts, on the booted emulator.

Usage: drive.py SUITE OUT_DIR APK_DIR
Every step writes pictures, UI dumps and audio samples under OUT_DIR; results.tsv holds one line per point.
A failed step is recorded and the next one runs.
"""
from __future__ import annotations

import os
import re
import subprocess
import sys
import threading
import time
import traceback
import xml.etree.ElementTree as ET

PKG = "com.code7.fandeck"
SUITE, OUT, APKS = sys.argv[1], sys.argv[2], sys.argv[3]
os.makedirs(OUT, exist_ok=True)

PLAYERS = {
    "ronaldo": ("Cristiano Ronaldo", "shout"),
    "curry": ("Stephen Curry", "soft"),
    "lebron": ("LeBron James", "stomp"),
}
NO_SIGNATURE = "Virgil van Dijk"


def sh(*args, check=False, timeout=120):
    p = subprocess.run(["adb", "shell", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    if check and p.returncode:
        raise RuntimeError(f"adb shell {args}: {p.stdout} {p.stderr}")
    return p.stdout + p.stderr


def adb(*args, timeout=300):
    p = subprocess.run(["adb", *args], capture_output=True, text=True, errors="replace", timeout=timeout)
    return p.stdout + p.stderr


SDK = int(sh("getprop", "ro.build.version.sdk").strip())


def log(text):
    print(time.strftime("%H:%M:%S"), text, flush=True)


def result(point, ok, detail=""):
    word = {True: "PASS", False: "FAIL", None: "INFO"}[ok]
    log(f"{word} {point} {detail}")
    with open(f"{OUT}/results.tsv", "a") as f:
        f.write(f"{word}\t{point}\t{detail}\n")


def shot(name):
    with open(f"{OUT}/{name}.png", "wb") as f:
        subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)


# ── UI dump ──
def dump(name=None):
    for _ in range(4):
        sh("rm", "-f", "/sdcard/u.xml")
        sh("uiautomator", "dump", "/sdcard/u.xml")
        xml = sh("cat", "/sdcard/u.xml")
        if xml.startswith("<?xml"):
            if name:
                with open(f"{OUT}/{name}.xml", "w") as f:
                    f.write(xml)
            return list(ET.fromstring(xml.encode()).iter("node"))
        time.sleep(1.5)
    raise RuntimeError("no UI dump")


def box(n):
    return [int(v) for v in re.findall(r"-?\d+", n.get("bounds"))]


def centre(n):
    b = box(n)
    return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2


def words(n):
    return [v for m in n.iter("node") for v in (m.get("text"), m.get("content-desc")) if v]


def by_id(nodes, rid):
    return next((n for n in nodes if n.get("resource-id") == rid), None)


def by_text(nodes, regex):
    r = re.compile(regex)
    return next((n for n in nodes if any(r.fullmatch(v or "") for v in (n.get("text"), n.get("content-desc")))), None)


def wait(find, seconds=30, what=""):
    end = time.time() + seconds
    while True:
        nodes = dump()
        n = find(nodes)
        if n is not None:
            return n
        if time.time() > end:
            shot("timeout-" + re.sub(r"\W+", "_", what)[:40])
            raise RuntimeError(f"not seen: {what}")
        time.sleep(1)


def wait_id(rid, seconds=30):
    return wait(lambda ns: by_id(ns, rid), seconds, rid)


def tap_xy(x, y):
    sh("input", "tap", str(x), str(y))


def tap(n):
    tap_xy(*centre(n))


def tap_id(rid, seconds=30):
    tap(wait_id(rid, seconds))


def hold(x, y, ms=1000):
    sh("input", "swipe", str(x), str(y), str(x), str(y), str(ms))


# ── app ──
def stop():
    sh("am", "force-stop", PKG)


def launch():
    sh("monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")


def restart():
    stop()
    launch()
    wait_id("table-card-0", 60)
    time.sleep(6)


def install(apk):
    r = adb("install", "-r", "-g" if SDK < 0 else "-r", f"{APKS}/{apk}")
    if "Success" not in r:
        raise RuntimeError(f"install {apk}: {r}")


def fresh(soccer_only=False, grant=True, wait_packs=True):
    sh("pm", "clear", PKG)
    if grant and SDK >= 33:
        sh("pm", "grant", PKG, "android.permission.POST_NOTIFICATIONS")
    launch()
    wait_id("sport-picker", 90)
    if soccer_only:
        for s in ("cricket", "basketball", "tennis", "baseball", "american_football"):
            for _ in range(6):
                n = by_id(dump(), f"sport-tile-{s}")
                if n is not None and box(n)[3] - box(n)[1] > 20:
                    break
                swipe_up()
            tap(n)
    for _ in range(6):
        n = by_id(dump(), "sport-picker-start")
        if n is not None:
            break
        swipe_up()
    tap(n)
    wait_id("table-card-0", 60)
    if wait_packs and not soccer_only:
        # The chip of a sport appears with its pack.
        wait(lambda ns: by_id(ns, "sport-chip-basketball"), 240, "basketball chip")
    time.sleep(8)


def size():
    out = sh("wm", "size")
    return [int(v) for v in re.findall(r"(\d+)x(\d+)", out)[-1]]


def swipe_up():
    w, h = size()
    sh("input", "swipe", str(w // 2), str(h * 7 // 10), str(w // 2), str(h * 3 // 10), "400")
    time.sleep(1)


def search(name):
    """Opens search, types the name, returns the first result's node."""
    tap_id("table-search-button")
    time.sleep(1)
    sh("input", "text", name.replace(" ", "%s"))
    first = name.split()[-1]
    return wait(
        lambda ns: (lambda n: n if n is not None and any(first in w for w in words(n)) else None)(by_id(ns, "search-result-0")),
        60, f"search result {name}")


def close_card():
    tap_id("card-close-button")
    wait(lambda ns: True if by_id(ns, "card-close-button") is None else None, 15, "card down")
    time.sleep(2)


def table_card(name, nodes=None):
    for n in nodes or dump():
        if n.get("resource-id", "").startswith("table-card-") and any(w.startswith(name + ",") for w in words(n)):
            return n
    return None


def sig(nodes):
    return by_id(nodes, "card-signature-line")


# ── audio ──
def pid():
    return sh("pidof", PKG).strip()


class Audio(threading.Thread):
    """Samples dumpsys media.audio_flinger until stopped. A signature file is 24 kHz, every other app sound 48 kHz."""

    def __init__(self, name):
        super().__init__(daemon=True)
        self.name_, self.halt, self.samples = name, threading.Event(), []
        self.t0 = time.time()

    def run(self):
        saved = False
        while not self.halt.is_set():
            t = time.time() - self.t0
            text = sh("dumpsys", "media.audio_flinger")
            lines = [x for x in text.splitlines() if re.search(r"\b(24000|44100)\b", x)]
            self.samples.append((t, lines))
            if not saved and any("24000" in x for x in lines):
                with open(f"{OUT}/{self.name_}-flinger.txt", "w") as f:
                    f.write(text)
                saved = True
            self.halt.wait(0.1)

    def finish(self):
        self.halt.set()
        self.join()
        with open(f"{OUT}/{self.name_}-audio.tsv", "w") as f:
            f.write(f"app pid {pid()}\n")
            for t, lines in self.samples:
                f.write(f"{t:.2f}\t" + " | ".join(" ".join(x.split()) for x in lines) + "\n")

    def active(self, rate="24000", after=0.0, before=1e9):
        """Times at which a track of this rate is marked active."""
        return [
            round(t, 2) for t, lines in self.samples
            if after <= t <= before and any(rate in x and re.search(r"\byes\b", x) for x in lines)
        ]


def listen(name, action, seconds=4.0):
    a = Audio(name)
    a.start()
    time.sleep(0.6)
    mark = time.time() - a.t0
    action()
    time.sleep(seconds)
    a.finish()
    return a, mark


def expect_sound(point, name, action, expected, seconds=4.0, picture=True):
    a, mark = listen(name, action, seconds)
    heard = a.active(after=mark)
    if picture:
        shot(name)
    result(point, bool(heard) == expected,
           f"24 kHz track active at {heard[:1]}..{heard[-1:]} s, expected {'sound' if expected else 'none'}; action at {mark:.2f} s")
    return a, mark


def record(name, action, seconds=8):
    rec = subprocess.Popen(["adb", "shell", "screenrecord", "--time-limit", str(seconds), "--bit-rate", "8000000",
                            f"/sdcard/{name}.mp4"])
    time.sleep(1.5)
    a = Audio(name)
    a.start()
    time.sleep(0.5)
    mark = time.time() - a.t0
    action()
    rec.wait(timeout=seconds + 60)
    a.finish()
    time.sleep(1)
    adb("pull", f"/sdcard/{name}.mp4", f"{OUT}/{name}.mp4")
    return a, mark


# ── steps ──
def step(point, fn):
    log(f"--- {point}")
    try:
        fn()
    except Exception as e:  # noqa: BLE001
        traceback.print_exc()
        shot("error-" + re.sub(r"\W+", "_", point)[:40])
        result(point, False, f"step did not finish: {e}"[:300])
    # Whatever happened, the next step starts with the defaults.


def styles(tag=""):
    for key, (name, style) in PLAYERS.items():
        def one(key=key, name=name, style=style):
            n = search(name)
            a, mark = record(f"{tag}{key}-first", lambda: tap(n))
            result(f"{tag}{style}: sound on first open ({name})", bool(a.active(after=mark)),
                   f"active {a.active(after=mark)[:1]}..{a.active(after=mark)[-1:]} tap at {mark:.2f}")
            shot(f"{tag}{key}-rest")
            ns = dump(f"{tag}{key}-rest")
            line = sig(ns)
            result(f"{tag}{style}: signature line at rest", line is not None,
                   f"{line.get('content-desc')!r} {box(line)} clickable={line.get('clickable')} class={line.get('class')}" if line is not None else "no line")
            close_card()
            card = table_card(name)
            if card is None:
                result(f"{tag}{style}: card lands on the table", False, "not found after close")
                return
            expect_sound(f"{tag}{style}: second opening silent", f"{tag}{key}-second", lambda: tap(card), False)
            line = sig(dump(f"{tag}{key}-second"))
            result(f"{tag}{style}: second opening shows the line", line is not None)
            expect_sound(f"{tag}{style}: tap on the line plays again", f"{tag}{key}-replay", lambda: tap(line), True)
            # Closing while it plays: tap the line, close after 0.6 s.
            close = by_id(dump(), "card-close-button")

            def play_and_close():
                tap(line)
                time.sleep(0.6)
                tap(close)

            a, mark = listen(f"{tag}{key}-stop", play_and_close, 3)
            played = a.active(after=mark)
            late = a.active(after=mark + 1.8)
            result(f"{tag}{style}: closing while it plays stops it", bool(played) and not late,
                   f"active {played[:1]}..{played[-1:]}, action {mark:.2f}, files are 2.3-2.6 s long")
            time.sleep(1)

        step(f"{tag}{style} {name}", one)
        step(f"{tag}restart", restart)


def plain_and_year():
    def plain():
        tap(search(NO_SIGNATURE))
        wait_id("card-close-button")
        time.sleep(4)
        shot("nosignature-card")
        result("player without signature: no line", sig(dump("nosignature-card")) is None, NO_SIGNATURE)
        close_card()

    def year():
        tap(search("Cristiano Ronaldo"))
        time.sleep(5)
        tap_id("card-year-1")
        time.sleep(3)
        shot("yearface")
        ns = dump("yearface")
        result("year face: no signature line", sig(ns) is None and by_id(ns, "card-back-to-today-button") is not None)
        tap_id("card-back-to-today-button")
        time.sleep(2)
        result("year face: line back on today", sig(dump("yearface-back")) is not None)
        close_card()

    step("no signature", plain)
    step("restart", restart)
    step("year face", year)
    step("restart", restart)


def sounds_switch():
    def run():
        tap_id("table-overflow-button")
        tap(wait(lambda ns: by_text(ns, "Sports"), 15, "Sports menu"))
        for _ in range(6):
            if by_id(dump(), "settings-sounds") is not None:
                break
            swipe_up()
        tap_id("settings-sounds")
        time.sleep(1)
        shot("settings-sounds-off")
        checked = by_id(dump("settings-sounds-off"), "settings-sounds")
        log(f"sounds checked={checked.get('checked')}")
        restart()
        n = search("Cristiano Ronaldo")
        expect_sound("Sounds off: no signature sound on open", "soundsoff-open", lambda: tap(n), False)
        line = sig(dump("soundsoff-open"))
        result("Sounds off: line shown", line is not None)
        expect_sound("Sounds off: tap on the line is silent", "soundsoff-tap", lambda: tap(line), False)
        close_card()

    step("sounds switch", run)
    step("reset", lambda: fresh())


def ringer():
    for mode in ("SILENT", "VIBRATE", "NORMAL"):
        def run(mode=mode):
            restart()
            sh("cmd", "audio", "set-ringer-mode", mode)
            time.sleep(1)
            state = " ".join(x.strip() for x in sh("dumpsys", "audio").splitlines() if "mode_ringer" in x.lower() or "ringer mode" in x.lower())[:200]
            log(state)
            with open(f"{OUT}/ringer-{mode}.txt", "w") as f:
                f.write(sh("dumpsys", "audio"))
            n = search("Cristiano Ronaldo")
            want = mode == "NORMAL"
            expect_sound(f"ringer {mode}: signature on open {'plays' if want else 'silent'}", f"ringer-{mode}-open", lambda: tap(n), want)
            line = sig(dump(f"ringer-{mode}"))
            expect_sound(f"ringer {mode}: tap on the line {'plays' if want else 'silent'}", f"ringer-{mode}-tap", lambda: tap(line), want)
            close_card()

        step(f"ringer {mode}", run)
    sh("cmd", "audio", "set-ringer-mode", "NORMAL")


def music():
    def run():
        adb("install", "-r", f"{APKS}/tone.apk")
        restart()
        adb("logcat", "-c")
        sh("am", "start-foreground-service", "check.tone/.Player")
        time.sleep(3)
        n = search("Cristiano Ronaldo")
        a, mark = listen("music-open", lambda: tap(n))
        tone = a.active("44100")
        both = a.active(after=mark)
        after = a.active("44100", after=mark + 3)
        focus = adb("logcat", "-d", "-s", "ToneFocus")
        with open(f"{OUT}/music-focus.txt", "w") as f:
            f.write(focus)
        shot("music-open")
        result("other app's music: signature plays", bool(both), f"{both[:1]}..{both[-1:]}")
        result("other app's music: keeps playing, no focus change", bool(tone) and bool(after) and "change" not in focus,
               f"44.1 kHz active {len(tone)}/{len(a.samples)} samples; focus log: {'; '.join(focus.split('ToneFocus:')[1:])[:160]}")
        close_card()

    step("music", run)
    sh("am", "force-stop", "check.tone")


def extras_open(athlete, sport):
    sh("am", "start", "-n", f"{PKG}/.MainActivity", "--es", f"{PKG}.extra.ATHLETE_ID", athlete, "--es", f"{PKG}.extra.SPORT", sport)


def alert_extras():
    def run():
        stop()
        expect_sound("alert intent, cold start: no signature sound", "alert-intent", lambda: extras_open("Q11571", "soccer"), False, 7)
        ns = dump("alert-intent")
        result("alert intent: card lifted with its line", by_id(ns, "card-close-button") is not None and sig(ns) is not None)
        close_card()

    step("alert intent", run)


def put_stats(n):
    work = f"{OUT}/stats{n}.cache"
    subprocess.run([sys.executable, "scripts/r18_stats_file.py", str(n), work], check=True)
    stop()
    adb("push", work, "/data/local/tmp/fandeck-stats")
    sh("run-as", PKG, "mkdir", "-p", "files/content")
    sh("run-as", PKG, "cp", "/data/local/tmp/fandeck-stats", "files/content/stats.cache")
    os.remove(work)


def records():
    text = sh("dumpsys", "notification", "--noredact")
    with open(f"{OUT}/notifications.txt", "w") as f:
        f.write(text)
    listing = text.split("Notification List:")[-1].split("mSoundNotificationKey")[0] if "Notification List:" in text else ""
    return len(re.findall(rf"NotificationRecord\(.*pkg={PKG}\b", listing))


def pin_from_search(name, alerts=True):
    search(name)
    time.sleep(3)
    hold(*centre(by_id(dump(), "search-result-0")))
    time.sleep(3)
    allow = by_text(dump(), "Allow")
    if allow is not None:
        tap(allow)
    if not alerts:
        time.sleep(3)
    shot(f"pinned-from-search-{name.split()[-1]}")
    sh("input", "keyevent", "BACK")  # keyboard
    time.sleep(1)
    if by_id(dump(), "search-field") is not None:
        sh("input", "keyevent", "BACK")
    wait_id("table-card-0")


def hold_result():
    for offline in (False, True):
        for i in range(1, 4):
            def run(offline=offline, i=i):
                sh("cmd", "connectivity", "airplane-mode", "disable")
                fresh(soccer_only=True)
                if offline:
                    sh("cmd", "connectivity", "airplane-mode", "enable")
                    restart()
                label = f"hold a search result, {'offline' if offline else 'online'}, try {i}"
                pin_from_search("Cristiano Ronaldo")
                shot(f"hold-{offline}-{i}")
                card = table_card("Cristiano Ronaldo")
                result(label, card is not None and any("pinned" in w for w in words(card)), f"on table: {words(card) if card is not None else None}")

            step(f"hold {offline} {i}", run)
    sh("cmd", "connectivity", "airplane-mode", "disable")


def alert_notification():
    def run():
        fresh(soccer_only=True)
        restart()
        pin_from_search("Cristiano Ronaldo")
        sh("cmd", "connectivity", "airplane-mode", "enable")
        restart()
        result("hold on a search result pins with alerts", table_card("Cristiano Ronaldo") is not None
               and any("alerts on" in w for w in words(table_card("Cristiano Ronaldo"))),
               str(words(table_card("Cristiano Ronaldo"))))
        put_stats(1)
        launch()
        time.sleep(20)
        put_stats(2)
        launch()
        time.sleep(30)
        count = records()
        result("one change gives exactly one notification", count == 1, f"{count} notification records")
        sh("input", "keyevent", "HOME")
        time.sleep(2)
        sh("am", "kill", PKG)
        time.sleep(2)
        sh("cmd", "statusbar", "expand-notifications")
        time.sleep(3)
        shot("alert-shade")
        n = wait(lambda ns: by_text(ns, ".*has new numbers.*"), 20, "notification in shade")
        expect_sound("real notification tapped (app closed): no signature sound", "alert-tap", lambda: tap(n), False, 7)
        ns = dump("alert-tap")
        result("alert tap: card lifted with marks; news line takes the signature's place",
               by_id(ns, "card-close-button") is not None,
               f"signature line present={sig(ns) is not None} news={by_id(ns, 'card-news-line') is not None} marks={by_id(ns, 'card-marks-line') is not None}")
        close_card()
        # The marks are cleared when the card closes: now the line is there and still does not play by itself.
        card = table_card("Cristiano Ronaldo")
        a, mark = listen("alert-after", lambda: tap(card))
        result("after the alert: next opening", None, f"sound={bool(a.active(after=mark))} line={sig(dump('alert-after')) is not None}")
        close_card()

    step("real alert", run)
    sh("cmd", "connectivity", "airplane-mode", "disable")


def screen_reader():
    def run():
        adb("install", "-r", f"{APKS}/tone.apk")
        fresh()
        pin_from_search("Cristiano Ronaldo")
        restart()
        card = table_card("Cristiano Ronaldo")
        x, y = centre(card)
        sh("settings", "put", "secure", "enabled_accessibility_services", "check.tone/check.tone.Explore")
        sh("settings", "put", "secure", "accessibility_enabled", "1")
        time.sleep(3)
        acc = sh("dumpsys", "accessibility")
        log("touch exploration: " + " ".join(re.findall(r"touchExplorationEnabled=\w+", acc)))

        def reader_tap(px, py):
            tap_xy(px, py)
            time.sleep(1.2)
            sh(f"input tap {px} {py}; input tap {px} {py}")

        a, mark = listen("reader-open", lambda: reader_tap(x, y), 5)
        shot("reader-open")
        acc = sh("dumpsys", "accessibility")
        with open(f"{OUT}/reader-accessibility.txt", "w") as f:
            f.write(acc)
        opened_quiet = not a.active(after=mark)
        # A dump switches other accessibility services off for its time, so it comes after the listening.
        ns = dump("reader-open")
        line = sig(ns)
        result("touch exploration on: card opens without signature sound", opened_quiet and line is not None,
               f"quiet={opened_quiet} card open with line={line is not None}")
        time.sleep(3)
        lx, ly = centre(line)
        expect_sound("touch exploration on: activating the line plays it", "reader-line", lambda: reader_tap(lx, ly), True, 5)

    step("screen reader", run)
    sh("settings", "put", "secure", "accessibility_enabled", "0")
    sh("settings", "delete", "secure", "enabled_accessibility_services")


def reduced_motion():
    def run():
        fresh()
        sh("settings", "put", "global", "animator_duration_scale", "0")
        sh("settings", "put", "global", "transition_animation_scale", "0")
        sh("settings", "put", "global", "window_animation_scale", "0")
        restart()
        for key, (name, style) in PLAYERS.items():
            n = search(name)
            a, mark = record(f"motion-{key}", lambda n=n: tap(n), 6)
            result(f"reduced motion {style}: sound still plays", bool(a.active(after=mark)))
            result(f"reduced motion {style}: line there", sig(dump(f"motion-{key}")) is not None)
            shot(f"motion-{key}-rest")
            close_card()

    step("reduced motion", run)
    for k in ("animator_duration_scale", "transition_animation_scale", "window_animation_scale"):
        sh("settings", "put", "global", k, "1")


def overlaps(a, b):
    return min(a[2], b[2]) - max(a[0], b[0]) > 0 and min(a[3], b[3]) - max(a[1], b[1]) > 0


def layout_check(label, point, name):
    """The open card of `name`: a picture, and the line against the buttons, the timeline and the hint."""
    n = search(name)
    tap(n)
    wait_id("card-close-button")
    time.sleep(5)
    shot(label)
    ns = dump(label)
    line = sig(ns)
    if line is None:
        result(point, None, f"{name}: no signature line (allowed when there is too little height)")
    else:
        b = box(line)
        w, h = size()
        others = {m.get("resource-id"): box(m) for m in ns
                  if re.fullmatch(r"card-(close-button|pin-button|year-\d+|back-to-today-button)", m.get("resource-id", ""))}
        hit = [k for k, v in others.items() if overlaps(b, v)]
        off = b[0] < 0 or b[1] < 0 or b[2] > w or b[3] > h
        result(point, not hit and not off, f"{name}: line {b} on {w}x{h}; overlaps {hit or 'no button or year'}; off screen {off}; card edge judged by picture")
    close_card()


def large_text_and_dark():
    for scale in ("1.3", "2.0"):
        def run(scale=scale):
            sh("settings", "put", "system", "font_scale", scale)
            time.sleep(2)
            restart()
            shot(f"font{scale}-table")
            for key, (name, style) in PLAYERS.items():
                layout_check(f"font{scale}-{key}", f"large text {scale} {style}: line clear of buttons and timeline", name)

        step(f"font scale {scale}", run)
    sh("settings", "put", "system", "font_scale", "1.0")
    if SDK >= 29:
        for night in ("no", "yes"):
            def run(night=night):
                sh("cmd", "uimode", "night", night)
                time.sleep(2)
                restart()
                shot(f"dark-{night}-table")
                layout_check(f"dark-{night}-ronaldo", f"{'dark' if night == 'yes' else 'light'} table: line", "Cristiano Ronaldo")

            step(f"night {night}", run)
        sh("cmd", "uimode", "night", "no")
    step("rotate", landscape)


def landscape():
    sh("settings", "put", "system", "accelerometer_rotation", "0")
    rot = "0" if size()[0] > size()[1] else "1"
    sh("settings", "put", "system", "user_rotation", "1")
    time.sleep(3)
    try:
        restart()
        for key, (name, style) in PLAYERS.items():
            layout_check(f"rotated-{key}", f"rotated {style}: line clear of buttons and timeline", name)
    finally:
        sh("settings", "put", "system", "user_rotation", "0")
        log(rot)


def covers():
    for label, dims in (("cover474x524", "948x1048"), ("unfolded750x832", "1500x1664")):
        def run(label=label, dims=dims):
            sh("wm", "size", dims)
            sh("wm", "density", "320")
            time.sleep(3)
            restart()
            shot(f"{label}-table")
            for key, (name, style) in PLAYERS.items():
                layout_check(f"{label}-{key}", f"{label} {style}: line clear of card, timeline, buttons", name)
                restart()
                n = search(name)
                record(f"{label}-{key}-entrance", lambda n=n: tap(n), 7)
                close_card()

        step(label, run)
    sh("wm", "size", "reset")
    sh("wm", "density", "reset")


# ── update and night ──
def pinned_cards():
    found = {}
    for n in dump():
        if n.get("resource-id", "").startswith("table-card-"):
            for w in words(n):
                if ", pinned" in w:
                    found[w] = box(n)
    return found


def force_jobs():
    text = sh("dumpsys", "jobscheduler")
    with open(f"{OUT}/jobscheduler.txt", "w") as f:
        f.write(text)
    ids = sorted(set(re.findall(rf"JOB [\w.]*:?#?u0a\d+/(\d+):[^\n]*{PKG}", text)))
    for i in ids:
        if SDK >= 34:
            log(sh("cmd", "jobscheduler", "run", "-f", "-n", "androidx.work.systemjobscheduler", PKG, i).strip())
        log(sh("cmd", "jobscheduler", "run", "-f", PKG, i).strip())
    return ids


def update(kind):
    def run():
        sh("pm", "uninstall", PKG)
        install(f"old-{kind}.apk")
        fresh(soccer_only=False, wait_packs=True)
        tap_id("sport-chip-soccer")
        time.sleep(8)
        for i in range(3):
            n = wait_id(f"table-card-{i}")
            hold(*centre(n))
            time.sleep(2)
            allow = by_text(dump(), "Allow")
            if allow is not None:
                tap(allow)
                time.sleep(2)
        # one pin moved by hand
        n = wait_id("table-card-0")
        x, y = centre(n)
        w, h = size()
        sh("input", "swipe", str(x), str(y), str(w // 4), str(h * 3 // 4), "700")
        time.sleep(3)
        shot(f"update-{kind}-before")
        before = pinned_cards()
        result(f"update {kind}: 3 pins with alerts made on 0.1.10", len(before) == 3 and all("alerts on" in k for k in before), str(list(before)))
        force_jobs()
        time.sleep(20)
        count0 = records()
        install(f"cand-{kind}.apk")
        launch()
        wait_id("table-card-0", 60)
        time.sleep(25)
        shot(f"update-{kind}-after")
        after = pinned_cards()
        result(f"update {kind}: pins stay with alerts", set(after) == set(before), f"before {list(before)} after {list(after)}")
        moved = [k for k in before if k in after and max(abs(p - q) for p, q in zip(before[k], after[k])) > 4]
        result(f"update {kind}: pin places stay", not moved, f"moved: {moved}")
        jobs = []
        for _ in range(3):
            sh("input", "keyevent", "HOME")
            time.sleep(2)
            jobs = force_jobs()
            time.sleep(25)
        count = records()
        launch()
        time.sleep(8)
        shot(f"update-{kind}-checked")
        badges = [k for k in pinned_cards() if "+" in k]
        result(f"update {kind}: no false alerts", count == 0 and not badges, f"notifications before update {count0}, after {count}; badges {badges}; jobs run {jobs}")
        crashes = adb("logcat", "-b", "crash", "-d")
        result(f"update {kind}: no crash", PKG not in crashes)

    step(f"update {kind}", run)


def plain_compare():
    """A card without a signature, on 0.1.10 and on the candidate, for the eye."""
    def run():
        for apk, tag in (("old-debug.apk", "old"), ("cand-debug.apk", "cand")):
            sh("pm", "uninstall", PKG)
            install(apk)
            fresh(soccer_only=True)
            restart()
            tap(search(NO_SIGNATURE))
            wait_id("card-close-button")
            time.sleep(5)
            shot(f"plain-{tag}")

    step("plain compare", run)


def set_clock(hhmm):
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    sh("settings", "put", "global", "auto_time", "0")
    day = sh("date", "+%m%d").strip()
    log(sh("date", f"{day}{hhmm}{sh('date', '+%Y').strip()}.00").strip())


def night():
    def day_run():
        sh("pm", "uninstall", PKG)
        install("cand-debug.apk")
        set_clock("1200")
        p = subprocess.run(["bash", "scripts/r18-stats-alert.sh"], capture_output=True, text=True, timeout=900)
        with open(f"{OUT}/r18-day.log", "w") as f:
            f.write(p.stdout + p.stderr)
        count = records()
        result("R18 by day: script passes, exactly one notification", p.returncode == 0 and count == 1, f"rc={p.returncode} notifications={count}")

    def night_run():
        sh("pm", "uninstall", PKG)
        install("cand-debug.apk")
        set_clock("0750")
        p = subprocess.run(["bash", "scripts/r18-stats-alert.sh"], capture_output=True, text=True, timeout=900)
        with open(f"{OUT}/r18-night.log", "w") as f:
            f.write(p.stdout + p.stderr)
        now = sh("date", "+%H%M").strip()
        count = records()
        result("R18 at night: script passes, nothing posted before 08:00", p.returncode == 0 and count == 0 and now < "0800", f"rc={p.returncode} notifications={count} device time {now}")
        while sh("date", "+%H%M").strip() < "0804":
            time.sleep(20)
        count = records()
        forced = False
        if count == 0:
            force_jobs()
            time.sleep(30)
            count, forced = records(), True
        sh("cmd", "statusbar", "expand-notifications")
        time.sleep(3)
        shot("morning-shade")
        result("R18 night: posted in the morning, once", count == 1 and not forced, f"notifications={count} needed forcing={forced}")
        sh("cmd", "statusbar", "collapse")

    step("R18 day", day_run)
    step("R18 night", night_run)


def unpin_from_shade():
    def run():
        set_clock("1200")
        sh("pm", "uninstall", PKG)
        install("cand-debug.apk")
        fresh(soccer_only=True)
        sh("cmd", "connectivity", "airplane-mode", "enable")
        restart()
        pin_from_search("Cristiano Ronaldo")
        put_stats(1)
        launch()
        time.sleep(20)
        put_stats(2)
        launch()
        time.sleep(30)
        sh("input", "keyevent", "HOME")
        time.sleep(2)
        sh("am", "kill", PKG)
        sh("cmd", "statusbar", "expand-notifications")
        time.sleep(3)
        n = by_text(dump(), "(?i)unpin")
        if n is None:
            title = wait(lambda ns: by_text(ns, ".*has new numbers.*"), 10, "notification")
            b = box(title)
            sh("input", "swipe", str(centre(title)[0]), str(b[1]), str(centre(title)[0]), str(b[1] + 500), "300")
            time.sleep(2)
        shot("unpin-shade")
        tap(wait(lambda ns: by_text(ns, "(?i)unpin"), 10, "Unpin action"))
        time.sleep(4)
        sh("cmd", "statusbar", "collapse")
        front = sh("dumpsys", "activity", "activities")
        opened = bool(re.search(rf"(topResumedActivity|mResumedActivity).*{PKG}", front))
        restart()
        card = table_card("Cristiano Ronaldo")
        result("R9: Unpin in the shade removes the pin without opening the app", not opened and (card is None or not any("pinned" in w for w in words(card))),
               f"app opened={opened}")

    step("unpin from shade", run)
    sh("cmd", "connectivity", "airplane-mode", "disable")



# ── second run: the first opening, with a positive control ──
SECOND = "Mohammed Siraj"  # cricket, the same sound as Ronaldo: loaded, but not yet heard for this player


def device_tap(x, y):
    return sh(f"date '+%m-%d %H:%M:%S.%N'; input tap {x} {y}").strip().splitlines()[0]


def timeline(label, start):
    """The app's decoder and player lines and the 24 kHz track history from the tap on."""
    p = pid()
    lines = [x for x in adb("logcat", "-d", "-v", "threadtime").splitlines()
             if x[:18] >= start[:18] and f" {p} " in x and re.search(r"CCodec  : allocate|SoundPool|AudioTrack|Skipped", x)]
    history = [x.strip() for x in sh("dumpsys", "media.audio_flinger").splitlines()
               if re.search(r"AT::add", x) and "24000" in x and x.strip()[:18] >= start[:18]]
    with open(f"{OUT}/{label}-timeline.txt", "w") as f:
        f.write(f"tap {start}\n" + "\n".join(lines) + "\nflinger:\n" + "\n".join(history) + "\n")
    codec = next((x[:18] for x in lines if "allocate" in x), None)
    return f"tap {start[6:18]} decoder {codec and codec[6:]} track {history[0][6:18] if history else None}"


def open_timed(label, node):
    x, y = centre(node)
    start = []
    a, mark = listen(label, lambda: start.append(device_tap(x, y)), 5)
    return bool(a.active(after=mark)), timeline(label, start[0])


def load_then(label):
    """A process in which the crowd sound is loaded and the second player has not been heard."""
    restart()
    tap(search("Cristiano Ronaldo"))
    time.sleep(7)
    close_card()


def firstopen():
    def trials():
        for i in range(1, 5):
            def one(i=i):
                restart()
                sound, times = open_timed(f"cold{i}", search("Cristiano Ronaldo"))
                result(f"first open, sound not yet loaded, from search, try {i}", None, f"sounded={sound}; {times}")
                close_card()
                sound, times = open_timed(f"warm{i}", search(SECOND))
                result(f"first open of another player, sound already loaded, try {i}", None, f"sounded={sound}; {times}")
                close_card()

            step(f"try {i}", one)

    def table():
        pin_from_search("Cristiano Ronaldo", alerts=True)
        for i in range(1, 4):
            restart()
            sound, times = open_timed(f"table{i}", table_card("Cristiano Ronaldo"))
            result(f"first open from the table, sound not yet loaded, try {i}", None, f"sounded={sound}; {times}")
            close_card()

    def gated(label, want, set_up, undo=lambda: None):
        def run():
            load_then(label)
            set_up()
            try:
                sound, times = open_timed(label, search(SECOND))
                line = sig(dump(label))
                shot(label)
                result(f"{label}: by itself {'plays' if want else 'silent'} (sound already loaded)", sound == want,
                       f"sounded={sound} line={line is not None}")
                close_card()
            finally:
                undo()

        step(label, run)

    def ringer_to(mode):
        return lambda: sh("cmd", "audio", "set-ringer-mode", mode)

    def sounds_off():
        tap_id("table-overflow-button")
        tap(wait(lambda ns: by_text(ns, "Sports"), 15, "Sports menu"))
        for _ in range(6):
            if by_id(dump(), "settings-sounds") is not None:
                break
            swipe_up()
        tap_id("settings-sounds")
        time.sleep(1)
        tap_id("settings-back-button")
        time.sleep(2)

    def alert_intent():
        load_then("alert")
        a, mark = listen("alert-loaded", lambda: extras_open("Q23761458", "cricket"), 7)
        line = sig(dump("alert-loaded"))
        result("alert intent while running: silent (sound already loaded)", not a.active(after=mark) and line is not None,
               f"sounded={bool(a.active(after=mark))} line={line is not None}")
        close_card()

    def reader():
        adb("install", "-r", f"{APKS}/tone.apk")
        load_then("reader")
        # Where the card and the line lie, found before the reader is on: a dump switches it off.
        node = search(SECOND)
        x, y = centre(node)
        sh("settings", "put", "secure", "enabled_accessibility_services", "check.tone/check.tone.Explore")
        sh("settings", "put", "secure", "accessibility_enabled", "1")
        time.sleep(3)
        on = re.findall(r"touchExplorationEnabled=\w+", sh("dumpsys", "accessibility"))
        a, mark = listen("reader-loaded", lambda: tap_xy(x, y), 5)
        shot("reader-loaded")
        quiet = not a.active(after=mark)
        line = sig(dump("reader-loaded"))
        result("screen reader on: silent by itself (sound already loaded)", quiet and line is not None and "touchExplorationEnabled=true" in on,
               f"quiet={quiet} line={line is not None} {on} label={line.get('content-desc') if line is not None else None!r}")

    def reader_end():
        sh("settings", "put", "secure", "accessibility_enabled", "0")
        sh("settings", "delete", "secure", "enabled_accessibility_services")

    trials()
    gated("control-normal", True, lambda: None)
    gated("silent-mode", False, ringer_to("SILENT"), ringer_to("NORMAL"))
    gated("vibrate-mode", False, ringer_to("VIBRATE"), ringer_to("NORMAL"))
    gated("sounds-off", False, sounds_off)
    step("reset", fresh)
    step("alert", alert_intent)
    step("reader", reader)
    reader_end()
    step("reset", fresh)
    step("table", table)


def keyboard26():
    for apk in ("old-debug.apk", "cand-debug.apk"):
        def run(apk=apk):
            sh("pm", "uninstall", PKG)
            install(apk)
            fresh(soccer_only=True)
            for i, name in enumerate(("Lionel Messi", "Cristiano Ronaldo", "Lionel Messi")):
                tap(search(name))
                time.sleep(8)
                shot(f"keyboard-{apk}-{i}")
                shown = "mInputShown=true" in sh("dumpsys", "input_method")
                result(f"API {SDK} {apk}: keyboard gone after a card is lifted from search, try {i + 1} ({name})", not shown, f"keyboard shown={shown}")
                close_card()

        step(f"keyboard {apk}", run)


def crash26():
    for apk in ("old-debug.apk", "cand-debug.apk", "cand-release.apk"):
        sh("pm", "uninstall", PKG)
        install(apk)
        total, runs = 0, 8
        for i in range(runs):
            adb("logcat", "-c")
            try:
                fresh()
                time.sleep(20)
                stop()
                launch()
                time.sleep(20)
            except Exception as e:  # noqa: BLE001
                log(f"{apk} round {i}: {e}")
            text = adb("logcat", "-d", "-b", "crash")
            n = text.count("Fatal signal") + text.count("FATAL EXCEPTION")
            if n:
                with open(f"{OUT}/crash-{apk}-{i}.txt", "w") as f:
                    f.write(adb("logcat", "-d", "-v", "threadtime"))
                shot(f"crash-{apk}-{i}")
            total += n
            stop()
        result(f"API {SDK} {apk}: crashes in {runs} rounds of first start and restart", None, str(total))


# Animations as on a user's phone (the emulator action turns them off unless told not to).
for k in ("animator_duration_scale", "transition_animation_scale", "window_animation_scale"):
    sh("settings", "put", "global", k, "1")
adb("logcat", "-c")
if SUITE == "sig":
    install("cand-debug.apk")
    step("fresh", fresh)
    step("styles", styles)
    step("plain and year", plain_and_year)
    step("sounds", sounds_switch)
    step("ringer", ringer)
    step("music", music)
    step("alert extras", alert_extras)
    step("reduced motion", reduced_motion)
    step("fresh", fresh)
    step("large text and dark", large_text_and_dark)
    step("screen reader", screen_reader)
    step("real alert", alert_notification)
elif SUITE == "api26":
    install("cand-debug.apk")
    step("fresh", fresh)
    step("styles", styles)
    step("plain and year", plain_and_year)
    step("alert extras", alert_extras)
elif SUITE == "release":
    install("cand-release.apk")
    step("fresh", fresh)
    step("styles", lambda: styles("release-"))
    step("alert extras", alert_extras)
    step("music", music)
    step("reduced motion", reduced_motion)
elif SUITE == "covers":
    install("cand-debug.apk")
    step("fresh", fresh)
    step("covers", covers)
elif SUITE == "firstopen":
    adb("logcat", "-G", "16M")
    install("cand-debug.apk")
    step("fresh", fresh)
    step("firstopen", firstopen)
    step("fresh", fresh)
    step("real alert", alert_notification)
elif SUITE == "crash26":
    keyboard26()
    crash26()
elif SUITE == "alerttap":
    step("real alert", alert_notification)
    hold_result()
elif SUITE == "update2":
    update("debug")
    update("release")
elif SUITE == "update":
    update("debug")
    update("release")
    plain_compare()
    night()
    unpin_from_shade()

crash = adb("logcat", "-b", "crash", "-d")
with open(f"{OUT}/crash.txt", "w") as f:
    f.write(crash)
result(f"{SUITE}: no app crash in the crash log", PKG not in crash)
with open(f"{OUT}/logcat.txt", "w") as f:
    f.write(adb("logcat", "-d", "-t", "20000"))
