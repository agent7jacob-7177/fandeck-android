#!/usr/bin/env python3
"""Search images, captioned store screenshots and social images in the chosen looks
(Word of the World: stamps, FanDeck: career timeline).

  uv run --no-project --with playwright --with pillow python assets.py   -> final/<app>/*.png + review sheets
"""
import pathlib

from PIL import Image
from playwright.sync_api import sync_playwright

import build as b

HERE = pathlib.Path(__file__).resolve().parent
FINAL = HERE / "final"
SCR = pathlib.Path.home() / ".hermes/cache/scratch"
WI, WP = SCR / "wotw_shots/appstore-iphone-6.3in-1206x2622", SCR / "wotw_shots/ipad"
FI, FP = SCR / "fd/shots9/appstore-iphone-6.3in-1206x2622", SCR / "fd/shots9/appstore-ipad-13in-2064x2752"
ICON = {"wotw": b.CODE / "word-of-the-world-android/docs/play/icon-512.png", "fandeck": b.CODE / "fandeck-android/docs/play/icon-512.png"}
BADGE = HERE / "badge/app-store-black.svg"
JOBS = []

BASE = (f"@font-face{{font-family:LatoApp;font-weight:900;src:url('file://{b.FONT}/lato_black.ttf')}}"
        f"@font-face{{font-family:LatoApp;font-weight:400;src:url('file://{b.FONT}/lato_regular.ttf')}}"
        "*{box-sizing:border-box;margin:0}body{position:relative;overflow:hidden}.abs{position:absolute}")
WCSS = f"""body{{background:radial-gradient(ellipse 80% 70% at 50% 40%,#C9643B 0%,#B4532F 38%,#8F3F20 76%,#6A2810 100%);font-family:{b.SANS};color:#FFF6F1}}
text{{text-anchor:middle}}.word{{font-weight:800}}.lang{{font-weight:700;letter-spacing:.14em}}.tr{{font-weight:600}}.mean{{font-weight:500}}
h1{{font-weight:800;letter-spacing:-.025em;line-height:1.1;text-align:center}}h1 em{{font-style:normal;color:#FFDBCF}}"""
FCSS = b.CARD_CSS + """body{background:radial-gradient(ellipse 85% 75% at 50% 38%,#fff 0%,#F6FAF6 38%,#DDEBE0 76%,#BFD8C8 100%);color:#0C4532}
.card{box-shadow:0 6px 10px rgba(24,60,42,.2),0 26px 50px rgba(24,60,42,.28)}
h1{font-weight:900;letter-spacing:-.025em;line-height:1.1;text-align:center}h1 em{font-style:normal;color:#B4720A}
.tick{text-anchor:middle;font-weight:400;fill:#5d7568}.tick.on{font-weight:900;fill:#0C4532}"""


def job(path, w, h, scale, css, body):
    JOBS.append((path, w, h, scale, f"<!doctype html><meta charset=utf-8><style>{BASE}html,body{{width:{w}px;height:{h}px}}{css}</style>{body}"))


def waves(w, h, step=90):
    ps = "".join(f'<path d="M0,{y} q55,-34 110,0{" t110,0" * (w // 110 + 1)}"/>' for y in range(40, h + 40, step))
    return f'<svg class="abs" width="{w}" height="{h}" opacity=".16"><g fill="none" stroke="#FFF6F1" stroke-width="5">{ps}</g></svg>'


def h1(text, top, size, w):
    return f'<h1 class="abs" style="left:0;width:{w}px;top:{top}px;font-size:{size}px">{text}</h1>'


