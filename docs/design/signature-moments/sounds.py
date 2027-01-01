"""Signature sounds, all synthesised here: no recordings, no voice models, nobody's voice."""
import numpy as np, os
from scipy.signal import lfilter, butter, sosfilt, fftconvolve, resample_poly
from scipy.io import wavfile
SR=48000; rng=np.random.default_rng(7); D=os.path.dirname(os.path.abspath(__file__))+'/snd/'
os.makedirs(D,exist_ok=True)
def bp(x,lo,hi,o=2): return sosfilt(butter(o,[lo,hi],'band',fs=SR,output='sos'),x)
def lp(x,f,o=2): return sosfilt(butter(o,f,'low',fs=SR,output='sos'),x)
def hall(x,t=1.1,wet=.35,dark=2600):
    n=int(SR*t); ir=rng.standard_normal(n)*np.exp(-6.5*np.arange(n)/n); ir=lp(ir,dark); ir/=np.sqrt((ir**2).sum())
    w=fftconvolve(x,ir); d=np.zeros(len(w)); d[:len(x)]=x; return d*(1-wet)+w*wet
def reson(x,F,B):
    """time-varying two-pole resonator, blockwise with carried state"""
    y=np.zeros_like(x); z=np.zeros(2); N=240
    for i in range(0,len(x),N):
        f=F[i]; r=np.exp(-np.pi*B/SR); a=[1,-2*r*np.cos(2*np.pi*f/SR),r*r]; g=(1-r)*np.sqrt(1-2*r*np.cos(4*np.pi*f/SR)+r*r)
        y[i:i+N],z=lfilter([g],a,x[i:i+N],zi=z)
    return y
def fan(dur,f0,late,hold):
    """one fan: s, then i gliding into a long u"""
    n=int(SR*dur); t=np.arange(n)/SR; s_len=.13; on=.10
    u=np.clip((t-on)/(dur-on),0,1)
    pitch=f0*(1+.10*np.clip((t-on)/.18,0,1)-.20*np.clip((t-hold)/(dur-hold),0,1)**1.3)*(1+.012*np.sin(2*np.pi*rng.uniform(4.5,6.5)*t+rng.uniform(0,6)))
    pitch*=1+.006*np.cumsum(rng.standard_normal(n))/np.sqrt(n)
    ph=np.cumsum(pitch)/SR; src=2*(ph%1)-1; src=src+.10*rng.standard_normal(n)
    k=np.clip((t-.20)/.20,0,1); k=k*k*(3-2*k); L=rng.uniform(.93,1.12)
    f1=(310+45*k)*L; f2=(2250-1430*k)*L; f3=(2950-600*k)*L
    v=reson(src,f1,75)+.75*reson(src,f2,110)+.28*reson(src,f3,170)
    env=np.clip((t-on)/.05,0,1)*np.clip((dur-t)/(dur-hold),0,1)**1.2
    s=bp(rng.standard_normal(n),4200,8200)*np.clip(t/.03,0,1)*np.clip((s_len+.03-t)/.05,0,1)*.32
    y=v/np.abs(v).max()*env+s; out=np.zeros(int(SR*late)+n); out[int(SR*late):]=y; return out
def add(a,b,at=0,g=1):
    i=int(at*SR); n=max(len(a),i+len(b)); o=np.zeros(n); o[:len(a)]=a; o[i:i+len(b)]+=b*g; return o
def crowd(dur,seed=1,bright=1.0):
    """a far stadium: noise in vowel bands that swells unevenly"""
    n=int(SR*dur); x=np.zeros(n)
    for lo,hi,g in((180,420,1),(420,900,.9),(900,1700,.4*bright),(1700,3200,.13*bright)):
        m=np.interp(np.arange(n),np.linspace(0,n,int(dur*9)+2),rng.uniform(.65,1,int(dur*9)+2)); x+=bp(rng.standard_normal(n),lo,hi)*m*g*np.sqrt(900/(hi-lo))
    return x/np.abs(x).max()
