"""How many quiz questions does the app's own content support, per player and question type?"""
import json,glob,re,statistics as st
from collections import Counter,defaultdict
al={};feat=set()
fs=sorted(glob.glob('content/v1/*/*.json'),key=lambda f:0 if ('stars' in f or f.endswith('/pack.json')) else 1)
for f in fs:
    for x in json.load(open(f))['athletes']:
        if x['id'] not in al: al[x['id']]=x
        if 'stars' in f or f.endswith('/pack.json'): feat.add(x['id'])
def q(x):
    r=Counter()
    clubs=[t for t in x.get('teams',[]) if t['kind']=='club' and t.get('start')]
    uniq=list(dict.fromkeys(t['team_name'] for t in clubs))
    if len(uniq)>=3: r['career path']+=1
    if len(uniq)>=2: r['which club when']+=len(uniq)
    aw=Counter(a['name'] for a in x.get('awards',[]))
    r['how many / which year award']+=min(len(aw),8)
    if x.get('all_competitions') or x.get('career_stats'): r['higher or lower']+=1
    r['true fact']+=len(x.get('facts') or [])
    r['moment: which year']+=len([e for e in (x.get('events') or []) if e.get('date')])
    if x.get('photo'): r['guess the face']+=1
    if x.get('birth_place') and x.get('countries'): r['where from']+=1
    if x.get('signature'): r['signature move']+=1
    return r
for nm,ids in (('featured',feat),('all',set(al))):
    Q={i:q(al[i]) for i in ids}; tot=[sum(v.values()) for v in Q.values()]
    print(nm,len(ids),'median/player',st.median(tot),'min',min(tot),'p10',sorted(tot)[len(tot)//10],'total',sum(tot),'players<5 q',sum(t<5 for t in tot))
    c=Counter()
    for v in Q.values(): c.update(v)
    print(dict(c)); print({k:sum(1 for v in Q.values() if v[k]) for k in c})
