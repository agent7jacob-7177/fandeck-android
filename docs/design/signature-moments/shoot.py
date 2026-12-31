import sys,json,os,asyncio
from playwright.async_api import async_playwright
H=os.path.dirname(os.path.abspath(__file__)); h=open(H+'/demo.html').read().replace('__SPOTS__',open(H+'/img/spots.json').read()).replace('SGN[s.k]','SGN[s.k]'); open(H+'/_demo.html','w').write(h)
FPS=60
async def part(b,fr,out):
    p=await b.new_page(viewport={'width':1080,'height':1920}); errs=[]; p.on('pageerror',lambda e:errs.append(str(e))); await p.goto('file://'+H+'/_demo.html')
    await p.evaluate("()=>Promise.all(['table','gap_ronaldo','gap_curry','gap_james','blur_ronaldo','blur_curry','blur_james','card_ronaldo','card_curry','card_james','rail_ronaldo','rail_curry','rail_james','bar_ronaldo','bar_curry','bar_james','hint_ronaldo','hint_curry','hint_james'].map(n=>{const i=new Image();i.src='img/'+n+'.png';(window.KEEP=window.KEEP||[]).push(i);return i.decode()}).concat(document.fonts.load('900 20px L'),document.fonts.load('400 20px L')))")
    for n,t in fr:
        await p.evaluate("async t=>{draw(t);await Promise.all([...document.querySelectorAll('#p img')].filter(i=>i.src&&!i.complete).map(i=>i.decode().catch(()=>0)))}",t); await p.screenshot(path=out%n,type='jpeg',quality=94)
    ev=await p.evaluate('({EV,END})'); await p.close(); assert not errs,errs; return ev
async def main():
    async with async_playwright() as w:
        b=await w.chromium.launch()
        if sys.argv[1]=='still':
            ts=[float(x) for x in sys.argv[2:]]; await part(b,list(enumerate(ts)),H+'/out/s%02d.jpg'); return
        os.makedirs(H+'/out/f',exist_ok=True); e=await part(b,[(0,0)],H+'/out/f/%05d.jpg'); json.dump(e,open(H+'/out/ev.json','w')); N=int(e['END']*FPS); J=8
        fr=[(i,i/FPS) for i in range(N)]; await asyncio.gather(*[part(b,fr[j*N//J:(j+1)*N//J],H+'/out/f/%05d.jpg') for j in range(J)]); print(N)
asyncio.run(main())