def env(n,pts): t,v=zip(*pts); return np.interp(np.arange(n)/SR,t,v)
def bell(f,d,v): 
    t=np.arange(int(SR*d))/SR; return v*(np.sin(2*np.pi*f*t)*np.exp(-3.2*t/d)+.35*np.sin(2*np.pi*2*f*t)*np.exp(-5*t/d)+.10*np.sin(2*np.pi*3.01*f*t)*np.exp(-9*t/d))*np.clip(t/.012,0,1)
def stomp(v=1):
    t=np.arange(int(SR*.32))/SR; f=52+60*np.exp(-t/.03); b=np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t/.09); o=.45*np.sin(4*np.pi*np.cumsum(f)/SR)*np.exp(-t/.06)
    return v*(b+o+.5*lp(rng.standard_normal(len(t)),420)*np.exp(-t/.035))*np.clip(t/.006,0,1)
def save(name,x,peak,trim=2.6):
    x=x[:int(SR*trim)]; f=int(.25*SR); x[-f:]*=np.linspace(1,0,f)**1.5; x=x/np.abs(x).max()*peak
    wavfile.write(D+name+'.wav',SR,(x*32767).astype('<i2')); print(name,round(len(x)/SR,2),'s rms',round(20*np.log10(np.sqrt((x**2).mean())),1),'dB')
# 1 crowd shouts it together
c=np.zeros(1)
for i in range(46):
    low=i%4!=0; f0=rng.uniform(125,205) if low else rng.uniform(230,330)
    c=add(c,fan(rng.uniform(1.25,1.6),f0,abs(rng.normal(0,.035)),rng.uniform(.75,1.0)),0,rng.uniform(.4,1))
c/=np.abs(c).max(); bed=crowd(2.4,bright=.8)*env(int(SR*2.4),[(0,.12),(.3,.34),(1.1,.42),(2.4,0)])
save('siuuu',lp(hall(add(c,bed,0,.55),1.3,.38,3600),5200),.62)
# 2 two pairs of slow music-box notes over a falling hush
x=np.zeros(1)
for f,at,v in((784,.0,.8),(659.3,.34,.9),(784,.86,.55),(659.3,1.22,.62)): x=add(x,add(bell(f/2,1.3,v),bell(f,1.0,v*.30)),at)
hush=lp(crowd(2.4,bright=.3),700)*env(int(SR*2.4),[(0,.30),(.7,.14),(1.6,.03),(2.4,0)])
save('night',lp(hall(add(x,hush,0,.5),1.5,.34,2400),3200),.46)
# 3 a loud arena, three stomps, silence
r=crowd(2.2)*env(int(SR*2.2),[(0,.25),(.25,.75),(.95,.85),(1.12,.10),(1.5,.02),(2.2,0)])
for at in(.42,.72,1.02): r=add(r,stomp(1),at,.95)
sh=bp(rng.standard_normal(int(SR*.6)),1500,4200)*env(int(SR*.6),[(0,0),(.1,1),(.35,.6),(.6,0)]); r=add(r,sh/np.abs(sh).max(),1.22,.13)
save('silencer',lp(hall(r,.8,.22,2200),4600),.60,2.3)

