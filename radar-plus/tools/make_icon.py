"""Menu icon (40x40): a radar's sweep, with things of different kinds on it."""
from PIL import Image, ImageDraw
import os
S=8; N=40*S
im=Image.new("RGBA",(N,N),(0,0,0,0)); d=ImageDraw.Draw(im)
d.rounded_rectangle([S,S,39*S,39*S],radius=6*S,fill=(20,25,32,255),outline=(8,12,16,255),width=S)
for r,c in ((15.5,(45,212,191,255)),(10,(33,110,104,255)),(4.5,(33,110,104,255))): d.ellipse([(20-r)*S,(20-r)*S,(20+r)*S,(20+r)*S],outline=c,width=int(1.2*S))
o=Image.new("RGBA",(N,N),(0,0,0,0)); od=ImageDraw.Draw(o)
for i in range(60): od.pieslice([5*S,5*S,35*S,35*S],-100+i,-98+i,fill=(45,212,191,20+i*2))
im=Image.alpha_composite(im,o); d=ImageDraw.Draw(im)
d.ellipse([24*S,10*S,31*S,17*S],fill=(255,138,30,255),outline=(10,14,18,255),width=S)
d.rectangle([9*S,21*S,15*S,27*S],fill=(215,255,254,255),outline=(10,14,18,255),width=S)
d.polygon([(23*S,31*S),(27*S,24*S),(31*S,31*S)],fill=(255,111,207,255),outline=(10,14,18,255))
im.resize((40,40),Image.LANCZOS).save(os.path.join(os.path.dirname(os.path.abspath(__file__)),"icon.png"))
