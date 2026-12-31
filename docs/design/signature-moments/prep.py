from PIL import Image, ImageDraw, ImageFilter
import numpy as np, cv2, json
S='shots/'
def deglow(im,box):
    # the emulator's keyboard-focus ring: saturated green pixels
    a=np.asarray(im).copy(); x0,y0,x1,y1=box; r=a[y0:y1,x0:x1]; c=r.astype(int); m=((c[...,1]>c[...,0]+45)&(c[...,1]>c[...,2]+30)).astype(np.uint8)*255
    m=cv2.dilate(m,np.ones((7,7),np.uint8)); a[y0:y1,x0:x1]=cv2.inpaint(r[:,:,::-1].copy(),m,7,cv2.INPAINT_TELEA)[:,:,::-1]; return Image.fromarray(a)
T=Image.open(S+'table.png').convert('RGB'); F=Image.open(S+'first.png').convert('RGB')
T.paste(F.crop((560,128,1080,290)),(560,128)); T=deglow(T,(560,128,1080,285)); T.save('img/table.png')
nodes=json.load(open(S+'table.json')); spots={}
CARD=(21,360,699,1321); 
for i,r in enumerate(nodes):
    for k,n in(('ronaldo','Cristiano Ronaldo'),('curry','Stephen Curry'),('james','LeBron James')):
        if (r[2] or '').startswith(n): spots[k]={'outer':r[3]}
W,H=200,284
for k,s in spots.items():
    x0,y0,x1,y1=s['outer']; w,h=x1-x0,y1-y0; best=min(np.arange(0,8,.05),key=lambda a:abs(W*np.cos(np.radians(a))+W*292/206*np.sin(np.radians(a))-w)); s['rot']=float(best); s['cx']=(x0+x1)/2; s['cy']=(y0+y1)/2; s['w']=W
    m=np.zeros((2400,1080),np.uint8); cv2.rectangle(m,(x0-13,y0-34),(x1+13 if x1<1060 else 1079,y1+22),255,-1)
    g=cv2.inpaint(np.asarray(T)[:,:,::-1].copy(),m,9,cv2.INPAINT_TELEA); G=Image.fromarray(g[:,:,::-1]); G.save(f'img/gap_{k}.png')
    b=np.asarray(G.filter(ImageFilter.GaussianBlur(13))).astype(float)*.25+np.array([16,20,17])*.75; B=Image.fromarray(b.astype('uint8')); B.save(f'img/blur_{k}.png')
    R=Image.open(S+f'pinned_{k}.png').convert('RGB'); R=deglow(R,(0,128,300,300)); c=R.crop(CARD); a=Image.new('L',(c.width*4,c.height*4),0); ImageDraw.Draw(a).rounded_rectangle((3,3,c.width*4-4,c.height*4-4),46*4,fill=255); c.putalpha(a.resize(c.size,Image.LANCZOS)); c.save(f'img/card_{k}.png')
    h=np.asarray(R.crop((21,1355,699,1415)).convert('L')).astype(float); al=np.clip((h-60)/110,0,1)*255; hint=Image.new('RGBA',(678,60),(196,205,199,0)); hint.putalpha(Image.fromarray(al.astype('uint8'))); hint.save(f'img/hint_{k}.png'); R.crop((0,128,1080,290)).save(f'img/bar_{k}.png'); R.crop((704,290,1080,2400)).save(f'img/rail_{k}.png')
json.dump(spots,open('img/spots.json','w')); print(spots)
