#!/usr/bin/env python3
"""App Store header designs for Word of the World and FanDeck (universal asset, 5244 x 2950).

  python3 build.py            write out/*.html at half size (2622 x 1475 CSS px, rendered at 2x)
Safe area in CSS px: x 960.5-1661.5, y 330-811. Everything that matters is inside it.
"""
import json
import math
import pathlib

HERE = pathlib.Path(__file__).resolve().parent
OUT = HERE / "out"
CODE = pathlib.Path.home() / "Code"
WOTW = CODE / "word-of-the-world-android/shared/src/commonMain/composeResources/files"
FONT = CODE / "fandeck-android/shared/src/androidMain/res/font"
W, H = 2622, 1475
CX, CY = 1311, 570.5
COUNTRIES = json.loads((WOTW / "map/countries.json").read_text())["countries"]
WORDS = {w["id"]: w for w in json.loads((WOTW / "content/pack.json").read_text())["words"]}
SANS = '"Noto Sans","Noto Sans CJK JP","Noto Sans Devanagari","Noto Sans Ethiopic","Noto Sans Arabic","Noto Sans Georgian",' \
       '"Noto Sans Thai","Noto Sans Tamil","Noto Sans Hebrew","Noto Sans CJK KR",sans-serif'


def page(name, css, body):
    OUT.mkdir(exist_ok=True)
    (OUT / f"{name}.html").write_text(
        f"<!doctype html><html lang=en><meta charset=utf-8><title>{name}</title><style>"
        f"@font-face{{font-family:LatoApp;font-weight:900;src:url('file://{FONT}/lato_black.ttf')}}"
        f"@font-face{{font-family:LatoApp;font-weight:400;src:url('file://{FONT}/lato_regular.ttf')}}"
        f"*{{box-sizing:border-box;margin:0}}html,body{{width:{W}px;height:{H}px;overflow:hidden}}"
        f"body{{position:relative}}.abs{{position:absolute}}{css}</style>{body}")


# ---------- Word of the World ----------

def ortho(lon, lat, lon0, lat0, r):
    a, b, a0, b0 = map(math.radians, (lon, lat, lon0, lat0))
    c = math.sin(b0) * math.sin(b) + math.cos(b0) * math.cos(b) * math.cos(a - a0)
    x = math.cos(b) * math.sin(a - a0)
    y = math.cos(b0) * math.sin(b) - math.sin(b0) * math.cos(b) * math.cos(a - a0)
    return x * r, -y * r, c


def densify(ring, step=2.0):
    out = []
    for (x1, y1), (x2, y2) in zip(ring, ring[1:]):
        n = max(1, int(max(abs(x2 - x1), abs(y2 - y1)) / step))
        out += [(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n) for i in range(n)]
    return out


def globe(r, lon0, lat0, lit):
    paths = []
    for iso, c in COUNTRIES.items():
        d = ""
        for ring in c["polygons"]:
            pts = []
            for lon, lat in densify(ring + [ring[0]]):
                x, y, cos = ortho(lon, lat, lon0, lat0, r)
                if cos < 0:  # behind the horizon: push to the rim
                    k = r / max(1e-6, math.hypot(x, y))
                    x, y = x * k, y * k
                pts.append((x, y, cos))
            if any(p[2] > 0 for p in pts):
                d += "M" + "L".join(f"{x:.1f},{y:.1f}" for x, y, _ in pts) + "Z"
        if d:
            paths.append(f'<path d="{d}" class="{"lit" if iso in lit else "land"}"/>')
    grat = ""
    for lat in range(-60, 90, 15):
        grat += line([(lon, lat) for lon in range(-180, 181, 3)], r, lon0, lat0)
    for lon in range(-180, 180, 15):
        grat += line([(lon, lat) for lat in range(-90, 91, 3)], r, lon0, lat0)
    return "".join(paths), f'<path d="{grat}" class="grat"/>'


