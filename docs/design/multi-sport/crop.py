"""Crops each img/*.jpg around the face: wide (card) and tall (table)."""
import cv2,glob,os
# The detector finds a false face here; box set by hand.
BOX={"img/iga_świątek.jpg":(350,110,250,315)}
c=cv2.CascadeClassifier(cv2.data.haarcascades+"haarcascade_frontalface_default.xml")
for f in sorted(glob.glob("img/*.jpg")):
    if "__" in f: continue
    im=cv2.imread(f);H,W=im.shape[:2];g=cv2.cvtColor(im,cv2.COLOR_BGR2GRAY)
    fs=c.detectMultiScale(g,1.05,6,minSize=(W//10,W//10))
    if not len(fs): print(f,"NOFACE",W,H); continue
    x,y,w,h=BOX.get(f) or max(fs,key=lambda r:r[2]*r[3]); print(f,W,H,x,y,w,h,len(fs))
    for tag,ar,frac,up in (("wide",192/118,.50,.30),("tall",92/98,.42,.30)):
        ch=min(h/frac,H,W/ar);cw=ch*ar
        x0=min(max(x+w/2-cw/2,0),W-cw);y0=min(max(y-ch*up,0),H-ch)
        o=im[int(y0):int(y0+ch),int(x0):int(x0+cw)];cv2.imwrite(f[:-4]+"__"+tag+".jpg",o,[1,92])
