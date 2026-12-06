"""FanDeck launcher icon options (task 557): writes the vector drawables and renders the preview.

Run from the repo root:  python3 design/logo/build_logo.py

Each option is an adaptive icon: `ic_launcher_background.xml`, `ic_launcher_foreground.xml` and
`ic_launcher_monochrome.xml` under `design/logo/option-N/`, as Android VectorDrawables on the
108dp adaptive-icon canvas (everything that matters inside the 66dp safe circle). The preview
`design/logo/preview.png` is rendered from those XML files, not from the shapes below, so it shows
exactly what the files draw. Only Pillow is needed; the renderer reads the plain absolute
M/L/C/Z path data this script writes.

No logos, crests or ball designs: cards, a star, a letter F and a generic head-and-shoulders.
Colours are the app's own (ui/theme/Theme.kt and TableTokens.kt).
"""

from __future__ import annotations

import math
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
ANDROID = "http://schemas.android.com/apk/res/android"
K = 0.5523  # cubic handle length for a quarter circle

# The app's palette.
FELT_LIGHT = "#14634A"
FELT_DEEP = "#082A1F"
PRIMARY = "#0B6B4B"
MINT = "#B5F2D3"
FOIL = "#FFB86A"
FOIL_LIGHT = "#FFDCBA"
LINEN = "#F6FAF6"
WHITE = "#FFFFFF"
INK = "#181D1A"
MONO = "#FF000000"
CARD_W, CARD_H = 30.0, 30.0 * 136 / 98  # the app's card proportions


# ---------------------------------------------------------------- shapes, as lists of subpaths
Point = tuple[float, float]
Sub = list  # ("M", p) / ("L", p) / ("C", p1, p2, p) items, closed


def _rot(p: Point, centre: Point, degrees: float) -> Point:
    a = math.radians(degrees)
    x, y = p[0] - centre[0], p[1] - centre[1]
    return (centre[0] + x * math.cos(a) - y * math.sin(a), centre[1] + x * math.sin(a) + y * math.cos(a))


def _turn(sub: Sub, centre: Point, degrees: float) -> Sub:
    return [(cmd, *(_rot(p, centre, degrees) for p in pts)) for cmd, *pts in sub]


def rrect(cx: float, cy: float, w: float, h: float, r: float, turn: float = 0.0) -> Sub:
    x0, y0, x1, y1 = cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2
    k = r * K
    sub = [
        ("M", (x0 + r, y0)),
        ("L", (x1 - r, y0)),
        ("C", (x1 - r + k, y0), (x1, y0 + r - k), (x1, y0 + r)),
        ("L", (x1, y1 - r)),
        ("C", (x1, y1 - r + k), (x1 - r + k, y1), (x1 - r, y1)),
        ("L", (x0 + r, y1)),
        ("C", (x0 + r - k, y1), (x0, y1 - r + k), (x0, y1 - r)),
        ("L", (x0, y0 + r)),
        ("C", (x0, y0 + r - k), (x0 + r - k, y0), (x0 + r, y0)),
    ]
    return _turn(sub, (cx, cy), turn)


def circle(cx: float, cy: float, r: float) -> Sub:
    k = r * K
    return [
        ("M", (cx, cy - r)),
        ("C", (cx + k, cy - r), (cx + r, cy - k), (cx + r, cy)),
        ("C", (cx + r, cy + k), (cx + k, cy + r), (cx, cy + r)),
        ("C", (cx - k, cy + r), (cx - r, cy + k), (cx - r, cy)),
        ("C", (cx - r, cy - k), (cx - k, cy - r), (cx, cy - r)),
    ]


def poly(points: list[Point], centre: Point | None = None, turn: float = 0.0) -> Sub:
    sub = [("M", points[0])] + [("L", p) for p in points[1:]]
    return _turn(sub, centre, turn) if centre else sub


def star(cx: float, cy: float, outer: float, inner_ratio: float = 0.45, turn: float = 0.0) -> Sub:
    pts = []
    for i in range(10):
        r = outer if i % 2 == 0 else outer * inner_ratio
        a = math.radians(-90 + i * 36)
        pts.append((cx + r * math.cos(a), cy + r * math.sin(a)))
    return poly(pts, (cx, cy), turn)