ST = {  # word: ink, tint
    "komorebi-jpn": ("#00523E", "#B8F0D6"), "cafune-por": ("#0B5A3C", "#CDEBD9"), "kefi-ell": ("#1D3F8A", "#D3E0FF"), "chai-hin": ("#7B1F3A", "#FFD3DA"),
    "bunna-amh": ("#6B3A00", "#FFE1B0"), "sabr-arb": ("#5A4A00", "#F6EBB0"), "noeul-kor": ("#8F2A14", "#FFD0BF"), "gamarjoba-kat": ("#0A5866", "#C9EEF2"),
    "sanuk-tha": ("#4B2A86", "#E4D8FF"), "whanau-mao": ("#7A2A00", "#FFDCC4"), "volana-mlg": ("#26306B", "#DFE1FF")}


def st(wid, x, y, w, rot, z=2):
    return b.stamp(wid, x, y, w, rot, *ST[wid], z)


def yr(i, x, y, w, rot, z=2):
    y_, k, n, club, a = (("2006", "mint", 27, "First club", 0), ("2010", "coral", 17, "Big move", 1), ("2014", "teal", 10, "Champions", 2), ("2018", "violet", 10, "Captain", 3),
                         ("2021", "plum", 10, "Back home", 1), ("2023", "sun", 10, "Record year", 2), ("2026", "ink", 10, "Next chapter", 0))[i]
    return b.year(x, y, w, rot, k, n, y_, club, a, z)


def rail(w, h, y, ticks, on=None, size=44):
    d = f'<path d="M-20 {y}H{w + 20}" stroke="#0B6B4B" stroke-width="9"/>'
    for x, t in ticks:
        o = t == on
        d += f'<circle cx="{x}" cy="{y}" r="{26 if o else 15}" fill="{"#0B6B4B" if o else "#FFB86A"}" stroke="#fff" stroke-width="8"/>'
        d += f'<text x="{x}" y="{y + size * (2.25 if o else 1.75)}" class="tick{" on" if o else ""}" font-size="{size * (1.3 if o else 1)}">{t}</text>'
    return f'<svg class="abs" width="{w}" height="{h}">{d}</svg>'


# ---------- search results, 3840 x 2560 ----------
job("wotw/search-3840x2560.png", 1920, 1280, 2, WCSS, waves(1920, 1280) + h1("One word a day,<br><em>from everywhere.</em>", 112, 132, 1920)
    + st("chai-hin", 570, 835, 400, -8) + st("sanuk-tha", 1350, 835, 400, 8) + st("kefi-ell", 222, 890, 340, 6, 1) + st("gamarjoba-kat", 1698, 890, 340, -6, 1) + st("komorebi-jpn", 960, 830, 510, -2, 9))
job("fandeck/search-3840x2560.png", 1920, 1280, 2, FCSS, rail(1920, 1280, 1130, [(205, "2010"), (560, "2014"), (960, "2018"), (1360, "2021"), (1715, "2023")], "2018")
    + h1("Every career <em>on a card</em>", 96, 138, 1920) + yr(1, 205, 770, 290, -5) + yr(2, 560, 735, 310, -3) + yr(4, 1360, 735, 310, 3) + yr(5, 1715, 770, 290, 5) + yr(3, 960, 675, 440, 0, 9))

# ---------- captioned screenshots ----------


def crop(img, iw, x0, y0, x1, y1, w):
    k = w / (x1 - x0)
    return (f'<div style="width:{w}px;height:{(y1 - y0) * k:.1f}px;overflow:hidden;position:relative"><img src="file://{img}" style="position:absolute;width:{iw * k:.2f}px;left:{-x0 * k:.2f}px;top:{-y0 * k:.2f}px"></div>')