# The rest of the approved list (task 3384). These go straight into the app's folder: 24 kHz, at the loudness of
# crowd_siuuu. The three above are the approved files and are not written there again. Each function seeds the
# generator itself, so changing one sound leaves the others as they are.
APP=os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../../shared/src/commonMain/composeResources/files/sounds/signature/')
LUFS=-21.9
def loudness(x,sr):
    """integrated loudness of ITU-R BS.1770 for mono: K weighting, 400 ms blocks, two gates"""
    def biquad(b,a,y): return lfilter(np.array(b)/a[0],np.array(a)/a[0],y)
    w=2*np.pi*1681.97/sr; A=10**(3.9998/40); al=np.sin(w)/(2*.70718); c=np.cos(w); r=2*np.sqrt(A)*al
    y=biquad([A*((A+1)+(A-1)*c+r),-2*A*((A-1)+(A+1)*c),A*((A+1)+(A-1)*c-r)],[(A+1)-(A-1)*c+r,2*((A-1)-(A+1)*c),(A+1)-(A-1)*c-r],x)
    w=2*np.pi*38.135/sr; al=np.sin(w)/(2*.50033); c=np.cos(w)
    y=biquad([(1+c)/2,-(1+c),(1+c)/2],[1+al,-2*c,1-al],y)
    n=int(.4*sr); z=np.array([(y[i:i+n]**2).mean() for i in range(0,len(y)-n+1,int(.1*sr))])
    db=lambda v:-.691+10*np.log10(v+1e-12)
    z=z[db(z)>-70]; z=z[db(z)>db(z.mean())-10]; return db(z.mean())
def ship(name,x,trim=2.6,fade=.3):
    x=resample_poly(x,1,2); sr=SR//2; x=sosfilt(butter(2,35,'high',fs=sr,output='sos'),x)[:int(sr*trim)]
    a=int(.008*sr); x[:a]*=np.linspace(0,1,a); f=int(fade*sr); x[-f:]*=np.linspace(1,0,f)**1.5
    g=.1/np.sqrt((x**2).mean())
    for _ in range(8):  # peaks above the knee are rounded off, so the gain is found again
        y=x*g; over=np.abs(y)>.7; y[over]=np.sign(y[over])*(.7+.25*np.tanh((np.abs(y[over])-.7)/.25))
        g*=10**((LUFS-loudness(y,sr))/20)
    wavfile.write(APP+name+'.wav',sr,(y*32767).astype('<i2'))
    print(name,round(len(y)/sr,2),'s',round(loudness(y,sr),1),'LUFS peak',round(np.abs(y).max(),2))
def seed(s):
    global rng; rng=np.random.default_rng(s)
def noise(d): return rng.standard_normal(int(SR*d))
def unit(x): return x/np.abs(x).max()
def glide(a,b,d): return a*(b/a)**np.linspace(0,1,int(SR*d))
def tone(f): return np.sin(2*np.pi*np.cumsum(f)/SR)

# Shouted words by formant synthesis. A word is a list of sounds: (length in s, F1, F2, F3, voice,
# noise through the mouth (breath), noise band or None, noise level).
def seg(d,F,voice=1.0,breath=0.0,band=None,level=0.0): return (d,*F,voice,breath,band,level)
V=dict(a=(760,1300,2550),uh=(660,1200,2500),ah=(730,1100,2500),aw=(620,950,2500),o=(500,900,2450),oo=(370,800,2300),
       e=(560,1800,2550),i=(300,2250,2950),ih=(420,2000,2650),schwa=(500,1450,2500),y=(270,2250,3000),w=(300,650,2200),
       r=(360,1150,1600),l=(370,1150,2700),m=(270,900,2150),n=(270,1550,2500))
LIP=(350,800,2300); TIP=(300,1750,2700); BACK=(300,2100,2400)
def stop(place,voiced,next_=None,hold=.07,level=.5):
    """closure, burst and, when voiceless, a puff of breath into the next sound"""
    band={LIP:(400,1600),TIP:(3000,6500),BACK:(1500,3200)}[place]
    s=[seg(hold,place,.12 if voiced else 0),seg(.018,place,0,0,band,level)]
    if not voiced and next_: s.append(seg(.05,V[next_],0,.5))
    return s
