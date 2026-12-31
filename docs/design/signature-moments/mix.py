import json,wave,numpy as np
e=json.load(open('out/ev.json')); SR=48000; o=np.zeros(int(SR*e['END']))
for t,n in e['EV']:
    w=wave.open(f'snd/{n}.wav'); assert w.getframerate()==SR; x=np.frombuffer(w.readframes(10**9),'<i2')/32768; g=1 if n.startswith('app_') else .72; i=int(t*SR); x=x[:len(o)-i]; o[i:i+len(x)]+=x*g
print('peak',abs(o).max()); w=wave.open('out/mix.wav','wb'); w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes((np.clip(o,-1,1)*32767).astype('<i2').tobytes()); print(e['EV'])
