"""What people look up about FanDeck's featured players: Wikipedia page views and Google autocomplete (US, English)."""
import json, glob, time, urllib.request, urllib.parse, collections, pathlib
R = str(pathlib.Path(__file__).resolve().parents[3] / 'content/v1') + '/'
OUT = pathlib.Path(__file__).parent / 'demand.json'
P = [a for f in glob.glob(R + '*/stars.json') + [R + 'soccer/pack.json'] for a in json.load(open(f))['athletes']]
UA = {'User-Agent': 'FanDeckResearch/1.0 (https://github.com/agent7jacob-7177; app research)'}


def get(u):
    for i in range(3):
        try:
            return json.loads(urllib.request.urlopen(urllib.request.Request(u, headers=UA), timeout=8).read().decode('utf-8', 'replace'))
        except Exception as e:
            if '404' in str(e):
                return None
            last = str(e)
            time.sleep(1.5 * (i + 1))
    print('fail', last, u[-70:], flush=True)
    return None


D = {'views': [], 'suggest': {}}
for a in P:
    t = urllib.parse.quote(urllib.parse.unquote(a['intro']['source_url'].split('/wiki/')[1]), safe='')
    d = get(f'https://wikimedia.org/api/rest_v1/metrics/pageviews/per-article/en.wikipedia/all-access/user/{t}/daily/20261201/20261230')
    D['views'].append([a['name'], a['sport'], sum(i['views'] for i in d['items']) if d else None])
    time.sleep(.05)
OUT.write_text(json.dumps(D, ensure_ascii=False))
ok = sorted([v for v in D['views'] if v[2]], key=lambda v: -v[2])
print('views', len(ok), 'of', len(P), ok[:20], flush=True)
by = collections.defaultdict(list)
for n, s, v in ok:
    by[s].append(n)
for s in by:
    for n in by[s][:8]:
        for suf in (' ', ' how many ', ' when did '):
            d = get('https://suggestqueries.google.com/complete/search?client=firefox&hl=en&gl=us&q=' + urllib.parse.quote(n.lower() + suf))
            D['suggest'][n + suf] = d[1] if d else []
            time.sleep(.3)
    OUT.write_text(json.dumps(D, ensure_ascii=False))
print('suggest', len(D['suggest']), 'non-empty', sum(1 for v in D['suggest'].values() if v))