def line(points, r, lon0, lat0):
    d, pen = "", False
    for lon, lat in points:
        x, y, c = ortho(lon, lat, lon0, lat0, r)
        d += f"{'L' if pen else 'M'}{x:.1f},{y:.1f}" if c > 0 else ""
        pen = c > 0
    return d


def wotw_a():
    r, gx, gy, lon0, lat0 = 1060, CX, 1640, 58, -8
    # word id, and where its label sits relative to the pin
    pins = [("gamarjoba-kat", -70, -84), ("toi-kaz", 60, -80), ("nutag-mon", 110, -60), ("noeul-kor", 150, 40),
            ("kefi-ell", -130, -40), ("biciulis-lit", -150, -50), ("bunna-amh", -110, 60), ("sabr-arb", 20, 86),
            ("chai-hin", 60, 88), ("sanuk-tha", 120, 60), ("huzun-tur", 0, 0)][:-1]
    lit = {WORDS[i]["regions"][0]["country_iso2"] for i, _, _ in pins}
    land, grat = globe(r, lon0, lat0, lit)
    marks = ""
    for wid, dx, dy in pins:
        w = WORDS[wid]
        g = w["regions"][0]
        x, y, c = ortho(g["lon"], g["lat"], lon0, lat0, r)
        assert c > 0.05, wid
        px, py = gx + x, gy + y
        assert py + max(dy, 0) < H - 50, (wid, py)
        marks += (f'<svg class="abs" style="left:0;top:0" width="{W}" height="{H}"><line x1="{px}" y1="{py}" x2="{px + dx}" y2="{py + dy}" stroke="#FFDBCF" stroke-width="3" opacity=".7"/>'
                  f'<circle cx="{px}" cy="{py}" r="9" fill="#FFB59C"/><circle cx="{px}" cy="{py}" r="20" fill="none" stroke="#FFB59C" stroke-width="3" opacity=".5"/></svg>'
                  f'<div class="abs chip" style="left:{px + dx}px;top:{py + dy}px"><b>{w["word"]}</b><i>{SHORT[wid]}</i></div>')
    stars = "".join(f'<circle cx="{(i * 947) % W}" cy="{(i * i * 37 + i * 211) % 900}" r="{1.5 + (i % 3)}" fill="#fff" opacity="{0.12 + (i % 5) * .08:.2f}"/>' for i in range(110))
    page("wotw_a", f"""
body{{background:radial-gradient(ellipse 62% 78% at 50% 62%,#1F7A72 0%,#1B5A78 34%,#26306B 66%,#141838 100%);font-family:{SANS};color:#fff}}
.land{{fill:#5FB39A;stroke:#5FB39A;stroke-width:2.5}} .lit{{fill:#B8F0D6;stroke:#B8F0D6;stroke-width:2.5}} .grat{{fill:none;stroke:#fff;stroke-width:1.6;opacity:.13}}
h1{{left:{CX - 700}px;width:1400px;top:338px;text-align:center;font-size:80px;line-height:1.08;font-weight:800;letter-spacing:-2.5px;text-shadow:0 4px 30px rgba(10,17,66,.5)}}
h1 em{{font-style:normal;color:#FFDBCF}}
.chip{{transform:translate(-50%,-50%);background:#FFF6F1;color:#3A0B00;border-radius:20px;padding:10px 24px 12px;text-align:center;box-shadow:0 14px 34px rgba(5,10,40,.45);white-space:nowrap}}
.chip b{{display:block;font-size:46px;line-height:1.25;font-weight:700}} .chip i{{display:block;font-style:normal;font-size:23px;line-height:1.2;color:#7B3118}}
""", f'<svg class="abs" width="{W}" height="{H}">{stars}</svg>'
         f'<svg class="abs" width="{W}" height="{H}"><defs><radialGradient id="g" cx=".42" cy=".12" r=".95"><stop offset="0" stop-color="#2C8E8A"/><stop offset=".5" stop-color="#1D4F86"/><stop offset="1" stop-color="#171B4A"/></radialGradient>'
         f'<radialGradient id="h"><stop offset=".86" stop-color="#8CD5B6" stop-opacity=".5"/><stop offset="1" stop-color="#8CD5B6" stop-opacity="0"/></radialGradient></defs>'
         f'<circle cx="{gx}" cy="{gy}" r="{r * 1.13}" fill="url(#h)"/><g transform="translate({gx},{gy})"><circle r="{r}" fill="url(#g)"/>{grat}{land}</g></svg>'
         f'<h1 class="abs">One word a day,<br><em>from everywhere.</em></h1>{marks}')


