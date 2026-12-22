import pathlib
from playwright.sync_api import sync_playwright
D=pathlib.Path(__file__).parent
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={"width":1816,"height":1000},device_scale_factor=2)
    pg.on("pageerror",lambda e:print("ERR",e)); pg.goto((D/"main.html").as_uri()); pg.wait_for_timeout(800)
    print(pg.evaluate("""()=>[...document.querySelectorAll('.nm,.po,.bo,.parts,.tiles i,.now>div,.stock,.cr')].filter(x=>x.scrollWidth>x.clientWidth+1||x.scrollHeight>x.clientHeight+2).map(x=>x.className+':'+x.textContent.slice(0,50)+x.scrollWidth+'/'+x.clientWidth)"""))
    print(pg.evaluate("[...document.querySelectorAll('.ph')].map(x=>Math.round(x.getBoundingClientRect().height))"))
    for i,s in enumerate(pg.query_selector_all("section")): s.screenshot(path=str(D/f"s{i}.png"))
    b.close()
