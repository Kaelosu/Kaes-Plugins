"""Menu icon (40x40): three switches, two of them on."""
from PIL import Image, ImageDraw
import os
S=8; N=40*S
im=Image.new("RGBA",(N,N),(0,0,0,0)); d=ImageDraw.Draw(im)
d.rounded_rectangle([S,S,39*S,39*S],radius=6*S,fill=(20,25,32,255),outline=(8,12,16,255),width=S)
for i,(on,c) in enumerate(((1,(123,216,79,255)),(0,(100,116,129,255)),(1,(255,210,63,255)))):
    y=(8+i*9)*S
    d.rounded_rectangle([10*S,y,30*S,y+6*S],radius=3*S,fill=c)
    x=(23 if on else 10)*S
    d.ellipse([x-S*.5,y-S*.5,x+6.5*S+S*.5,y+6.5*S],fill=(228,235,241,255),outline=(10,14,18,255),width=S//2)
im.resize((40,40),Image.LANCZOS).save(os.path.join(os.path.dirname(os.path.abspath(__file__)),"icon.png"))
