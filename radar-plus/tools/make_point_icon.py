"""Menu icon (40x40): a cross on a thing, with the radar's teal."""
from PIL import Image, ImageDraw
import os
S=8; N=40*S
im=Image.new("RGBA",(N,N),(0,0,0,0)); d=ImageDraw.Draw(im)
d.rounded_rectangle([S,S,39*S,39*S],radius=6*S,fill=(20,25,32,255),outline=(8,12,16,255),width=S)
d.rectangle([13*S,15*S,27*S,27*S],fill=(255,138,30,255),outline=(10,14,18,255),width=S); d.line([13*S,20*S,27*S,20*S],fill=(10,14,18,255),width=S)
T=(45,212,191,255)
d.ellipse([8*S,8*S,32*S,32*S],outline=T,width=int(1.6*S))
for a in ((20,4,20,12),(20,28,20,36),(4,20,12,20),(28,20,36,20)): d.line([v*S for v in a],fill=T,width=2*S)
im.resize((40,40),Image.LANCZOS).save(os.path.join(os.path.dirname(os.path.abspath(__file__)),"point.png"))
