#!/usr/bin/env python3
"""iPhone Duo App Store screenshots for FanDeck.

Sizes:
  Closed (cover/outer): 1398 x 2034
  Open (inner):         2853 x 2007

Style: same as the existing marketing set — white border with rounded
corners, caption above, drop-shadow, on the same green gradient
background used by the fandeck assets.

Usage:
  uv run --no-project --with playwright --with pillow python duo.py
"""
import pathlib

from PIL import Image
from playwright.sync_api import sync_playwright

import build as b

HERE = pathlib.Path(__file__).resolve().parent
FINAL = HERE / "final"
SCR = pathlib.Path.home() / ".hermes/cache/scratch"

# Raw Duo screenshots from ios-duo-screenshots.sh; adapt to another checkout if needed.
DUO_DIR = SCR / "fd/duo-screenshots"
if not DUO_DIR.exists():
    DUO_DIR = pathlib.Path.home() / "Code/fandeck-android-t2886-work/build/ios-duo-screenshots"

# Duo sizes
CW, CH = 1398, 2034   # closed (cover)
OW, OH = 2853, 2007   # open (inner)

# The same card CSS and gradient background from assets.py (copy of FCSS)
FCSS = b.CARD_CSS + """body{background:radial-gradient(ellipse 85% 75% at 50% 38%,#fff 0%,#F6FAF6 38%,#DDEBE0 76%,#BFD8C8 100%);color:#0C4532}
.card{box-shadow:0 6px 10px rgba(24,60,42,.2),0 26px 50px rgba(24,60,42,.28)}
h1{font-weight:900;letter-spacing:-.025em;line-height:1.1;text-align:center}h1 em{font-style:normal;color:#B4720A}
.tick{text-anchor:middle;font-weight:400;fill:#5d7568}.tick.on{font-weight:900;fill:#0C4532}"""

JOBS = []


def h1(text, top, size, w):
    return f'<h1 class="abs" style="left:0;width:{w}px;top:{top}px;font-size:{size}px">{text}</h1>'


def crop_html(img_path, W, x0, y0, x1, y1, pw):
    """Embed a cropped screenshot inside a container."""
    k = pw / (x1 - x0)
    h = int((y1 - y0) * k)
    return (f'<div style="width:{pw}px;height:{h}px;overflow:hidden;position:relative">'
            f'<img src="../../../build/ios-duo-screenshots/{img_path.name}" style="position:absolute;width:{(x1 - x0) * k:.2f}px;left:{-x0 * k:.2f}px;top:{-y0 * k:.2f}px"></div>')


def duo_shot(name, img_path, W, H, cap, top, size_px, pw, border_color="#fff"):
    """Wrap a raw screenshot in the Duo marketing style.

    Args:
        name: output filename
        img_path: path to the raw screenshot PNG
        W, H: output canvas size (1398x2034 or 2853x2007)
        cap: caption HTML (e.g. "Deal a table of<br><em>sports stars</em>")
        top: y position of the screenshot (below caption)
        size_px: (h1_size, h1_y) for the caption
        pw: width of the screenshot image on the canvas (leave margins)
        border_color: border colour for the screenshot frame
    """
    x = (W - pw) / 2
    body = (h1(cap, size_px[1], size_px[0], W)
            + f'<div class="abs" style="left:{x}px;top:{top}px;border-radius:64px;overflow:hidden;border:10px solid {border_color};box-shadow:0 10px 20px rgba(24,60,42,.2),0 40px 90px rgba(24,60,42,.32)">'
            + crop_html(img_path, W, 0, 0, W, H, pw - 20)
            + '</div>')
    JOBS.append((name, W, H, 1, f'<!doctype html><meta charset=utf-8><style>@font-face{{font-family:LatoApp;font-weight:900;src:url(\'../../../shared/src/androidMain/res/font/lato_black.ttf\')}}@font-face{{font-family:LatoApp;font-weight:400;src:url(\'../../../shared/src/androidMain/res/font/lato_regular.ttf\')}}*{{box-sizing:border-box;margin:0}}body{{position:relative;overflow:hidden}}.abs{{position:absolute}}{FCSS}</style>{body}'))


# ---------- Duo screenshots ----------

# Captions matching the existing set style
T_CAP = "Deal a table of<br><em>sports stars</em>"
C_CAP = "Every career,<br><em>on a card</em>"
S_CAP = "Find any athlete<br><em>in seconds</em>"

# Closed (cover) screenshots — 1398 x 2034
duo_shot("fandeck/duo-1-table.png", DUO_DIR / "duo-table-closed.png", CW, CH, T_CAP, 480, (130, 120), 1250)
duo_shot("fandeck/duo-2-card.png",  DUO_DIR / "duo-card-closed.png",  CW, CH, C_CAP, 480, (130, 120), 1250)
duo_shot("fandeck/duo-3-search.png", DUO_DIR / "duo-search-closed.png", CW, CH, S_CAP, 480, (130, 120), 1250)

# Open (inner) screenshots — 2853 x 2007
duo_shot("fandeck/duo-1-table-open.png",  DUO_DIR / "duo-table-open.png",  OW, OH, T_CAP, 480, (130, 120), 2660)
duo_shot("fandeck/duo-2-card-open.png",   DUO_DIR / "duo-card-open.png",   OW, OH, C_CAP, 480, (130, 120), 2660)
duo_shot("fandeck/duo-3-search-open.png", DUO_DIR / "duo-search-open.png", OW, OH, S_CAP, 480, (130, 120), 2660)


if __name__ == "__main__":
    errors = []
    with sync_playwright() as p:
        br = p.chromium.launch()
        for path, w, h, s, html in JOBS:
            f = FINAL / path
            f.parent.mkdir(parents=True, exist_ok=True)
            src = HERE / "out" / (path.replace("/", "_") + ".html")
            src.write_text(html)
            pg = br.new_page(viewport={"width": w, "height": h}, device_scale_factor=s)
            pg.on("pageerror", lambda e: errors.append(str(e)))
            pg.on("requestfailed", lambda r: errors.append(r.url))
            pg.goto(f"file://{src}")
            pg.evaluate("document.fonts.ready")
            pg.wait_for_timeout(300)
            pg.screenshot(path=f)
            pg.close()
            im = Image.open(f).convert("RGB")
            assert im.size == (w * s, h * s), (path, im.size)
            im.save(f)
        br.close()

    print("errors", errors)
    print("files", len(JOBS))

    # Verify sizes
    for path, w, h, *_ in JOBS:
        im = Image.open(FINAL / path)
        print(f"  {path}: {im.size} (expected {w}x{h})")
        assert im.size == (w, h), f"{path}: {im.size} != {w}x{h}"

    # Copy to store/ios/marketing/ (flat, matching existing naming)
    store_dir = pathlib.Path.home() / "Code/fandeck-android-t2886/store/ios/marketing"
    store_dir.mkdir(parents=True, exist_ok=True)
    for path, *_ in JOBS:
        basename = path.replace("fandeck/", "")  # "duo-1-table.png" etc.
        dst = store_dir / basename
        im = Image.open(FINAL / path)
        im.save(dst)
        print(f"  -> {dst}")

    print("Done")
