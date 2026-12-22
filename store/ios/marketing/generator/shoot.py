#!/usr/bin/env python3
"""Render out/*.html to 5244 x 2950 PNGs without alpha, plus a review sheet with the crops."""
import pathlib

from PIL import Image, ImageDraw, ImageFont
from playwright.sync_api import sync_playwright

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
SAFE = (1921, 660, 1921 + 1402, 660 + 962)
FONT = ImageFont.truetype("/usr/share/fonts/truetype/lato/Lato-Bold.ttf", 34)
NAMES = ["wotw_a", "wotw_b", "fandeck_a", "fandeck_b"]

with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={"width": 2622, "height": 1475}, device_scale_factor=2)
    errors = []
    pg.on("pageerror", lambda e: errors.append(str(e)))
    for n in NAMES:
        pg.goto(f"file://{OUT}/{n}.html")
        pg.evaluate("document.fonts.ready")
        pg.wait_for_timeout(500)
        pg.screenshot(path=OUT / f"{n}.png")
        im = Image.open(OUT / f"{n}.png").convert("RGB")
        assert im.size == (5244, 2950), im.size
        im.save(OUT / f"{n}.png")
    b.close()
    print("errors", errors)

for app in ("wotw", "fandeck"):
    sheet = Image.new("RGB", (1960, 1290), "#f4f1ea")
    d = ImageDraw.Draw(sheet)
    for i, v in enumerate("ab"):
        im = Image.open(OUT / f"{app}_{v}.png")
        y = 60 + i * 640
        full = im.resize((960, 540), Image.LANCZOS)
        sheet.paste(full, (20, y))
        d.text((20, y - 46), f"{v.upper()}: full image", font=FONT, fill="#222")
        # Tightest crops: header on an upright iPhone (about square) and search results (3:2)
        sq = im.crop((2622 - 1475, 0, 2622 + 1475, 2950)).resize((540, 540), Image.LANCZOS)
        sheet.paste(sq, (1000, y))
        d.text((1000, y - 46), "iPhone, upright (approx.)", font=FONT, fill="#222")
        safe = im.crop(SAFE).resize((380, 261), Image.LANCZOS)
        sheet.paste(safe, (1560, y))
        d.text((1560, y - 46), "Always visible", font=FONT, fill="#222")
    sheet.save(OUT / f"{app}_sheet.png")
    for v in "ab":
        im = Image.open(OUT / f"{app}_{v}.png")
        im.resize((2098, 1180), Image.LANCZOS).save(OUT / f"{app}_{v}_view.jpg", quality=90)
        s = im.copy()
        ImageDraw.Draw(s).rectangle(SAFE, outline="#ff00ff", width=8)
        s.resize((2098, 1180), Image.LANCZOS).save(OUT / f"{app}_{v}_safe.jpg", quality=88)
