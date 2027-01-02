"""Stills of every screen, two boards, and a click-through test. usage: uv run --with playwright --with pillow python shoot.py"""
import pathlib
from playwright.sync_api import sync_playwright
from PIL import Image, ImageDraw, ImageFont
D = pathlib.Path(__file__).parent
U = (D / 'fandeck-quiz-prototype.html').as_uri()
SH = [('table', '', '1. The way in, on the table'), ('q1', 'mbappe', '2. Higher or lower'), ('q2', '2021', '3. Tap the year'), ('q3', 'lebron', '4. Whose fact? (wrong answer)'),
      ('q4', 'Jude Bellingham', '5. Mystery card, then pin him'), ('q5', '', '6. Signature move, with sound'), ('result', '', '7. Result and your week'), ('levels', '', '8. Cards earn stars, then foil'),
      ('cardquiz', '', '9. Quiz on one player'), ('notif', '', '10. Goal alert with a question'), ('share', '', '11. Challenge a friend')]
errs = []
BAD = """()=>{const o=[],P=document.getElementById('ph').getBoundingClientRect();for(const e of document.querySelectorAll('#ph *')){if(e.closest('svg'))continue;const r=e.getBoundingClientRect();if(r.width&&(r.right>P.right+1||r.bottom>P.bottom+1||r.left<P.left-1))o.push('OUT '+e.className+' '+e.textContent.slice(0,30));if(e.scrollHeight>e.clientHeight+2&&['in','body','say','tl'].some(c=>e.classList.contains(c)))o.push('CLIP '+e.className+' '+e.scrollHeight+'/'+e.clientHeight+' '+e.textContent.slice(0,40))}const s=document.querySelector('.say');if(s){const t=s.getBoundingClientRect().top;for(const e of document.querySelectorAll('.body .pc,.body .opt,.body .yr')){const b=e.getBoundingClientRect().bottom;if(b>t)o.push('COVERED '+Math.round(b-t)+' '+e.textContent.slice(0,20))}}return o}"""
with sync_playwright() as p:
    b = p.chromium.launch()
    pg = b.new_page(viewport={'width': 360, 'height': 760}, device_scale_factor=2)
    pg.on('pageerror', lambda e: errs.append(str(e)))
    for i, (s, a, _) in enumerate(SH):
        pg.goto(f'{U}?shot=1&screen={s}' + (f'&a={a}' if a else ''))
        pg.wait_for_timeout(350)
        pg.screenshot(path=str(D / f's{i + 1:02}.png'))
        print(s, pg.evaluate(BAD))
    # the real flow, clicked like a user
    pg.goto(U)
    pg.click('.five')
    for sel in ('.pc[data-k=mbappe]', '.yr[data-y="2021"]', '.pc[data-k=mahomes]', '.opt[data-n="Christian Pulisic"]', '.pc[data-k=lebron]'):
        pg.click(sel)
        pg.click('.say .btn:last-child')
    print('flow score:', pg.inner_text('.score b'))
    pg.click('text=My cards'); pg.click('.gc >> nth=1'); pg.click('.opt[data-n="4"]'); print(pg.inner_text('.q'))
    b.close()
print('errors', errs)
f = ImageFont.truetype(str(D / 'lato_black.ttf'), 30)
for name, idx in (('board-1-daily-quiz.jpg', range(0, 6)), ('board-2-come-back.jpg', range(6, 11))):
    n = len(idx)
    im = Image.new('RGB', (n * 560 + 40, 1230), '#0a1510')
    d = ImageDraw.Draw(im)
    for k, i in enumerate(idx):
        s = Image.open(D / f's{i + 1:02}.png').convert('RGB').resize((520, 1098), Image.LANCZOS)
        m = Image.new('L', s.size, 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, 519, 1097), 40, fill=255)
        d.text((44 + k * 560, 34), SH[i][2], font=f, fill='#E8EEE9')
        im.paste(s, (40 + k * 560, 92), m)
    im.save(D / name, quality=88)
    print(name, im.size)