def nasal(x,d=.11): return [seg(d,V[x],.45)]
def hiss(d,voice=0.0,level=.35,band=(4200,8500),F=TIP): return [seg(d,F,voice,0,band,level)]
def say(word,f0,L,rate,rise):
    """one fan says the word. L scales the mouth, rise is how far the pitch goes up"""
    durs=np.array([w[0] for w in word])*rate*rng.uniform(.98,1.02,len(word)); edges=np.concatenate([[0],np.cumsum(durs)])
    n=int(SR*edges[-1]); t=np.arange(n)/SR; i=np.clip(np.searchsorted(edges,t,'right')-1,0,len(word)-1)
    def track(k,ms): 
        x=np.array([w[k] for w in word],float)[i]; m=int(SR*ms/1000); return np.convolve(np.pad(x,m,'edge'),np.ones(m)/m,'same')[m:-m]
    u=t/edges[-1]
    pitch=f0*(1+rise*np.sin(np.pi*np.clip(u*1.15,0,1))-.16*np.clip((u-.72)/.28,0,1))*(1+.012*np.sin(2*np.pi*rng.uniform(4.5,6.5)*t+rng.uniform(0,6)))
    pitch*=1+.006*np.cumsum(rng.standard_normal(n))/np.sqrt(n)
    ph=(np.cumsum(pitch)/SR+rng.uniform())%1
    src=(2*ph-1)*track(4,16)+rng.standard_normal(n)*(.05*track(4,16)+.5*track(5,16))
    y=src
    for F,B in((track(1,35),90),(track(2,35),120),(track(3,35),180),(np.full(n,3500.),300),(np.full(n,4500.),450)):
        z=np.zeros(2); out=np.empty(n); r=np.exp(-np.pi*B/SR)
        for s in range(0,n,120):  # cascade of resonators with unit gain at 0 Hz
            c=2*r*np.cos(2*np.pi*min(F[s]*L,7000)/SR); out[s:s+120],z=lfilter([1-c+r*r],[1,-c,r*r],y[s:s+120],zi=z)
        y=out
    y=lp(y,3800,1); y/=np.sqrt((y**2).mean())+1e-9
    for k,w in enumerate(word):
        if w[6]:
            on=int(SR*edges[k]); off=int(SR*edges[k+1]); m=off-on; a=max(int(SR*(.004 if durs[k]<.03 else .025)),1)
            g=np.minimum(np.minimum(np.arange(m),np.arange(m)[::-1])/a,1)
            y[on:off]+=unit(bp(rng.standard_normal(m),w[6][0]*min(L,1.1),w[6][1]))*g*w[7]*4
    a=int(.02*SR); y[:a]*=np.linspace(0,1,a); y[-int(.08*SR):]*=np.linspace(1,0,int(.08*SR)); return y
def shout(word,s,fans=44,spread=.02,wet=.22,bed=.16,rise=.14):
    """many different fans, slightly apart, over a far stadium"""
    seed(s); c=np.zeros(1)
    for k in range(fans):
        low=k%3!=0; f0=rng.uniform(125,200) if low else rng.uniform(225,310); L=rng.uniform(.95,1.07) if low else rng.uniform(1.09,1.2)
        v=say(word,f0,L,rng.uniform(.99,1.01),rise*rng.uniform(.6,1.4))
        c=add(c,v/np.sqrt((v**2).mean()),.08+min(abs(rng.normal(0,spread)),2.5*spread),rng.uniform(.65,1))
    c=unit(c); d=min(len(c)/SR+.7,2.6); far=crowd(d,bright=.6)*env(int(SR*d),[(0,.1),(.4,.5),(d*.6,.8),(d,0)])
    return lp(hall(add(c,far,0,bed),1.0,wet,3600),6500)

def word_vamos():
    return stop(LIP,True,hold=.06,level=.35)+[seg(.34,V['a'])]+nasal('m')+[seg(.34,V['o']),*hiss(.24,level=.3)]
def word_come_on():
    return stop(BACK,False,'uh',level=.7)+[seg(.20,V['uh'])]+nasal('m',.13)+[seg(.42,V['aw']),seg(.20,V['n'],.45)]