SHORT = {"komorebi-jpn": "sunlight through trees", "bunna-amh": "coffee", "chai-hin": "tea", "kefi-ell": "high spirits",
         "gamarjoba-kat": "hello", "sanuk-tha": "fun", "mezze-arb": "meze", "noeul-kor": "the glow at sunset",
         "nutag-mon": "homeland", "sabr-arb": "patience", "biciulis-lit": "buddy", "toi-kaz": "a feast", "cafune-por": "stroking someone's hair",
         "whanau-mao": "extended family", "volana-mlg": "moon", "krar-amh": "a lyre", "dhoani-div": "a fishing boat", "yak-bod": "yak"}


def country(iso, size):
    rings = COUNTRIES[iso]["polygons"]
    big = max(rings, key=lambda p: (max(x for x, _ in p) - min(x for x, _ in p)) * (max(y for _, y in p) - min(y for _, y in p)))
    cx0 = sum(x for x, _ in big) / len(big)
    rings = [p for p in rings if abs(sum(x for x, _ in p) / len(p) - cx0) < 25]
    lat = sum(y for _, y in big) / len(big)
    k = math.cos(math.radians(lat))
    xs = [x * k for p in rings for x, _ in p]
    ys = [-y for p in rings for _, y in p]
    s = size / max(max(xs) - min(xs), max(ys) - min(ys))
    ox, oy = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
    return "".join("M" + "L".join(f"{(x * k - ox) * s:.1f},{(-y - oy) * s:.1f}" for x, y in p) + "Z" for p in rings)


def stamp(wid, x, y, w, rot, ink, tint, z, blur=0):
    d = WORDS[wid]
    h = w * 1.24
    n, m = 13, 16
    hole = w / n * .29
    holes = "".join(f'<circle cx="{(i + .5) * w / n}" cy="{e}" r="{hole}"/>' for i in range(n) for e in (0, h))
    holes += "".join(f'<circle cx="{e}" cy="{(i + .5) * h / m}" r="{hole}"/>' for i in range(m) for e in (0, w))
    lang = d["language"]["name"].upper()
    size = min(w * .25, w * .74 / max(1, sum(1.0 if ord(c) > 0x2E80 else .80 if 0x10A0 <= ord(c) < 0x1100 else .64 for c in d["word"])))
    tr = d["transliteration"]
    latin = tr if tr != d["word"] else ""
    mid = f"m{wid.replace('-', '')}"
    p = w * .075
    return (f'<svg class="abs" style="left:{x - w / 2}px;top:{y - h / 2}px;z-index:{z};overflow:visible;transform:rotate({rot}deg);filter:drop-shadow(0 {w * .035}px {w * .05}px rgba(40,10,0,.45)) blur({blur}px)" width="{w}" height="{h}">'
            f'<mask id="{mid}"><rect width="{w}" height="{h}" fill="#fff"/><g fill="#000">{holes}</g></mask>'
            f'<g mask="url(#{mid})"><rect width="{w}" height="{h}" fill="#FFF6F1"/><rect x="{p}" y="{p}" width="{w - 2 * p}" height="{h - 2 * p}" fill="{tint}"/>'
            f'<path d="{country(d["regions"][0]["country_iso2"], w * .62)}" transform="translate({w / 2},{h * .37})" fill="{ink}" opacity=".17"/></g>'
            f'<text x="{w / 2}" y="{h * .16}" class="lang" fill="{ink}" font-size="{w * .052}">{lang}</text>'
            f'<text x="{w / 2}" y="{h * .47}" class="word" fill="{ink}" font-size="{size}">{d["word"]}</text>'
            f'<text x="{w / 2}" y="{h * .73}" class="tr" fill="{ink}" font-size="{w * .085}">{latin}</text>'
            f'<text x="{w / 2}" y="{h * (.82 if latin else .76)}" class="mean" fill="{ink}" font-size="{w * .061}">{SHORT[wid]}</text></svg>')


