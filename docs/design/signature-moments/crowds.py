"""Crowds from separate voice tracks: ten lead fans, each with an own pitch, mouth, timing, tune and distance,
a looser block of fans behind them, a stadium of long calls far away, claps. All synthesised, no voice model."""
import os, sys
SAW = 0.
import numpy as np
from multiprocessing import Pool
H = os.path.dirname(os.path.abspath(__file__))
src = open(H + '/sounds.py').read()
a, b = src.index('# 1 crowd shouts it together'), src.index('# The rest of the approved list')
c = src.index('for make in(')
B = {'__file__': H + '/sounds.py', '__name__': 'base'}
exec(compile(src[:a] + src[b:c], 'base', 'exec'), B)
SR = 48000
bp, lp, V, seg, hiss, env, add, unit, thump = (B[k] for k in 'bp lp V seg hiss env add unit thump'.split())
from scipy.signal import lfilter, fftconvolve

# ten leads, about two to three semitones apart: (pitch Hz, mouth scale, distance 0 near .. 1 far, level)
LEADS = [(98, .93, .35, .9), (116, .97, .1, 1), (135, .95, .5, .9), (155, 1.0, .2, 1), (178, 1.03, .6, .85),
         (205, 1.0, .3, .9), (238, 1.12, .15, .8), (277, 1.16, .55, .75), (325, 1.2, .35, .6), (385, 1.27, .7, .5)]