def word_lets_go():
    return [seg(.10,V['l'],.6),seg(.19,V['e'])]+stop(TIP,False,hold=.05,level=.4)+hiss(.15)+stop(BACK,True,hold=.07,level=.6)+[seg(.30,V['o']),seg(.26,V['oo'],.9)]
def word_omaha():
    return [seg(.26,V['o']),seg(.07,V['oo']),seg(.11,(250,1000,2200),.25),seg(.16,V['schwa'],.8),seg(.11,V['ah'],0,1.5),seg(.46,V['ah'])]
def word_here_we_go():
    return [seg(.08,V['ih'],0,.6),seg(.20,V['i']),seg(.14,V['r'],.8),seg(.09,V['w'],.6),seg(.22,V['i'])]+stop(BACK,True,hold=.08,level=.6)+[seg(.30,V['o']),seg(.22,V['oo'],.9)]
def word_jazda():
    return [seg(.09,(260,2500,3100),.5),seg(.20,V['a']),seg(.11,(300,1650,2600),.75,0,(4000,7500),.06),seg(.04,TIP,.35),seg(.012,TIP,.7,0,(2500,5000),.25),seg(.18,V['a'],.9)]
def word_chum_jetze():
    return [seg(.16,V['oo'],0,0,(1500,3500),.7),seg(.18,V['oo']),seg(.11,V['m'],.4),seg(.08,V['y'],.8),seg(.22,V['e'])]+stop(TIP,False,hold=.08,level=.6)+hiss(.12,level=.3)+[seg(.10,V['schwa'],.9)]

def crowd_vamos(): ship('crowd_vamos',shout(word_vamos(),11,fans=46,spread=.018,wet=.2,bed=.16))
def crowd_come_on(): ship('crowd_come_on',shout(word_come_on(),12,fans=46,spread=.012,wet=.14,bed=.1))
def crowd_lets_go(): ship('crowd_lets_go',shout(word_lets_go(),13,fans=46,spread=.018,wet=.2,bed=.16))
def crowd_omaha(): ship('crowd_omaha',shout(word_omaha(),14,fans=30,spread=.01,wet=.08,bed=.05))
def crowd_here_we_go(): ship('crowd_here_we_go',shout(word_here_we_go(),15,fans=36,spread=.012,wet=.12,bed=.08))
def crowd_jazda(): ship('crowd_jazda',shout(word_jazda(),16,fans=30,spread=.01,wet=.08,bed=.05,rise=.08))
def crowd_chum_jetze(): ship('crowd_chum_jetze',shout(word_chum_jetze(),217,fans=30,spread=.01,wet=.08,bed=.05))

def roar(d,pts,s):
    """a stadium with many long open-mouthed voices"""
    seed(s); c=crowd(d,bright=.7)*.5
    for k in range(34):
        low=k%4!=0; f0=rng.uniform(120,210) if low else rng.uniform(240,340); length=rng.uniform(.6,.75)*d
        v=say([seg(.12,V['e'],.5,.3),seg(length,V['a' if k%3 else 'aw'])],f0,rng.uniform(.95,1.18),1,rng.uniform(.08,.2))
        c=add(c,v/np.sqrt((v**2).mean()),rng.uniform(0,.3),.035*rng.uniform(.5,1))
    c=c[:int(SR*d)]; return c*env(len(c),pts)
def thump(f=55,d=.5):
    t=np.arange(int(SR*d))/SR; return (tone(f*(1+1.1*np.exp(-t/.03)))*np.exp(-t/.14)+.3*lp(rng.standard_normal(len(t)),300)*np.exp(-t/.04))*np.clip(t/.008,0,1)
def crowd_roar(): ship('crowd_roar',hall(roar(2.4,[(0,.05),(.35,.8),(.9,1),(2.4,0)],21),1.2,.3,3000))
def cheer_thump():
    x=roar(2.3,[(0,.08),(.5,.35),(.68,1),(1.3,.65),(2.3,0)],22); seed(23)
    ship('cheer_thump',hall(add(x,thump(),.6,1.5),.9,.2,2600))