def wotw_b():
    s = [stamp("cafune-por", 255, 400, 400, -13, "#0B5A3C", "#CDEBD9", 1), stamp("kefi-ell", 225, 1010, 390, 7, "#1D3F8A", "#D3E0FF", 2),
         stamp("chai-hin", 700, 590, 400, -7, "#7B1F3A", "#FFD3DA", 4), stamp("bunna-amh", 640, 1170, 400, 9, "#6B3A00", "#FFE1B0", 3),
         stamp("sabr-arb", 1090, 1210, 380, -6, "#5A4A00", "#F6EBB0", 2), stamp("noeul-kor", 1545, 1220, 380, 5, "#8F2A14", "#FFD0BF", 2),
         stamp("gamarjoba-kat", 1990, 1160, 400, -8, "#0A5866", "#C9EEF2", 3), stamp("sanuk-tha", 1922, 585, 400, 7, "#4B2A86", "#E4D8FF", 4),
         stamp("whanau-mao", 2370, 400, 400, 12, "#7A2A00", "#FFDCC4", 1), stamp("volana-mlg", 2395, 1010, 390, -6, "#26306B", "#DFE1FF", 2)]
    s = ['<div class="abs" style="inset:0;filter:saturate(.9) brightness(.86)">' + "".join(s) + "</div>",
         stamp("komorebi-jpn", CX, CY, 366, -2, "#00523E", "#B8F0D6", 9)]
    page("wotw_b", f"""
body{{background:radial-gradient(ellipse 60% 75% at 50% 40%,#C9643B 0%,#B4532F 35%,#8F3F20 72%,#6A2810 100%);font-family:{SANS}}}
text{{text-anchor:middle}} .word{{font-weight:800}} .lang{{font-weight:700;letter-spacing:.14em}} .tr{{font-weight:600}} .mean{{font-weight:500}}
""", f'<svg class="abs" width="{W}" height="{H}" opacity=".16"><g fill="none" stroke="#FFF6F1" stroke-width="5">'
         + "".join(f'<path d="M0,{y} q55,-34 110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0 t110,0"/>' for y in range(40, 1500, 90))
         + f'</g></svg><div class="abs" style="left:{CX - 420}px;top:{CY - 420}px;width:840px;height:840px;border-radius:50%;background:radial-gradient(circle,rgba(255,219,207,.5),rgba(255,219,207,0) 68%);z-index:8"></div>' + "".join(s))


# ---------- FanDeck ----------

SHIRT = "M70 20 L40 32 L8 70 L36 96 L50 82 L50 186 Q100 194 150 186 L150 82 L164 96 L192 70 L160 32 L130 20 Q100 44 70 20Z"
KITS = {  # base, accent, pattern, number colour: made-up kits, no club's
    "violet": ("#5B3FA8", "#F6C453", "sash", "#fff"), "coral": ("#E8604C", "#23395B", "hoop", "#fff"), "teal": ("#12908E", "#0D5E6B", "halves", "#fff"),
    "sun": ("#C2410C", "#F2B632", "stripe", "#fff"), "ink": ("#23395B", "#7FD1AE", "chev", "#fff"), "mint": ("#7FD1AE", "#23395B", "sleeve", "#0F2A1F"),
    "plum": ("#7A2E5D", "#F7C9A9", "hoop", "#fff")}