def letter_f(cx: float, cy: float, h: float, turn: float = 0.0) -> Sub:
    """A bold geometric F, [h] tall, centred on ([cx], [cy])."""
    s = h / 32
    x0, y0 = cx - 9.5 * s, cy - 16 * s
    pts = [(0, 0), (20, 0), (20, 6.5), (7.5, 6.5), (7.5, 13), (17, 13), (17, 19.5), (7.5, 19.5), (7.5, 32), (0, 32)]
    return poly([(x0 + x * s, y0 + y * s) for x, y in pts], (cx, cy), turn)


def bust(cx: float, top: float, w: float, h: float) -> list[Sub]:
    """A generic head and shoulders: no face, no kit."""
    head_r = w * 0.2
    head = circle(cx, top + head_r, head_r)
    sy = top + head_r * 2 + w * 0.06
    yb = top + h
    half = w / 2
    shoulders = [
        ("M", (cx - half, yb)),
        ("C", (cx - half, sy + (yb - sy) * 0.25), (cx - half * 0.55, sy), (cx, sy)),
        ("C", (cx + half * 0.55, sy), (cx + half, sy + (yb - sy) * 0.25), (cx + half, yb)),
    ]
    return [head, shoulders]


def flatten(sub: Sub, steps: int = 8) -> list[Point]:
    pts: list[Point] = []
    for cmd, *ps in sub:
        if cmd in ("M", "L"):
            pts.append(ps[0])
        else:
            p0 = pts[-1]
            p1, p2, p3 = ps
            for i in range(1, steps + 1):
                t = i / steps
                mt = 1 - t
                pts.append(
                    (
                        mt**3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t**3 * p3[0],
                        mt**3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t**3 * p3[1],
                    )
                )
    return pts


def _clip(points: list[Point], axis: int, limit: float, keep_below: bool) -> list[Point]:
    """Sutherland-Hodgman against one axis-aligned half-plane."""
    inside = (lambda p: p[axis] <= limit) if keep_below else (lambda p: p[axis] >= limit)
    out: list[Point] = []
    for i, cur in enumerate(points):
        prev = points[i - 1]
        if inside(cur) != inside(prev):
            t = (limit - prev[axis]) / (cur[axis] - prev[axis])
            out.append((prev[0] + (cur[0] - prev[0]) * t, prev[1] + (cur[1] - prev[1]) * t))
        if inside(cur):
            out.append(cur)
    return out


def minus_card(sub: Sub, cx: float, cy: float, w: float, h: float, turn: float, gap: float) -> list[Sub]:
    """The convex shape [sub] less a [w] x [h] card at ([cx], [cy]) turned by [turn] and grown by
    [gap]: the slivers of a card behind it that show. A VectorDrawable cannot erase, so the
    monochrome layers draw these instead of a back card under a front one."""
    pts = [_rot(p, (cx, cy), -turn) for p in flatten(sub)]
    left, right, top, bottom = cx - w / 2 - gap, cx + w / 2 + gap, cy - h / 2 - gap, cy + h / 2 + gap
    pieces = [
        _clip(pts, 0, left, True),
        _clip(pts, 0, right, False),
        _clip(_clip(_clip(pts, 0, left, False), 0, right, True), 1, top, True),
        _clip(_clip(_clip(pts, 0, left, False), 0, right, True), 1, bottom, False),
    ]
    # Slivers thinner than a hairline at launcher size would only read as noise.
    return [poly([_rot(p, (cx, cy), turn) for p in piece]) for piece in pieces if _area(piece) >= MIN_SLIVER]


MIN_SLIVER = 12.0  # dp²


def _area(points: list[Point]) -> float:
    return abs(sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(points, points[1:] + points[:1]))) / 2


