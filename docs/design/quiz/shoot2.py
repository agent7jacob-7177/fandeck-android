"""Stills, board and click-through test of play-your-cards.html."""
import pathlib
from playwright.sync_api import sync_playwright
from PIL import Image, ImageDraw, ImageFont
D = pathlib.Path(__file__).parent
U = (D / 'play-your-cards.html').as_uri()
SH = [('table', '', '1. One card is ready to play'), ('q1', '', '2. A blank on the real card'), ('q1', 'Miami Heat', '3. The answer fills it in'), ('q2', '300', '4. Closest number'),
      ('q3', '', '5. A guest linked to your pin'), ('q3', 'Jude Bellingham', '6. Pin him, or go on'), ('end', 'alcaraz', '7. Pick tomorrow\'s card')]
BAD = (D / 'shoot.py').read_text().split('BAD = """')[1].split('"""')[0]
errs = []
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={'width': 360, 'height': 760}, device_scale_factor=2)
    pg.on('pageerror', lambda e: errs.append(str(e)))
    for i, (s, a, _) in enumerate(SH):
        pg.goto(f'{U}?shot=1&screen={s}' + (f'&a={a}' if a else ''))
        pg.wait_for_timeout(300)
        pg.screenshot(path=str(D / f'p{i + 1}.png'))
        print(s, a, pg.evaluate(BAD))
    for extra in ('q2&a=0', 'q2&a=387', 'q2&a=600', 'q2&a=340', 'q1&a=Chicago Bulls', 'q2', 'q3&a=Christian Pulisic'):
        pg.goto(f'{U}?shot=1&screen={extra}'); pg.wait_for_timeout(150); print(extra, pg.evaluate(BAD))
    pg.goto(U); pg.click('button.mini.lead'); pg.click('.opt[data-n="Miami Heat"]'); pg.click('.say2 .btn')
    pg.evaluate("()=>{const r=document.getElementById('r');r.value=380;r.dispatchEvent(new Event('input'))}"); pg.click('#ok'); print(pg.inner_text('.say2 h3')); pg.click('.say2 .btn')
    pg.click('.opt[data-n="Jude Bellingham"]'); pg.click('text=Pin him'); print(pg.inner_text('.say2 .btn.g')); pg.click('.say2 .btn:last-child')
    pg.click('.pc[data-k=messi]'); print(pg.inner_text('#m')); pg.click('.foot .btn'); print('back on table', pg.locator('.hintp').count())
    b.close()
print('errors', errs)
f = ImageFont.truetype(str(D / 'lato_black.ttf'), 28)
im = Image.new('RGB', (len(SH) * 520 + 40, 1160), '#0a1510'); d = ImageDraw.Draw(im)
for k, (_, _, t) in enumerate(SH):
    s = Image.open(D / f'p{k + 1}.png').convert('RGB').resize((484, 1022), Image.LANCZOS)
    m = Image.new('L', s.size, 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, 483, 1021), 38, fill=255)
    d.text((42 + k * 520, 32), t, font=f, fill='#E8EEE9'); im.paste(s, (38 + k * 520, 88), m)
im.save(D / 'board-3-play-your-cards.jpg', quality=88); print(im.size)
