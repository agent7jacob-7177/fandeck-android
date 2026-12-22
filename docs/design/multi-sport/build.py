"""Builds main.html from cards.json (real Wikipedia/Wikidata values; see each card's rev)."""
import json,html,pathlib,random
D=pathlib.Path(__file__).parent; cards=json.loads((D/'cards.json').read_text()); e=html.escape
SP={'soccer':('Soccer','#0B6B4B'),'cricket':('Cricket','#1B4F9C'),'basketball':('Basketball','#A8430A'),'tennis':('Tennis','#4F6B00'),'baseball':('Baseball','#A3173A'),'american_football':('Football','#5B3A8E')}
IC={'soccer':'<circle cx="8" cy="8" r="6.4"/><path d="M8 5l2.8 2-1 3.2H6.2L5.2 7z" fill="currentColor"/><path d="M8 5V1.7M10.8 7l3.2-1M9.8 10.2l2 2.8M6.2 10.2l-2 2.8M5.2 7L2 6"/>',
'cricket':'<path d="M10.6 1.6l3.8 3.8-7 7-3.8-3.8z" fill="currentColor"/><path d="M5 11l-3.2 3.2"/><circle cx="12.6" cy="12.6" r="1.7"/>',
'basketball':'<circle cx="8" cy="8" r="6.4"/><path d="M1.6 8h12.8M8 1.6v12.8M3.6 3.4c2.6 2.6 2.6 6.6 0 9.2M12.4 3.4c-2.6 2.6-2.6 6.6 0 9.2"/>',
'tennis':'<circle cx="8" cy="8" r="6.4"/><path d="M2.6 4.6c3.4.6 5 3.4 4.4 9.6M13.4 11.4C10 10.8 8.400 8 9 1.800"/>',
'baseball':'<circle cx="8" cy="8" r="6.4"/><path d="M4 3c2 3 2 7 0 10M12 3c-2 3-2 7 0 10M4.400 5.600l1.900-.6M4.400 10.400l1.900.6M11.600 5.600l-1.900-.6M11.600 10.400l-1.900.6"/>',
'american_football':'<path d="M2 14C1 7 7 1 14 2c1 7-5 13-12 12z"/><path d="M5.500 10.500l5-5M6.700 7.700l1.600 1.600M8.300 6.100l1.600 1.600"/>'}
def ico(s): return f'<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.3" stroke-linejoin="round" stroke-linecap="round">{IC[s]}</svg>'
def tag(s): return f'<span class="tag">{ico(s)}{SP[s][0].upper()}</span>'
SH=['var(--ac)','#B4720A','#4F8F74','#6b7280']
def big(v,l,p):
    h=f'<div class="big"><div class="bl"><b>{e(v)}</b><i>{e(l.upper())}</i></div>'
    if p:
        h+='<div class="bar">'+''.join(f'<s style="flex:{n};background:{SH[k]}"></s>' for k,(_,n) in enumerate(p))+'</div><div class="parts">'+''.join(f'<span><u style="background:{SH[k]}"></u>{e(a)} {n:,}</span>' for k,(a,n) in enumerate(p))+'</div>'
    return h+'</div>'