# ---------------------------------------------------------------- the three options
# A layer is a list of (fill colour, alpha, even-odd?, [subpaths]).
def option_1():
    """Fanned hand: three cards fanned on felt, the front one with a green star."""
    bg = [(FELT_LIGHT, 1.0, False, [rrect(54, 54, 108, 108, 0)])]
    pivot = (54, 78)
    cy = 56
    left = rrect(54, cy, CARD_W, CARD_H, 3.5)
    fg = [
        (FOIL, 1.0, False, [_turn(left, pivot, -20)]),
        (FOIL_LIGHT, 1.0, False, [_turn(left, pivot, 20)]),
        (WHITE, 1.0, False, [rrect(54, cy, CARD_W, CARD_H, 3.5)]),
        (PRIMARY, 1.0, False, [star(54, cy, 10)]),
    ]
    # Monochrome: the front card with the star cut out, and the slivers of the back cards that
    # show past it, 2.5dp clear of it.
    backs = [p for t in (-20, 20) for p in minus_card(_turn(left, pivot, t), 54, cy, CARD_W, CARD_H, 0, 2.5)]
    mono = [
        (MONO, 1.0, False, backs),
        (MONO, 1.0, True, [rrect(54, cy, CARD_W, CARD_H, 3.5), star(54, cy, 10)]),
    ]
    return bg, fg, mono


def option_2():
    """F card: a green card tilted on linen, a bold F cut out of it and a foil pip in its corner."""
    bg = [(LINEN, 1.0, False, [rrect(54, 54, 108, 108, 0)])]
    turn = -8
    c = (55, 54)
    w, h = 36, 36 * 136 / 98
    card = rrect(*c, w, h, 4.5, turn)
    back = rrect(c[0] + 3, c[1] + 1, w, h, 4.5, 7)
    f = letter_f(c[0] - 1, c[1] + 2, 26, turn)
    pip = _turn(star(c[0] + 10.5, c[1] - 17, 5.2), c, turn)
    fg = [
        (MINT, 1.0, False, [back]),
        (PRIMARY, 1.0, False, [card]),
        (WHITE, 1.0, False, [f]),
        (FOIL, 1.0, False, [pip]),
    ]
    mono = [
        (MONO, 1.0, False, minus_card(back, *c, w, h, turn, 2.5)),
        (MONO, 1.0, True, [card, f, pip]),
    ]
    return bg, fg, mono


def option_3():
    """Star player: a deep-green card with a generic head and shoulders under a foil star, on amber."""
    bg = [(FOIL, 1.0, False, [rrect(54, 54, 108, 108, 0)])]
    c = (54, 55)
    w, h = 38, 38 * 136 / 98
    card = rrect(*c, w, h, 5, 6)
    figure = [_turn(s, c, 6) for s in bust(c[0], c[1] - 6, 22, 21)]
    figure[1] = figure[1] + [("L", _rot((c[0] - 11, c[1] + 15), c, 6))]  # close the shoulders flat
    top_star = _turn(star(c[0], c[1] - 15, 6.5), c, 6)
    fg = [
        (FELT_DEEP, 1.0, False, [card]),
        (WHITE, 1.0, False, figure),
        (FOIL, 1.0, False, [top_star]),
    ]
    inner = rrect(*c, w - 5, h - 5, 3, 6)
    mono = [
        (MONO, 1.0, True, [card, inner]),
        (MONO, 1.0, False, figure + [top_star]),
    ]
    return bg, fg, mono


OPTIONS = {1: option_1, 2: option_2, 3: option_3}
TITLES = {1: "1  Fanned hand", 2: "2  F card", 3: "3  Star player"}


# ---------------------------------------------------------------- writing the vector drawables
def _num(v: float) -> str:
    return f"{v:.2f}".rstrip("0").rstrip(".")


def path_data(subs: list[Sub]) -> str:
    out = []
    for sub in subs:
        for cmd, *pts in sub:
            out.append(cmd + " ".join(f"{_num(x)},{_num(y)}" for x, y in pts))
        out.append("Z")
    return " ".join(out)