def shirt(kit, num, uid):
    base, acc, pat, ink = KITS[kit]
    art = {"sash": '<path d="M40 40 L160 176 L160 206 L30 62Z"/>', "hoop": '<rect y="92" width="200" height="30"/><rect y="140" width="200" height="12"/>',
           "halves": '<rect x="100" width="100" height="200"/>', "stripe": '<rect x="62" width="14" height="200"/><rect x="93" width="14" height="200"/><rect x="124" width="14" height="200"/>',
           "chev": '<path d="M50 60 L100 86 L150 60 L150 76 L100 102 L50 76Z"/>', "sleeve": '<path d="M0 20 L50 26 L50 100 L0 110Z M200 20 L150 26 L150 100 L200 110Z"/>'}[pat]
    return (f'<svg viewBox="0 0 200 200" class="shirt"><defs><clipPath id="c{uid}"><path d="{SHIRT}"/></clipPath><linearGradient id="s{uid}" x1="0" x2="1"><stop offset="0" stop-color="#000" stop-opacity=".28"/><stop offset=".3" stop-color="#fff" stop-opacity=".1"/><stop offset=".62" stop-color="#fff" stop-opacity="0"/><stop offset="1" stop-color="#000" stop-opacity=".3"/></linearGradient></defs>'
            f'<g clip-path="url(#c{uid})"><rect width="200" height="200" fill="{base}"/><g fill="{acc}">{art}</g><rect width="200" height="200" fill="url(#s{uid})"/><path d="M70 20 Q100 44 130 20" fill="none" stroke="{acc}" stroke-width="9"/></g>'
            f'<text x="100" y="140" text-anchor="middle" font-family="LatoApp" font-weight="900" font-size="74" fill="{ink}" stroke="{base}" stroke-width="7" paint-order="stroke">{num}</text></svg>')


def bar(label, total, parts):
    seg = "".join(f'<i style="flex:{n};background:{c}"></i>' for (_, n), c in zip(parts, ("#0B6B4B", "#B4720A", "#4F8F74")))
    leg = "".join(f'<span><u style="background:{c}"></u>{k} {n}</span>' for (k, n), c in zip(parts, ("#0B6B4B", "#B4720A", "#4F8F74")))
    return f'<p class="tot"><b>{total}</b>{label}</p><div class="bar">{seg}</div><div class="leg">{leg}</div>'


N = [0]


def card(x, y, w, rot, kit, num, name, pos, stats="", z=1, tint="#CCE8DA"):
    N[0] += 1
    h = w * 1.44
    return (f'<div class="abs card" style="--u:{w / 100}px;left:{x - w / 2}px;top:{y - h / 2}px;width:{w}px;height:{h}px;transform:rotate({rot}deg);z-index:{z}"><div class="stock">'
            f'<div class="art{" tall" if not stats else ""}" style="background:radial-gradient(circle at 50% 35%,#fff,{tint} 75%)">{shirt(kit, num, N[0])}</div><h3>{name}</h3><h4>{pos}</h4>{stats}</div></div>')


def year(x, y, w, rot, kit, num, yr, club, awards, z=1):
    N[0] += 1
    h = w * 1.44
    return (f'<div class="abs card" style="--u:{w / 100}px;left:{x - w / 2}px;top:{y - h / 2}px;width:{w}px;height:{h}px;transform:rotate({rot}deg);z-index:{z}"><div class="stock face">'
            f'<div class="yr">{yr}</div><div class="kit">{shirt(kit, num, N[0])}</div><h5>{club}</h5><div class="aw">{"★ " * awards}</div></div></div>')


