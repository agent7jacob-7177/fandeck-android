"""Signature sounds, all synthesised here: no recordings, no voice models, nobody's voice."""
import numpy as np, os
from scipy.signal import lfilter, butter, sosfilt, fftconvolve, resample_poly
from scipy.io import wavfile
SR=48000; rng=np.random.default_rng(7); D=os.path.dirname(os.path.abspath(__file__))+'/snd/'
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