def write_vector(path: Path, layer, comment: str, erase_gap: bool = False) -> None:
    lines = [
        '<?xml version="1.0" encoding="utf-8"?>',
        f"<!-- {comment} -->",
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
        '    android:width="108dp"',
        '    android:height="108dp"',
        '    android:viewportWidth="108"',
        '    android:viewportHeight="108">',
    ]
    for colour, alpha, even_odd, subs in layer:
        attrs = [f'android:fillColor="{colour}"']
        if alpha < 1:
            attrs.append(f'android:fillAlpha="{_num(alpha)}"')
        if even_odd:
            attrs.append('android:fillType="evenOdd"')
        attrs.append(f'android:pathData="{path_data(subs)}"')
        lines.append("    <path\n        " + "\n        ".join(attrs) + " />")
    lines.append("</vector>")
    path.write_text("\n".join(lines) + "\n")


# ---------------------------------------------------------------- rendering the XML back
TOKEN = re.compile(r"([MLCZ])([^MLCZ]*)")


def parse_path(data: str) -> list[list[Point]]:
    """Flattens absolute M/L/C/Z path data into closed polygons."""
    polys: list[list[Point]] = []
    cur: list[Point] = []
    for cmd, args in TOKEN.findall(data):
        nums = [float(v) for v in re.findall(r"-?\d+(?:\.\d+)?", args)]
        pts = list(zip(nums[0::2], nums[1::2]))
        if cmd == "M":
            if cur:
                polys.append(cur)
            cur = [pts[0]]
        elif cmd == "L":
            cur.extend(pts)
        elif cmd == "C":
            p0 = cur[-1]
            p1, p2, p3 = pts
            for i in range(1, 13):
                t = i / 12
                mt = 1 - t
                cur.append(
                    (
                        mt**3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t**3 * p3[0],
                        mt**3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t**3 * p3[1],
                    )
                )
        elif cmd == "Z" and cur:
            polys.append(cur)
            cur = []
    if cur:
        polys.append(cur)
    return polys


def render_vector(path: Path, size: int, tint: tuple[int, int, int] | None = None) -> Image.Image:
    """Draws a VectorDrawable onto a transparent [size] square, [tint]ed if given (a mono layer)."""
    root = ET.parse(path).getroot()
    scale = size / float(root.get(f"{{{ANDROID}}}viewportWidth"))
    image = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for node in root.iter("path"):
        colour = node.get(f"{{{ANDROID}}}fillColor")
        alpha = float(node.get(f"{{{ANDROID}}}fillAlpha", "1"))
        even_odd = node.get(f"{{{ANDROID}}}fillType") == "evenOdd"
        mask = Image.new("L", (size, size), 0)
        for polygon in parse_path(node.get(f"{{{ANDROID}}}pathData")):
            one = Image.new("L", (size, size), 0)
            ImageDraw.Draw(one).polygon([(x * scale, y * scale) for x, y in polygon], fill=255)
            mask = ImageChops.logical_xor(mask.convert("1"), one.convert("1")).convert("L") if even_odd else ImageChops.lighter(mask, one)
        rgb = tint or tuple(int(colour.lstrip("#")[-6:][i : i + 2], 16) for i in (0, 2, 4))
        fill = Image.new("RGBA", (size, size), (*rgb, 255))
        fill.putalpha(mask.point(lambda v: int(v * alpha)))
        image = Image.alpha_composite(image, fill)
    return image


SS = 4  # supersampling


def squircle_mask(size: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    n = 4.0
    r = size / 2
    pts = []
    for i in range(720):
        a = 2 * math.pi * i / 720
        c, s = math.cos(a), math.sin(a)
        pts.append((r + r * math.copysign(abs(c) ** (2 / n), c), r + r * math.copysign(abs(s) ** (2 / n), s)))
    ImageDraw.Draw(mask).polygon(pts, fill=255)
    return mask


def circle_mask(size: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, size - 1, size - 1), fill=255)
    return mask


def launcher_icon(folder: Path, px: int, shape: str, themed: tuple | None = None) -> Image.Image:
    """The icon as a launcher shows it: the middle 72 of the 108dp canvas, masked to [shape]."""
    full = round(px * 108 / 72) * SS
    if themed:
        fg_rgb, bg_rgb = themed
        layers = Image.new("RGBA", (full, full), (*bg_rgb, 255))
        layers = Image.alpha_composite(layers, render_vector(folder / "ic_launcher_monochrome.xml", full, fg_rgb))
    else:
        layers = render_vector(folder / "ic_launcher_background.xml", full)
        layers = Image.alpha_composite(layers, render_vector(folder / "ic_launcher_foreground.xml", full))
    inset = (full - px * SS) // 2
    shown = layers.crop((inset, inset, inset + px * SS, inset + px * SS))
    mask = circle_mask(px * SS) if shape == "circle" else squircle_mask(px * SS)
    shown.putalpha(ImageChops.multiply(shown.getchannel("A"), mask))
    return shown.resize((px, px), Image.LANCZOS)