def wshot(name, img, W, H, cap, top, size, pw, box=None, extra=""):
    # the screen as a big stamp: cream paper with perforated edges, running off the bottom
    pad, hole = pw * .042, pw * .018
    x = (W - pw) / 2
    y = top
    n = round(pw / (hole * 3.1))
    step = pw / n
    holes = "".join(f'<circle cx="{(i + .5) * step:.1f}" cy="0" r="{hole}"/>' for i in range(n))
    holes += "".join(f'<circle cx="{e}" cy="{(i + .5) * step:.1f}" r="{hole}"/>' for i in range(int((H - y) / step) + 1) for e in (0, pw))
    body = (waves(W, H) + h1(cap, size[1], size[0], W) + extra
            + f'<svg class="abs" style="left:{x}px;top:{y}px;filter:drop-shadow(0 24px 40px rgba(40,10,0,.5))" width="{pw}" height="{H - y + 60}"><mask id="m"><rect width="{pw}" height="{H}" fill="#fff"/><g>{holes}</g></mask><rect width="{pw}" height="{H}" fill="#FFF6F1" mask="url(#m)"/></svg>'
            + f'<div class="abs" style="left:{x + pad}px;top:{y + pad}px;border-radius:{pw * .012}px;overflow:hidden">{crop(img, W, *(box or (0, 0, W, H)), pw - 2 * pad)}</div>')
    job(name, W, H, 1, WCSS, body)


for i, (n, fi, cap) in enumerate((("today", "02-today", "A new word<br><em>every day</em>"), ("story", "08-word", "Its meaning,<br><em>sound and story</em>"), ("quiz", "09-quiz", "Then take<br><em>a quick quiz</em>")), 1):
    wshot(f"wotw/iphone-{i}-{n}.png", WI / f"{fi}.png", 1206, 2622, cap, 520, (142, 130), 1060)
    wshot(f"wotw/ipad-{i}-{n}.png", WP / f"{fi}.png", 2064, 2752, cap.replace("<br>", " "), 520, (136, 200), 1900, (282, 66, 1782, 1960) if n == "quiz" else (0, 66, 2064, 2752))


def fshot(name, img, W, H, cap, top, size, pw, zoom=None):
    x = (W - pw) / 2
    body = (h1(cap, size[1], size[0], W)
            + f'<div class="abs" style="left:{x}px;top:{top}px;border-radius:64px;overflow:hidden;border:10px solid #fff;box-shadow:0 10px 20px rgba(24,60,42,.2),0 40px 90px rgba(24,60,42,.32)">{crop(img, W, 0, 0, W, H, pw - 20)}</div>')
    if zoom:  # the card's own numbers, enlarged, over its photo
        box, zw, zy, pad = zoom
        side = int(str(pad).split()[-1])
        body += (f'<div class="abs" style="left:{(W - zw) / 2}px;top:{zy}px;width:{zw}px;padding:{pad}px;border-radius:56px;background:#F8FBF8;border:8px solid #FFB86A;box-shadow:0 20px 40px rgba(8,42,31,.35),0 50px 110px rgba(8,42,31,.45)">'
                 f'{crop(img, W, *box, zw - 2 * side - 16)}</div>')
    job(name, W, H, 1, FCSS, body)


T = "Deal a table of<br><em>sports stars</em>"
C = "Every goal,<br><em>broken down</em>"
fshot("fandeck/iphone-1-table.png", FI / "01-table.png", 1206, 2622, T, 520, (142, 130), 1070)
fshot("fandeck/ipad-1-table.png", FP / "01-table.png", 2064, 2752, T.replace("<br>", " "), 520, (136, 200), 1820)
fshot("fandeck/iphone-2-numbers.png", FI / "02-card.png", 1206, 2622, C, 520, (142, 130), 1070, ((46, 1137, 756, 1410), 1130, 928, 44))
fshot("fandeck/ipad-2-numbers.png", FP / "02-card.png", 2064, 2752, C.replace("<br>", " "), 520, (136, 200), 1820, ((432, 1415, 1208, 1713), 1560, 946, "101px 60"))


# ---------- social ----------
def foot(app, name, x, y, k=1.0, center=True):
    s = 118 * k
    return (f'<div class="abs" style="left:{x}px;top:{y}px;{"transform:translateX(-50%);" if center else ""}display:flex;align-items:center;gap:{26 * k}px;white-space:nowrap">'
            f'<img src="file://{ICON[app]}" style="width:{s}px;height:{s}px;border-radius:{s * .225}px;box-shadow:0 6px 16px rgba(0,0,0,.3)"><b style="font-size:{46 * k}px;font-weight:900;letter-spacing:-.01em">{name}</b>'
            f'<img src="file://{BADGE}" style="height:{86 * k}px;margin-left:{22 * k}px"></div>')


