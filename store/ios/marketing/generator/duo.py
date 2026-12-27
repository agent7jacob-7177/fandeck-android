#!/usr/bin/env python3
"""Captioned iPhone Duo store screenshots, closed and open, in the look of the iPhone and iPad sets.

  uv run --no-project --with playwright --with pillow python duo.py [raw-dir]   -> ../duo-*.png

raw-dir holds the captures of scripts/ios-duo-screenshots.sh (default: build/ios-duo-screenshots). The style is
assets.py's. Exits non-zero, and writes no picture, on a missing input, a failed request, a page error or a
picture whose app panel does not show its capture.
"""
import pathlib
import shutil
import sys
import tempfile

from PIL import Image, ImageChops, ImageStat
from playwright.sync_api import sync_playwright

import assets as a

HERE = pathlib.Path(__file__).resolve().parent
REPO = HERE.parents[3]
DEST = HERE.parent

CLOSED, OPEN = (1398, 2034), (2853, 2007)
# caption top, (font size, caption y), frame width: two caption lines when closed, one when open
LAYOUT = {CLOSED: (460, (150, 90), 1160), OPEN: (300, (132, 84), 2470)}
SHOTS = (("1-table", "table", "Deal a table of<br><em>sports stars</em>"),
         ("2-card", "card", "Every career,<br><em>on a card</em>"),
         ("3-search", "search", "Find any athlete<br><em>in seconds</em>"))


def pictures(raw):
    """(file name, size, raw capture, html) for the six pictures, built by assets.fshot."""
    for stem, screen, cap in SHOTS:
        for state, size, suffix in (("closed", CLOSED, ""), ("open", OPEN, "-open")):
            name, shot = f"duo-{stem}{suffix}.png", raw / f"duo-{screen}-{state}.png"
            top, caption, pw = LAYOUT[size]
            a.JOBS.clear()
            a.fshot(name, shot, *size, cap if size == CLOSED else cap.replace("<br>", " "), top, caption, pw)
            yield name, size, shot, a.JOBS[0][-1]


def check_inputs(raw):
    bad = [str(f) for f in (a.b.FONT / "lato_black.ttf", a.b.FONT / "lato_regular.ttf") if not f.is_file()]
    for _, screen, _ in SHOTS:
        for state, size in (("closed", CLOSED), ("open", OPEN)):
            shot = raw / f"duo-{screen}-{state}.png"
            if not shot.is_file():
                bad.append(f"{shot} is missing")
            elif Image.open(shot).size != size:
                bad.append(f"{shot} is {Image.open(shot).size}, not {size}")
    if bad:
        sys.exit("FAIL: inputs\n  " + "\n  ".join(bad))


def panel_error(picture, shot, size):
    """Why the middle of the app panel does not show the capture, or None."""
    (w, h), (top, _, pw) = size, LAYOUT[size]
    x, y, k = (w - pw) / 2 + 10, top + 10, (pw - 20) / w  # inside the 10 px frame
    seen_h = min(h * k, h - y)  # the frame may run off the bottom
    box = (round(x + (pw - 20) * .2), round(y + seen_h * .2), round(x + (pw - 20) * .8), round(y + seen_h * .8))
    got = Image.open(picture).convert("L").crop(box)
    want = Image.open(shot).convert("L").resize(got.size, Image.LANCZOS, box=tuple((v - o) / k for v, o in zip(box, (x, y, x, y))))
    detail = ImageStat.Stat(want).stddev[0]
    diff = ImageStat.Stat(ImageChops.difference(got, want)).mean[0]
    if detail < 10:
        return f"the capture itself is blank there (spread {detail:.1f})"
    if diff > 6:
        return f"the app panel does not show the capture (mean difference {diff:.1f} of 255)"
    return None


def render(jobs, work):
    """Screenshots every job into work and returns the errors."""
    errors = []
    with sync_playwright() as p:
        br = p.chromium.launch()
        for name, size, shot, html in jobs:
            src, out = work / f"{name}.html", work / name
            src.write_text(html)
            pg = br.new_page(viewport={"width": size[0], "height": size[1]})
            pg.on("pageerror", lambda e, n=name: errors.append(f"{n}: page error: {e}"))
            pg.on("requestfailed", lambda r, n=name: errors.append(f"{n}: request failed: {r.url}"))
            pg.goto(src.as_uri())
            pg.evaluate("document.fonts.ready")
            pg.wait_for_timeout(300)
            pg.screenshot(path=out)
            pg.close()
            Image.open(out).convert("RGB").save(out)  # the App Store takes no alpha
            if Image.open(out).size != size:
                errors.append(f"{name}: is {Image.open(out).size}, not {size}")
            elif why := panel_error(out, shot, size):
                errors.append(f"{name}: {why}")
        br.close()
    return errors


def main():
    raw = pathlib.Path(sys.argv[1] if len(sys.argv) > 1 else REPO / "build/ios-duo-screenshots").resolve()
    check_inputs(raw)
    with tempfile.TemporaryDirectory() as tmp:
        work = pathlib.Path(tmp)
        jobs = list(pictures(raw))
        if errors := render(jobs, work):
            sys.exit("FAIL:\n  " + "\n  ".join(errors))
        for name, *_ in jobs:
            shutil.copy(work / name, DEST / name)
            print(DEST / name)


if __name__ == "__main__":
    main()