def font(size: int, bold: bool = False):
    name = "DejaVuSans-Bold.ttf" if bold else "DejaVuSans.ttf"
    try:
        return ImageFont.truetype(f"/usr/share/fonts/truetype/dejavu/{name}", size)
    except OSError:
        return ImageFont.load_default()


def preview(out: Path) -> None:
    icon = 144  # 48dp at xxhdpi, a launcher icon's size on a phone like the Pixel
    big = 288
    gap = 36
    walls = {"Light wallpaper": ((236, 240, 236), INK), "Dark wallpaper": ((24, 28, 26), "#E6EEE7")}
    # Themed icons: Material You tints the monochrome layer from the wallpaper (greens here).
    themed = {"Light wallpaper": ((15, 59, 43), (204, 232, 218)), "Dark wallpaper": ((181, 242, 211), (28, 53, 43))}
    cols = ["circle", "squircle", "themed"]
    label_w = big + gap * 2
    group_w = len(cols) * (icon + gap) + gap
    width = label_w + group_w * 2
    row_h = big + gap * 2
    head = 120
    height = head + row_h * len(OPTIONS) + 40
    sheet = Image.new("RGB", (width, height), (255, 255, 255))
    draw = ImageDraw.Draw(sheet)
    draw.text((gap, 24), "FanDeck launcher icon options (task 557)", fill=INK, font=font(34, True))
    draw.text((gap, 70), "Adaptive icon: background + foreground, and the monochrome layer as a themed icon. Not applied.", fill="#404943", font=font(20))
    for g, (wall, (wall_rgb, ink)) in enumerate(walls.items()):
        x0 = label_w + g * group_w
        draw.rectangle((x0, head - 10, x0 + group_w - 8, height - 30), fill=wall_rgb)
        draw.text((x0 + gap, head), wall, fill=ink, font=font(20, True))
        for i, c in enumerate(cols):
            draw.text((x0 + gap + i * (icon + gap), head + 32), c, fill=ink, font=font(18))
    for r, n in enumerate(OPTIONS):
        folder = HERE / f"option-{n}"
        y = head + 40 + r * row_h + gap
        draw.text((gap, y - 30), TITLES[n], fill=INK, font=font(24, True))
        sheet.paste(launcher_icon(folder, big, "squircle"), (gap, y + 6), launcher_icon(folder, big, "squircle"))
        for g, wall in enumerate(walls):
            x0 = label_w + g * group_w
            for i, c in enumerate(cols):
                img = launcher_icon(folder, icon, c if c != "themed" else "circle", themed[wall] if c == "themed" else None)
                sheet.paste(img, (x0 + gap + i * (icon + gap), y + 60), img)
                draw.text(
                    (x0 + gap + i * (icon + gap) + icon // 2 - 24, y + 60 + icon + 8),
                    "FanDeck",
                    fill=walls[wall][1],
                    font=font(16),
                )
    sheet.save(out, optimize=True)


def main() -> int:
    for n, build in OPTIONS.items():
        folder = HERE / f"option-{n}"
        folder.mkdir(exist_ok=True)
        bg, fg, mono = build()
        doc = (build.__doc__ or "").strip()
        write_vector(folder / "ic_launcher_background.xml", bg, f"Option {n} background. {doc}")
        write_vector(folder / "ic_launcher_foreground.xml", fg, f"Option {n} foreground. {doc}")
        write_vector(folder / "ic_launcher_monochrome.xml", mono, f"Option {n} monochrome (themed icons).")
    preview(HERE / "preview.png")
    print("wrote", HERE / "preview.png")
    return 0


if __name__ == "__main__":
    sys.exit(main())