def voice(word, f0, L, rate, r, tune, rough):
    """one fan. tune = (start, peak, end) of the pitch relative to f0, rough = how hoarse"""
    durs = np.array([w[0] for w in word]) * rate * r.uniform(.96, 1.04, len(word))
    edges = np.concatenate([[0], np.cumsum(durs)])
    n = int(SR * edges[-1]); t = np.arange(n) / SR
    i = np.clip(np.searchsorted(edges, t, 'right') - 1, 0, len(word) - 1)

    def track(k, ms):
        x = np.array([w[k] for w in word], float)[i]; m = int(SR * ms / 1000)
        return np.convolve(np.pad(x, m, 'edge'), np.ones(m) / m, 'same')[m:-m]
    u = t / edges[-1]; top = r.uniform(.3, .6)
    curve = np.interp(u, [0, top, .75, 1], [tune[0], tune[1], (tune[1] + tune[2]) / 2, tune[2]])
    m = int(.09 * SR); curve = np.convolve(np.pad(curve, m, 'edge'), np.hanning(m) / np.hanning(m).sum(), 'same')[m:-m]
    k = max(n // 900, 4)
    wob = np.interp(np.arange(n), np.linspace(0, n, k), r.standard_normal(k))      # quick unsteadiness
    slow = np.interp(np.arange(n), np.linspace(0, n, 7), r.standard_normal(7))     # slow drift
    vib = np.clip((u - .4) / .3, 0, 1) * np.sin(2 * np.pi * r.uniform(4.2, 6.8) * t + r.uniform(0, 6))
    f = f0 * curve * (1 + .009 * wob + .014 * slow + r.uniform(.004, .016) * vib)
    cyc = np.cumsum(f) / SR + r.uniform(); p = cyc % 1; num = cyc.astype(int) - int(cyc[0])
    tp = r.uniform(.30, .40); tn = r.uniform(.12, .2)                              # glottal pulse: opens, snaps shut
    g = np.where(p < tp, np.sin(np.pi * p / tp) * .5 / tp,
                 np.where(p < tp + tn, -np.sin(np.pi / 2 * (p - tp) / tn) * 1 / tn, 0)) * .2
    g = g * (1 - SAW) + (2 * p - 1) * SAW
    shim = 1 + r.normal(0, .08 + .12 * rough, num[-1] + 2)[num] + rough * .35 * np.where(num % 2, 1, -1)
    air = r.standard_normal(n) * (.25 + .75 * (p < tp + tn))
    y = g * shim * track(4, 16) + air * ((.05 + .1 * rough) * track(4, 16) + .5 * track(5, 16))
    for F, W in ((track(1, 35), 95), (track(2, 35), 130), (track(3, 35), 190),
                 (np.full(n, 3500.), 300), (np.full(n, 4500.), 450)):
        z = np.zeros(2); out = np.empty(n); q = np.exp(-np.pi * W / SR)
        for s in range(0, n, 120):
            c2 = 2 * q * np.cos(2 * np.pi * min(F[s] * L, 7500) / SR)
            out[s:s + 120], z = lfilter([1 - c2 + q * q], [1, -c2, q * q], y[s:s + 120], zi=z)
        y = out
    y = lp(y, 5200, 1); y /= np.sqrt((y ** 2).mean()) + 1e-9
    for k, w in enumerate(word):
        if w[6]:
            on, off = int(SR * edges[k]), int(SR * edges[k + 1]); m = off - on
            e = max(int(SR * (.004 if durs[k] < .03 else .025)), 1)
            gg = np.minimum(np.minimum(np.arange(m), np.arange(m)[::-1]) / e, 1)
            y[on:off] += unit(bp(r.standard_normal(m), w[6][0] * min(L, 1.1), w[6][1])) * gg * w[7] * 4
    e = int(.02 * SR); y[:e] *= np.linspace(0, 1, e)
    e = int(r.uniform(.08, .2) * SR); y[-e:] *= np.linspace(1, 0, e)
    return y


def space(x, far, r):
    """put a voice at a distance: duller, and more of the stands' echo than of the voice"""
    n = int(SR * 1.3); ir = r.standard_normal(n) * np.exp(-6.5 * np.arange(n) / n)
    ir = lp(ir, 3400 - 1400 * far); ir[:int(.012 * SR)] = 0
    for d in r.uniform(.015, .09, 5): ir[int(d * SR)] += r.choice([-1, 1]) * 14
    ir /= np.sqrt((ir ** 2).sum()); w = .12 + .5 * far
    x = lp(x, 6800 - 3800 * far, 1); wet = fftconvolve(x, ir); wet[:len(x)] *= 1
    out = wet * w; out[:len(x)] += x * (1 - w); return out


def _one(a):
    global SAW
    word, f0, L, rate, tune, rough, far, s, *more = a; SAW = more[0] if more else 0.; r = np.random.default_rng(s)
    return space(voice(word, f0, L, rate, r, tune, rough), far, r)


def held(word, r, ragged):
    k = max(i for i, w in enumerate(word) if w[4] >= .9 and w[0] > .15)
    return [(w[0] * (r.uniform(1 - .3 * ragged, 1 + .9 * ragged) if i == k else 1), *w[1:]) for i, w in enumerate(word)]


def tune(r, lift): return (r.uniform(.84, .97), 1 + lift * r.uniform(.5, 1.5), r.uniform(.72, .95))


def stands(pool, d, n, s):
    """many people far away, each calling something long of an own"""
    r = np.random.default_rng(s); jobs = []; at = []
    for k in range(n):
        v1, v2 = r.choice(['a', 'aw', 'e', 'o', 'ah', 'uh'], 2)
        w = [seg(.08, V[v1], .6, .3), seg(r.uniform(.25, .9), V[v1]), seg(r.uniform(.2, .6), V[v2])]
        hi = r.random() < .35
        jobs.append((w, r.uniform(220, 430) if hi else r.uniform(95, 220), r.uniform(1.08, 1.28) if hi else r.uniform(.9, 1.06), 1,
                     tune(r, .2), r.random() * .8, r.uniform(.7, 1), int(r.integers(1 << 31))))
        at.append(r.uniform(-.5, d - .3))
    x = np.zeros(int(SR * (d + 3)))
    for v, t in zip(pool.map(_one, jobs, 4), at):
        i = int(SR * (t + .5)); v = v * r.uniform(.4, 1); e = min(len(x), i + len(v)); x[i:e] += v[:e - i]
    return x[int(SR * .5):int(SR * (d + .5))] / np.sqrt(n)


def claps(d, n, pts, s):
    r = np.random.default_rng(s); x = np.zeros(int(SR * d))
    ts = np.linspace(0, d - .1, 400); w = np.interp(ts, *zip(*pts)); w /= w.sum()
    for t in r.choice(ts, n, p=w) + r.uniform(0, .01, n):
        m = int(.05 * SR); f = r.uniform(800, 1900)
        c = bp(r.standard_normal(m), f * .7, f * 1.6) * np.exp(-np.arange(m) / SR / r.uniform(.005, .012)) * np.clip(np.arange(m) / 90, 0, 1)
        i = int(t * SR); e = min(len(x), i + m); x[i:e] += c[:e - i] * r.uniform(.2, 1)
    return lp(space(x, .7, r)[:len(x)], 3200)


def rms(x): return np.sqrt((x ** 2).mean()) + 1e-9


def chant(pool, name, word, s, lift=.16, lead=.045, loose=.075, back=.62, bed=.3, n=36, d=2.6, rough=.55, slow=1.0, drift=1.0, out_name=None, clap=.10, saw=0., mouth1=None, ragged=.6, dry=.7):
    """the word: ten lead tracks, n fans behind them, the stands, and applause once the word is out"""
    r = np.random.default_rng(s); L = []; M = []; word = [(w[0] * (slow if w[0] > .05 else 1), *w[1:]) for w in word]
    for k, (f0, mouth, far, g) in enumerate(LEADS):
        L.append((held(word, r, ragged), f0 * r.uniform(.98, 1.02), mouth, 1 + drift * r.uniform(-.04, .05), tune(r, lift), rough * r.uniform(.3, 1.3), far * dry, int(r.integers(1 << 31)), saw))
    for k in range(n):
        hi = k % 5 < 2; M.append((held(word, r, ragged), r.uniform(210, 400) if hi else r.uniform(92, 215), r.uniform(1.08, 1.26) if hi else r.uniform(.91, 1.06),
                                  1 + drift * r.uniform(-.06, .07), tune(r, lift), rough * r.uniform(.2, 1.4), r.uniform(.5, .95) * min(1, dry + .3), int(r.integers(1 << 31)), saw))
    if mouth1: L, M = ([(w, f, 1 + (m - 1) * mouth1, *z) for w, f, m, *z in q] for q in (L, M))
    out = pool.map(_one, L + M, 2); N = int(SR * (d + 2)); near = np.zeros(N); mid = np.zeros(N)
    late = np.abs(r.permutation(np.linspace(-1, 1, 10))) * lead * 2 * r.uniform(.7, 1.1, 10)
    for k, v in enumerate(out[:10]):
        i = int(SR * (.07 + late[k])); near[i:i + len(v)] += v[:N - i] * LEADS[k][3]
    for v in out[10:]:
        i = int(SR * (.08 + min(abs(r.normal(0, loose)), .2))); mid[i:i + len(v)] += v[:N - i] * r.uniform(.5, 1)
    end = .1 + sum(w[0] for w in word); m = int(SR * d)
    near, mid = near[:m] / rms(near[:int(SR * end)]), mid[:m] / rms(mid[:int(SR * end)])
    far = stands(pool, d, 90, s + 1); far = far / rms(far) * env(m, [(0, .25), (end * .6, .45), (end, 1), (min(end + .5, d - .2), .9), (d, 0)])
    cl = claps(d, 110, [(0, 0), (end * .8, .05), (end + .2, 1), (d, .6)], s + 2); cl = cl / rms(cl)
    B['ship'](out_name or name, near + back * mid + bed * far + clap * cl, d, .5)


def cheer(pool, d, pts, s, n=150):
    """no word: everybody yells an own thing; ten of them stand close"""
    r = np.random.default_rng(s); x = stands(pool, d, n, s); jobs = []
    for k, (f0, mouth, far, g) in enumerate(LEADS):
        v1, v2 = [('e', 'e'), ('a', 'aw'), ('o', 'oo'), ('a', 'a'), ('uh', 'aw')][k % 5]
        w = [seg(.07, V['y'], .6, .3), seg(r.uniform(.3, .6), V[v1]), seg(r.uniform(.5, 1.0), V[v2])]
        jobs.append((w, f0 * 1.1, mouth, 1, tune(r, .25), r.uniform(.3, .9), far, int(r.integers(1 << 31))))
    y = np.zeros(int(SR * (d + 3)))
    for k, v in enumerate(pool.map(_one, jobs)):
        i = int(SR * r.uniform(.02, .75)); y[i:i + len(v)] += v[:len(y) - i] * LEADS[k][3]
    y = y[:len(x)]; c = claps(d, 200, [(0, .2), (d * .4, 1), (d, .8)], s + 1)[:len(x)]
    return (x / rms(x) + .55 * y / rms(y) + .13 * c / rms(c)) * env(len(x), pts)


stop, BACK = B['stop'], B['BACK']
# how tight the fans start, how loud the people behind are, how far away it all is
CLOSE = dict(lead=.005, loose=.012, back=.35, bed=.10, drift=.15, dry=.35, clap=.05)
MIDDLE = dict(lead=.008, loose=.03, back=.30, bed=.14, drift=.25, dry=.5, clap=.07)
LOOSE = dict(lead=.022, loose=.05, back=.5, bed=.25, drift=.5, dry=.7, clap=.10)
SIUUU = hiss(.14) + [seg(.16, V['i']), seg(.95, V['oo'])]
OMAHA = [seg(.30, V['o']), seg(.09, V['oo']), seg(.17, (250, 1000, 2200), .45), seg(.15, V['schwa'], .9),
         seg(.10, V['ah'], .15, .8), seg(.46, V['ah'])]
HERE_WE_GO = [seg(.06, V['ih'], .1, .3), seg(.24, V['i']), seg(.16, V['r'], .85), seg(.11, V['w'], .6), seg(.24, V['i'])] \
    + stop(BACK, True, hold=.08, level=.5) + [seg(.34, V['o']), seg(.22, V['oo'], .9)]
# the approved takes: word, seed, looseness. Another seed is another crowd
WORDS = {
    'crowd_siuuu': (SIUUU, 1710, LOOSE), 'crowd_vamos': (B['word_vamos'](), 1710, LOOSE),
    'crowd_come_on': (B['word_come_on'](), 1310, MIDDLE), 'crowd_lets_go': (B['word_lets_go'](), 1720, LOOSE),
    'crowd_omaha': (OMAHA, 1720, CLOSE), 'crowd_here_we_go': (HERE_WE_GO, 1720, CLOSE),
    'crowd_jazda': (B['word_jazda'](), 1330, CLOSE), 'crowd_chum_jetze': (B['word_chum_jetze'](), 1320, CLOSE)}


def main(names):
    with Pool(8) as pool:
        for name, (word, s, how) in WORDS.items():
            if not names or name in names: chant(pool, name, word, s, **how)
        if not names or 'crowd_roar' in names:
            B['ship']('crowd_roar', cheer(pool, 2.6, [(0, .05), (.4, .8), (.9, 1), (1.6, .8), (2.6, 0)], 501), 2.6, .5)
        if not names or 'cheer_thump' in names:
            x = cheer(pool, 2.4, [(0, .08), (.5, .3), (.7, 1), (1.4, .7), (2.4, 0)], 511)
            B['ship']('cheer_thump', add(x / np.abs(x).max(), thump(), .6, .9), 2.4, .5)
        if not names or 'leap_land' in names:
            B['seed'](27); x = B['sweep'](.8, 200, 1600, [(0, 0), (.55, 1), (.8, .1)], 27); x = add(x * .6, thump(50, .6), .74, 1.3)
            q = cheer(pool, 1.7, [(0, 0), (.25, 1), (.7, .7), (1.7, 0)], 521, 110); B['ship']('leap_land', add(x, unit(q), .82, .95), 2.5, .4)


if __name__ == '__main__': main(sys.argv[1:])