CARD_CSS = """
body{font-family:LatoApp,Lato,sans-serif}
.card{border-radius:calc(var(--u)*7);padding:calc(var(--u)*2.6);background:linear-gradient(135deg,#FFDCBA,#FFB86A 30%,#FFF3E6 48%,#E7A25A 70%,#FFB86A);box-shadow:0 calc(var(--u)*1) calc(var(--u)*1.5) rgba(0,0,0,.35),0 calc(var(--u)*7) calc(var(--u)*13) rgba(0,0,0,.38)}
.stock{width:100%;height:100%;border-radius:calc(var(--u)*4.8);overflow:hidden;background:linear-gradient(#fff,#F6FAF6 55%,#ECF1EC);color:#181D1A;padding-bottom:calc(var(--u)*3)}
.art{height:50%;display:flex;align-items:flex-end;justify-content:center;overflow:hidden}.art.tall{height:70%}
.art .shirt{height:94%;margin-bottom:-2%}
h3{font-size:calc(var(--u)*9.4);font-weight:900;margin:calc(var(--u)*4) calc(var(--u)*6) 0;letter-spacing:-.01em;white-space:nowrap}
h4{font-size:calc(var(--u)*5.2);font-weight:400;margin:calc(var(--u)*.6) calc(var(--u)*6) 0;color:#0B6B4B}
.tot{margin:calc(var(--u)*2.6) calc(var(--u)*6) 0;font-size:calc(var(--u)*4.2);font-weight:900;letter-spacing:.05em}.tot b{font-size:calc(var(--u)*11);color:#0B6B4B;margin-right:calc(var(--u)*2);letter-spacing:-.01em}
.bar{display:flex;gap:calc(var(--u)*.5);height:calc(var(--u)*2.8);margin:calc(var(--u)*.8) calc(var(--u)*6);border-radius:9px;overflow:hidden}
.leg{display:flex;gap:calc(var(--u)*3);margin:0 calc(var(--u)*6);font-size:calc(var(--u)*4);color:#404943;white-space:nowrap}.leg u{display:inline-block;width:calc(var(--u)*2.2);height:calc(var(--u)*2.2);border-radius:50%;margin-right:calc(var(--u)*1)}
.face{background:radial-gradient(ellipse at 50% 20%,#17735A,#0C4532 60%,#082A1F);color:#F6FAF6;text-align:center;position:relative}
.yr{font-size:calc(var(--u)*27);font-weight:900;line-height:1;padding-top:calc(var(--u)*8);color:#FFB86A;letter-spacing:-.02em}
.kit{height:47%;margin-top:calc(var(--u)*4)}.kit .shirt{height:100%;filter:drop-shadow(0 6px 10px rgba(0,0,0,.4))}
h5{font-size:calc(var(--u)*7.6);font-weight:900;margin-top:calc(var(--u)*5)}.aw{color:#FFDCBA;font-size:calc(var(--u)*9);line-height:1.2;height:calc(var(--u)*11)}
"""


def fan_a():
    stats = bar("GOALS", 412, [("League", 268), ("Cups", 91), ("Country", 53)])
    c = [card(285, 850, 330, -26, "sun", 7, "THE WINGER", "Forward", z=1, tint="#FFDCBA"), card(550, 700, 330, -17, "ink", 1, "THE KEEPER", "Goalkeeper", z=2),
         card(850, 615, 330, -8, "coral", 5, "THE CAPTAIN", "Defender", z=3, tint="#D8E4F2"), card(1772, 615, 330, 8, "teal", 8, "THE ENGINE", "Midfielder", z=3, tint="#FFDCBA"),
         card(2072, 700, 330, 17, "plum", 9, "THE FINISHER", "Forward", z=4), card(2337, 850, 330, 26, "mint", 11, "THE ROOKIE", "Forward", z=5, tint="#E4D8FF")]
    c = ['<div class="abs side" style="inset:0">' + "".join(c) + "</div>",
         f'<div class="abs halo" style="left:{CX - 460}px;top:{CY - 460}px"></div>',
         card(CX, CY, 324, 0, "violet", 10, "THE NUMBER 10", "Midfielder · Forward", stats, z=9, tint="#FFE9CF")]
    # the rest of the pack, lying on the table under the hand
    back = "".join(f'<div class="abs card" style="--u:4px;left:{x}px;top:{y}px;width:400px;height:576px;transform:rotate({r}deg)"><div class="stock back"><span>F</span></div></div>'
                   for x, y, r in ((760, 1090, 14), (1111, 1010, -6), (1470, 1080, 11)))
    page("fandeck_a", CARD_CSS + """
body{background:radial-gradient(ellipse 60% 72% at 50% 38%,#1C7D5E 0%,#14634A 28%,#0C4532 58%,#082A1F 84%,#101411 100%)}
.back{background:#0C4532;display:flex;align-items:center;justify-content:center;padding:0;border:0}.back span{font-weight:900;font-size:230px;color:#FFB86A}
.side{filter:brightness(.84) saturate(.92)}.halo{width:920px;height:920px;border-radius:50%;background:radial-gradient(circle,rgba(255,220,186,.55),transparent 66%)}
.dim{inset:0;background:linear-gradient(transparent 62%,rgba(8,20,15,.6))}.lamp{left:611px;top:-330px;width:1400px;height:1500px;background:radial-gradient(circle,rgba(255,220,186,.30),transparent 62%)}
""", f'<div class="abs lamp"></div>{back}<div class="abs dim"></div>' + "".join(c))


