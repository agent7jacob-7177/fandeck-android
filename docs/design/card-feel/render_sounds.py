"""Renders the demo's "Deeper" sounds to WAV files. Run from the repo root: uv run --no-project --with playwright python docs/design/card-feel/render_sounds.py"""
import base64,wave,struct,os
from playwright.sync_api import sync_playwright as P
D='shared/src/commonMain/composeResources/files/sounds'; os.makedirs(D,exist_ok=True)
with P() as p:
    b=p.chromium.launch(args=['--autoplay-policy=no-user-gesture-required']); g=b.new_page(); g.goto('file://'+os.path.abspath('docs/design/card-feel/demo.html'))
    res=g.evaluate('''async()=>{const R={};for(const k of Object.keys(S)){const real=window.AudioContext;const o=new OfflineAudioContext(1,48000*1.2,48000);ctx=o;out=null;lv=1;o.resume=()=>{};Object.defineProperty(o,'state',{value:'running'});S[k]();const buf=await o.startRendering();R[k]=Array.from(buf.getChannelData(0))}return R}''')
    b.close()
for k,x in res.items():
    n=max(i for i,v in enumerate(x) if abs(v)>2e-4)+480; x=x[:min(n,len(x))]; f=240
    for i in range(f): x[-1-i]*=i/f
    w=wave.open(f'{D}/{k}.wav','wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(48000); w.writeframes(b''.join(struct.pack('<h',int(max(-1,min(1,v))*32767)) for v in x)); w.close()
    print(k,round(len(x)/48000,3),'s peak',round(max(map(abs,x)),3),os.path.getsize(f'{D}/{k}.wav'))