W1 = "One word a day,<br><em>from everywhere.</em>"
WN, FN = "Word of the World", "FanDeck"
job("wotw/social-square-1080.png", 1080, 1080, 1, WCSS, waves(1080, 1080) + h1(W1, 66, 98, 1080) + st("chai-hin", 230, 590, 320, -9) + st("sanuk-tha", 850, 590, 320, 9) + st("komorebi-jpn", 540, 590, 400, -2, 9) + foot("wotw", WN, 540, 910, .92))
job("wotw/social-story-1080x1920.png", 1080, 1920, 1, WCSS, waves(1080, 1920) + h1(W1, 290, 118, 1080) + st("bunna-amh", 146, 830, 250, -5) + st("gamarjoba-kat", 934, 830, 250, 5) + st("kefi-ell", 146, 1270, 250, 5) + st("sanuk-tha", 934, 1270, 250, -5)
    + st("komorebi-jpn", 540, 1050, 470, -2, 9) + foot("wotw", WN, 540, 1545, 1.0))
job("wotw/social-link-1200x630.png", 1200, 630, 2, WCSS, waves(1200, 630) + '<h1 class="abs" style="left:60px;top:130px;font-size:68px;text-align:left">' + W1 + "</h1>" + foot("wotw", WN, 60, 400, .64, False)
    + st("sanuk-tha", 1092, 350, 180, 6) + st("komorebi-jpn", 842, 315, 286, -2, 9))
F1 = "Every career<br><em>on a card</em>"
job("fandeck/social-square-1080.png", 1080, 1080, 1, FCSS, rail(1080, 1080, 820, [(190, "2014"), (540, "2018"), (890, "2021")], "2018", 32) + h1("Every career <em>on a card</em>", 62, 86, 1080)
    + yr(2, 190, 530, 250, -4) + yr(4, 890, 530, 250, 4) + yr(3, 540, 490, 350, 0, 9) + foot("fandeck", FN, 540, 935, .92))
job("fandeck/social-story-1080x1920.png", 1080, 1920, 1, FCSS, rail(1080, 1920, 1350, [(165, "2014"), (540, "2018"), (915, "2021")], "2018", 46) + h1(F1, 290, 130, 1080)
    + yr(2, 165, 1000, 250, -4) + yr(4, 915, 1000, 250, 4) + yr(3, 540, 960, 420, 0, 9) + foot("fandeck", FN, 540, 1545, 1.0))
job("fandeck/social-link-1200x630.png", 1200, 630, 2, FCSS, rail(1200, 630, 560, [(675, ""), (890, ""), (1105, "")], None, 1) + '<h1 class="abs" style="left:60px;top:110px;font-size:88px;text-align:left">' + F1 + "</h1>" + foot("fandeck", FN, 60, 380, .72, False)
    + yr(2, 675, 325, 158, -4) + yr(4, 1105, 325, 158, 4) + yr(3, 890, 290, 246, 0, 9))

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
    print("errors", errors, "files", len(JOBS))
    for app in ("wotw", "fandeck"):
        for kind, hh in (("iphone", 1300), ("ipad", 1100), ("social", 900), ("search", 1000)):
            ims = [Image.open(f) for f in sorted((FINAL / app).glob(f"{kind}*.png"))]
            ims = [i.resize((i.width * hh // i.height, hh), Image.LANCZOS) for i in ims]
            sheet = Image.new("RGB", (sum(i.width for i in ims) + 30 * (len(ims) + 1), hh + 60), "#f4f1ea")
            x = 30
            for i in ims:
                sheet.paste(i, (x, 30))
                x += i.width + 30
            sheet.save(HERE / "out" / f"sheet_{app}_{kind}.jpg", quality=90)
