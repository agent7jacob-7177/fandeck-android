#!/usr/bin/env python3
"""T18: the goldens beside the mockup they implement.

Usage: side_by_side.py MOCKUP_DIR SCREENSHOTS_DIR OUT.jpg

MOCKUP_DIR holds `screen_N.png`, a render of `main.html?only=N` (N is 0-based, so N=0 is screen 1),
made with a headless Chromium at 720x1520:
    chromium --headless --hide-scrollbars --window-size=720,1520 --virtual-time-budget=9000 \
        --screenshot=screen_N.png "file://.../docs/design/table/main.html?only=N"
SCREENSHOTS_DIR is app/src/test/screenshots. Needs Pillow.
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw

# (mockup screen index, title, golden in the screen's theme, golden at font scale 2)
ROWS = [
    (1, "1-2 · The deal at rest (reduce motion: no flight)", "a11y_table_reduce_motion", "a11y_table_first_deal_font2"),
    (2, "3 · Search, results as cards", "a11y_search_dark", "a11y_search_font2"),
    (4, "5 · Card + career rail", "a11y_overlay_rail_dark", "a11y_overlay_front_font2"),
    (5, "6 · Turn to 2009", "a11y_overlay_2009_dark", "a11y_overlay_2009_font2"),
    (7, "8 · Pin sheet", "a11y_sheet_pin_dark", "a11y_sheet_pin_font2"),
    (9, "10 · Dealt for you", "a11y_table_dark", "a11y_table_font2"),
    (10, "11 · Why these cards?", "a11y_sheet_why_dark", "a11y_sheet_why_font2"),
    (11, "12 · Light theme", "a11y_table_light", "a11y_sheet_why_light"),
]
HEIGHT = 640
GAP = 16
LABEL = 28


def fit(image: Image.Image) -> Image.Image:
    scale = HEIGHT / image.height
    return image.convert("RGB").resize((round(image.width * scale), HEIGHT), Image.LANCZOS)


def main(mockups: Path, goldens: Path, out: Path) -> None:
    rows = []
    for index, title, themed, large in ROWS:
        cells = [
            ("main.html", fit(Image.open(mockups / f"screen_{index}.png"))),
            (themed, fit(Image.open(goldens / f"{themed}.png"))),
            (large, fit(Image.open(goldens / f"{large}.png"))),
        ]
        rows.append((title, cells))
    width = max(sum(c.width for _, c in cells) + GAP * (len(cells) + 1) for _, cells in rows)
    height = len(rows) * (HEIGHT + LABEL * 2 + GAP) + GAP
    sheet = Image.new("RGB", (width, height), (10, 13, 11))
    draw = ImageDraw.Draw(sheet)
    y = GAP
    for title, cells in rows:
        draw.text((GAP, y), title, fill=(255, 184, 106))
        x = GAP
        for name, cell in cells:
            draw.text((x, y + LABEL), name, fill=(192, 201, 193))
            sheet.paste(cell, (x, y + LABEL * 2))
            x += cell.width + GAP
        y += HEIGHT + LABEL * 2 + GAP
    sheet.save(out, quality=82)


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]), Path(sys.argv[3]))