def drum(f,v=1,d=.28):
    t=np.arange(int(SR*d))/SR; return v*(tone(f*(1+.5*np.exp(-t/.018)))*np.exp(-t/(d*.3))+.25*tone(np.full(len(t),f*2.3))*np.exp(-t/.04)+.25*lp(rng.standard_normal(len(t)),1800)*np.exp(-t/.012))*np.clip(t/.005,0,1)
def drum_groove():
    seed(24); x=np.zeros(int(SR*2.4))
    for at,f,v in((0,75,1),(.23,190,.5),(.35,190,.4),(.47,130,.7),(.70,75,.9),(.94,190,.55),(1.06,150,.5),(1.18,75,1),(1.41,190,.45),(1.53,190,.5),(1.65,130,.8),(1.88,65,1)):
        x=add(x,drum(f,v,.5 if f<100 else .25),at+rng.uniform(0,.008))
    ship('drum_groove',hall(x,.7,.22,3000))
def sweep(d,lo,hi,pts,s):
    seed(s); F=glide(lo,hi,d); n=len(F); x=noise(d); return unit(reson(x,F,F[n//2]*.5))*env(n,pts)
def airy_whoosh():
    a=sweep(1.5,250,2200,[(0,0),(.75,1),(1.0,.55),(1.5,0)],25); b=sweep(1.5,140,600,[(0,0),(.7,1),(1.5,0)],26)
    ship('airy_whoosh',hall(add(a,b,0,1.1),1.0,.3,4000),2.0)
def leap_land():
    x=sweep(.8,200,1600,[(0,0),(.55,1),(.8,.1)],27); x=add(x*.6,thump(50,.6),.74,1.3)
    r=roar(1.5,[(0,0),(.25,1),(.6,.7),(1.5,0)],28); ship('leap_land',hall(add(x,unit(r),.82,.75),.9,.22,2800))
def partial(f,d,decay,v,beat=0):
    t=np.arange(int(SR*d))/SR; return v*np.exp(-t/decay)*(np.sin(2*np.pi*f*t)+.6*np.sin(2*np.pi*(f+beat)*t))*np.clip(t/.02,0,1)
def bowl_ring():
    seed(29); x=np.zeros(int(SR*2.6))
    for f,v,dec in((220,1,1.3),(110,.5,1.1),(606,.38,.8),(1146,.14,.45),(1830,.04,.25)): x=add(x,partial(f,2.6,dec,v,rng.uniform(.8,2.2)))
    ship('bowl_ring',hall(x,1.4,.25,3000),fade=.7)
def knock(f,v):
    t=np.arange(int(SR*.3))/SR
    return v*(np.sin(2*np.pi*f*t)*np.exp(-t/.05)+.35*np.sin(2*np.pi*f*2.57*t)*np.exp(-t/.018)+.5*np.sin(2*np.pi*f/2*t)*np.exp(-t/.06)+.2*lp(rng.standard_normal(len(t)),1500)*np.exp(-t/.008))*np.clip(t/.006,0,1)
def wood_taps():
    seed(30); x=add(knock(330,1),knock(262,.85),.42); ship('wood_taps',hall(x,.8,.25,2600),1.5)
def count_chimes():
    seed(31); x=np.zeros(1)
    for f,at in((392,0),(493.9,.26),(587.3,.52),(784,.86)): x=add(x,add(bell(f,1.4,.8),bell(f/2,1.5,.7)),at)
    ship('count_chimes',lp(hall(x,1.4,.3,3000),4500))
def warm_swell():
    seed(32); t=np.arange(int(SR*2.4))/SR; x=np.zeros(len(t))
    for f,v in((98,1),(146.8,.8),(196,.8),(246.9,.55),(293.7,.4),(392,.25)):
        for det in(-.6,0,.7): x+=v*(np.sin(2*np.pi*(f+det)*t+rng.uniform(0,6))+.25*np.sin(4*np.pi*(f+det)*t+rng.uniform(0,6)))
    x=unit(x)*env(len(t),[(0,0),(.5,.55),(1.25,1),(2.4,0)]); bed=crowd(2.4,bright=.4)*env(len(t),[(0,0),(1.2,.25),(2.4,0)])
    ship('warm_swell',lp(hall(add(x,bed,0,.6),1.4,.35,2600),3600))
def kiss_sparkle():
    seed(33)
    smack=unit(reson(noise(.16),glide(1700,650,.16),260))*env(int(SR*.16),[(0,0),(.05,.25),(.11,1),(.125,.3),(.16,0)])
    x=smack*.5
    for k,f in enumerate((1046.5,1318.5,1568,2093,1760,2637)): x=add(x,bell(f,.8,.20*(.85**k)),.3+.085*k)
    x=add(x,add(bell(261.6,1.6,.55),bell(392,1.4,.3)),.3)
    ship('kiss_sparkle',hall(x,1.3,.32,5000),2.2)
def camera_click():
    seed(34)
    def blade(d,lo,hi,body):
        t=np.arange(int(SR*d))/SR; return (unit(bp(rng.standard_normal(len(t)),lo,hi))*np.exp(-t/.04)+body*np.sin(2*np.pi*140*t)*np.exp(-t/.06))*np.clip(t/.01,0,1)
    x=add(np.zeros(int(SR*.9)),blade(.14,700,2600,1.1),.05); x=add(x,blade(.16,500,1800,.9),.2,.8)
    x=add(x,unit(bp(noise(.24),900,2200))*env(int(SR*.24),[(0,0),(.04,1),(.2,.7),(.24,0)])*(.6+.4*np.sin(2*np.pi*46*np.arange(int(SR*.24))/SR)),.3,.45)
    ship('camera_click',lp(hall(x,.6,.18,2800),4200),1.1,.2)
def pot_bubble():
    seed(35); d=2.3; x=unit(bp(noise(d),2200,5200))*env(int(SR*d),[(0,0),(.3,.09),(1.6,.11),(d,0)])
    x=add(x,lp(noise(d),220)*env(int(SR*d),[(0,0),(.2,.9),(1.7,.9),(d,0)]),0,.8)
    for at in np.sort(rng.uniform(.05,1.9,34)):
        f=rng.uniform(110,360); L=rng.uniform(.06,.13); b=tone(glide(f,f*rng.uniform(1.7,2.4),L))
        x=add(x,b*np.sin(np.pi*np.linspace(0,1,len(b)))**1.5,at,rng.uniform(.25,.7))
    ship('pot_bubble',hall(x,.6,.15,2500))
def pluck(f,d=2.2):
    """a plucked string: a noise burst in a delay line that loses a little each round"""
    p=int(round(SR/f-.5)); a=np.zeros(p+2); a[0]=1; a[p]=a[p+1]=-.4985
    x=np.zeros(int(SR*d)); x[:p]=lp(rng.standard_normal(p),1800); y=lfilter([1],a,x); return unit(y)*np.clip(np.arange(len(y))/(SR*.006),0,1)
def guitar_strum():
    seed(36); x=np.zeros(1)
    for at0,v in((0,.65),(.42,1)):
        for k,f in enumerate((82.4,123.5,164.8,207.7,246.9,329.6)): x=add(x,pluck(f,1.9),at0+.028*k,v*(1-.07*k))
    ship('guitar_strum',lp(hall(x,.9,.22,3000),4000),fade=.5)

for make in(crowd_vamos,crowd_come_on,crowd_lets_go,crowd_omaha,crowd_here_we_go,crowd_jazda,crowd_chum_jetze,crowd_roar,cheer_thump,
            drum_groove,leap_land,airy_whoosh,bowl_ring,wood_taps,count_chimes,warm_swell,kiss_sparkle,camera_click,pot_bubble,guitar_strum):
    make()