def fan_b():
    line_y = 1075
    ys = [("2006", 170, "mint", 27, "First club", 0), ("2010", 495, "coral", 17, "Big move", 1), ("2014", 820, "teal", 10, "Champions", 2),
          ("2021", 1802, "plum", 10, "Back home", 1), ("2023", 2127, "sun", 10, "Record year", 2), ("2026", 2452, "ink", 10, "Next chapter", 0)]
    tilt = (-7, -5, -3, 3, 5, 7)
    lift = (150, 90, 40, 40, 90, 150)
    c = '<div class="abs" style="inset:0;filter:saturate(.8) brightness(1.04);opacity:.93">' + "".join(
        year(x, 690 + up, 232, t, k, n, yr, club, a, 2) for (yr, x, k, n, club, a), t, up in zip(ys, tilt, lift)) + "</div>"
    c += year(CX, 628, 250, 0, "violet", 10, "2018", "Captain", 3, 9)
    dots = "".join(f'<circle cx="{x}" cy="{line_y}" r="15" fill="#FFB86A" stroke="#fff" stroke-width="7"/><text x="{x}" y="{line_y + 74}" class="tick">{yr}</text>' for yr, x, *_ in ys)
    dots += f'<circle cx="{CX}" cy="{line_y}" r="30" fill="#0B6B4B" stroke="#fff" stroke-width="9"/><text x="{CX}" y="{line_y + 98}" class="tick on">2018</text>'
    page("fandeck_b", CARD_CSS + f"""
body{{background:radial-gradient(ellipse 70% 85% at 50% 40%,#fff 0%,#F6FAF6 38%,#DDEBE0 74%,#BFD8C8 100%)}}
.card{{box-shadow:0 6px 10px rgba(24,60,42,.2),0 26px 50px rgba(24,60,42,.28)}}
h1{{left:{CX - 600}px;width:1200px;top:340px;text-align:center;font-size:64px;font-weight:900;letter-spacing:-2px;color:#0C4532;white-space:nowrap}}h1 em{{font-style:normal;color:#B4720A}}
.tick{{text-anchor:middle;font-size:44px;font-weight:400;fill:#5d7568}}.tick.on{{font-size:62px;font-weight:900;fill:#0C4532}}
""", f'<svg class="abs" width="{W}" height="{H}"><path d="M-20 {line_y} H{W + 20}" stroke="#0B6B4B" stroke-width="9"/><path d="M{CX} {line_y} V825" stroke="#0B6B4B" stroke-width="6" stroke-dasharray="4 16" stroke-linecap="round"/>{dots}</svg>'
         f'<h1 class="abs">Every career <em>on a card</em></h1>{c}')


for f in (wotw_a, wotw_b, fan_a, fan_b):
    f()