def card(c):
    now,since=c['now'].split('|'); p=c['photo']
    return f"""<div class="card" style="--ac:{SP[c['sport']][1]}"><div class="stock"><div class="ph"><img src="{p['fn'].replace('.jpg','__wide.jpg')}" alt="{e(c['name'])}" style="object-position:{c['focus']}">{tag(c['sport'])}<div class="cr">Photo: {e(p['credit'])} · {e(p['lic'])}</div></div>
<div class="nm" style="font-size:{min(16.5,16.5*15/max(15,len(c['name'])+.8)):.1f}px">{e(c['name'].upper())}</div><div class="po">{e(c['pos'])}</div><div class="bo">{e(c['born'])}</div>
<div class="{'bigs' if any(x[2] for x in c['big']) else 'bigs row'}">{''.join(big(*x) for x in c['big'])}</div>
<div class="tiles">{''.join(f'<div><b>{e(v)}</b><i>{e(k)}</i></div>' for k,v in c['tiles'])}</div>
<div class="now"><u></u><div><b>{'' if c['sport']=='tennis' else 'Now: '}{e(now)}</b> · {e(since)}<em>{e(c['scope'])}</em></div></div></div></div>"""
groups=''.join(f'<section style="--ac:{SP[s][1]}"><h2>{ico(s)}{"American football" if s=="american_football" else SP[s][0]}</h2><div class="pair">{"".join(card(c) for c in cards if c["sport"]==s)}</div></section>' for s in SP if s!='soccer')
mini=[('soccer','Lionel Messi','img/messi.jpg','50% 12%')]+[(c['sport'],c['name'],c['photo']['fn'],c['focus']) for c in cards]
pick=[0,1,3,6,8,9,5,10,4]
pos=[(14,14,-5),(128,4,3),(240,18,-2),(20,160,4),(134,152,-4),(238,166,5),(12,304,-3),(126,296,4),(238,304,-5)]
tb=''.join(f'<div class="mini" style="left:{x}px;top:{y}px;transform:rotate({r}deg);--ac:{SP[mini[i][0]][1]}"><div><img src="{mini[i][2].replace('.jpg','__tall.jpg')}" style="object-position:{mini[i][3]}" alt=""><b>{e(mini[i][1])}</b>{tag(mini[i][0])}</div></div>' for i,(x,y,r) in zip(pick,pos))
chips='<span class="on">All</span>'+''.join(f'<span>{ico(s)}{n}</span>' for s,(n,_) in SP.items())
phone=f'<div class="phone"><div class="top">FanDeck<svg viewBox="0 0 16 16" width="20" fill="none" stroke="currentColor" stroke-width="1.6"><circle cx="7" cy="7" r="4.6"/><path d="M10.500 10.500L14 14"/></svg></div><div class="chips">{chips}</div><div class="felt">{tb}</div></div>'
css="""@font-face{font-family:L;src:url(lato_regular.ttf)}@font-face{font-family:L;font-weight:900;src:url(lato_black.ttf)}
*{box-sizing:border-box;margin:0}body{font-family:L,"Lato",sans-serif;background:#0c1a14;color:#e0e4df;padding:28px}h1{font-size:26px;font-weight:900}body>p{color:#c0c9c1;margin:6px 0 20px;font-size:14px;max-width:900px}
.board{display:flex;flex-wrap:wrap;gap:28px;align-items:flex-start}section h2{font-size:18px;font-weight:900;display:flex;gap:8px;align-items:center;margin-bottom:12px}section h2 svg{width:22px;background:var(--ac);color:#fff;border-radius:6px;padding:3px}
.pair{display:flex;flex-direction:column;gap:20px}.card{zoom:1.55;width:206px;height:292px;border-radius:14px;padding:5px;background:linear-gradient(135deg,#FFDCBA,#FFB86A 28%,#FFF3E6 50%,#E7A25A 72%,#FFDCBA);box-shadow:0 6px 9px #0008}
.stock{height:100%;border-radius:10px;padding:2px;background:linear-gradient(170deg,#fff,#F6FAF6 55%,#ECF1EC);color:#181D1A;display:flex;flex-direction:column;border-bottom:4px solid var(--ac)}
.ph{position:relative;flex:1 1 0;min-height:0;border-radius:8px;overflow:hidden;background:#003826}.ph img{width:100%;height:100%;object-fit:cover;display:block}
.tag{position:absolute;left:5px;top:5px;background:var(--ac);color:#fff;font-weight:900;font-size:7.4px;letter-spacing:.7px;border-radius:8px;padding:3px 7px 3px 5px;display:flex;gap:4px;align-items:center;box-shadow:0 0 0 1px #fff9}.tag svg{width:10px;height:10px}
.cr{position:absolute;left:0;right:0;bottom:0;padding:9px 6px 3px;font-size:6.2px;color:#fff;background:linear-gradient(#0000,#000b)}
.nm{font-weight:900;font-size:16.500px;line-height:1;padding:7px 4px 0;white-space:nowrap}.po{font-weight:900;font-size:8.200px;color:var(--ac);padding:3px 4px 0}.bo{font-size:7.600px;color:#404943;padding:2px 4px 0}
.bigs{padding:4px 4px 0}.bigs.row{display:flex;gap:14px}.big{margin-top:2px}.bl{display:flex;align-items:baseline;gap:5px}.bl b{font-size:18px;line-height:1.05;color:var(--ac)}.bl i{font-style:normal;font-weight:900;font-size:7.200px;letter-spacing:.5px}
.row .bl{flex-direction:column;gap:0}.row .bl b{font-size:23px}.bar{display:flex;gap:1px;height:4px;border-radius:9px;overflow:hidden;margin-top:1px}.bar s{display:block}.parts{display:flex;gap:7px;font-size:7px;color:#404943;margin-top:2px}.parts u{display:inline-block;width:4px;height:4px;border-radius:9px;margin-right:3px;vertical-align:1px}
.tiles{display:grid;grid-template-columns:repeat(3,1fr);gap:3px;padding:5px 4px 0}.tiles div{background:#e4ebe5;border-radius:5px;padding:2px 4px 3px}.tiles b{display:block;font-size:10px;line-height:1.15}.tiles i{font-style:normal;font-size:6.600px;color:#404943;white-space:nowrap}
.now{display:flex;gap:5px;padding:5px 4px 4px;font-size:7.400px;color:#404943;align-items:flex-start}.now b{color:#181D1A}.now>u{flex:none;width:7px;height:7px;border-radius:9px;background:var(--ac);margin-top:1px}.now em{display:block;font-size:6.600px;margin-top:1px}
.phone{zoom:1.32;width:360px;height:560px;border-radius:28px;overflow:hidden;border:6px solid #050807;background:#101411;position:relative}.top{display:flex;justify-content:space-between;align-items:center;padding:14px 16px 8px;font-weight:900;font-size:19px}
.chips{display:flex;gap:7px;padding:4px 12px 10px;overflow:hidden}.chips span{flex:none;height:32px;border-radius:16px;border:1px solid #8a938b;display:flex;align-items:center;gap:5px;padding:0 9px;font-size:12.500px}.chips .on{background:#7ADAB1;color:#003826;font-weight:900;border:0}.chips svg{width:15px}
.felt{position:absolute;top:98px;left:0;right:0;bottom:0;background:radial-gradient(ellipse 85% 60% at 50% 34%,#14634A,#0C4532 38%,#082A1F 70%,#101411)}
.mini{position:absolute;width:98px;height:136px;border-radius:6px;padding:3px;background:linear-gradient(135deg,#FFDCBA,#FFB86A 28%,#FFF3E6 50%,#E7A25A 72%,#FFDCBA);box-shadow:0 6px 8px #0007}.mini>div{height:100%;border-radius:4px;background:#f6faf6;display:flex;flex-direction:column;overflow:hidden;border-bottom:4px solid var(--ac);position:relative}.mini img{width:100%;height:98px;object-fit:cover}.mini b{color:#181D1A;font-size:10px;line-height:1.05;padding:4px 5px}.mini .tag{font-size:6.500px;left:3px;top:83px;padding:2px 5px 2px 4px}
"""
(D/'main.html').write_text(f'<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width"><title>FanDeck sports cards</title><style>{css}</style><body><h1>FanDeck: one card style, five new sports</h1><p>Real players and real numbers, read from Wikipedia on 22 December 2026. Design draft for approval.</p><div class="board">{groups}<section style="--ac:#0B6B4B"><h2>On the table, with the sport filter</h2>{phone}</section></div></body></html>')
