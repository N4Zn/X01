"""Vẽ hình mẫu mọi câu Tuyển sinh lớp 1 (1 bên màn hình) ra docs/tuyen-sinh-mau/mau_N.png. Vòng cam = đáp án đúng.
Chạy: python -I -X utf8 Tools/render_tuyensinh_mau.py"""
import json,os,glob
from PIL import Image,ImageDraw,ImageFont
R='Assets/Game/Resources/TuyenSinh/'
J=json.load(open(R+'questions.json',encoding='utf-8'))
L={'arc3':[(-170,415),(0,345),(170,415)],'arc2':[(-170,415),(170,415)],'arc2low':[(-170,425),(170,425)],'tonho':[(-133,480),(133,480)],
'u4':[(-174,476),(-71,377),(71,377),(174,476)],'arc3low':[(-176,459),(0,353),(176,459)],
'u6':[(-185,515),(-155,405),(-68,320),(68,320),(155,405),(185,515)]}
cache={}
def img(n):
    if n not in cache:
        f=[x for x in glob.glob(R+'images/'+n+'.*') if not x.endswith('.meta')]
        cache[n]=Image.open(f[0]).convert('RGBA') if f else None
    return cache[n]
def paste(c,n,cx,cy,w,h,keep=True):
    im=img(n)
    if im is None:
        ImageDraw.Draw(c).rectangle([cx-w/2,cy-h/2,cx+w/2,cy+h/2],outline=(255,0,0,255)); ImageDraw.Draw(c).text((cx-w/2,cy),'THIẾU '+n,fill=(255,0,0,255)); return
    if keep:
        s=min(w/im.width,h/im.height); W,H=int(im.width*s),int(im.height*s)
    else: W,H=int(w),int(h)
    c.alpha_composite(im.resize((max(1,W),max(1,H))),(int(cx-W/2),int(cy-H/2)))
FO=ImageFont.truetype('C:/Windows/Fonts/arialbd.ttf',72); FS=ImageFont.truetype('C:/Windows/Fonts/arial.ttf',15); FP=ImageFont.truetype('C:/Windows/Fonts/arialbd.ttf',44)
def render(q):
    c=Image.new('RGBA',(512,600),(142,220,48,255)); d=ImageDraw.Draw(c)
    d.ellipse([256-112,490,256+112,490+224],fill=(80,150,30,255))
    pr=q.get('prompt') or []
    if not pr: paste(c,'speaker',256,160,104,104)
    for p in pr:
        if p['img']=='panel': c.alpha_composite(Image.new('RGBA',(int(p['w']),int(p['h'])),(255,255,255,235)),(int(256+p['x']-p['w']/2),int(p['y']-p['h']/2)))
        elif p['img']=='?': d.text((256+p['x'],p['y']),'?',font=FP,fill=(230,110,0,255),anchor='mm')
        else: paste(c,p['img'],256+p['x'],p['y'],p['w'],p['h'],False)
    if q['layout']=='u6':
        for y in range(285,485,22): d.rectangle([255,y,257,y+11],fill=(255,255,255,255))
    pos=L[q['layout']]
    for i,o in enumerate(q['options']):
        x,y=256+pos[i][0],pos[i][1]; box=q.get('disc',100)
        if q['layout']=='tonho': box=o['size']; y-=box/2
        if q.get('bare'): paste(c,o['img'],x,y,box,box)
        else:
            if not q.get('invisible'): paste(c,'disc',x,y,box,box,False)
            if o.get('text'): d.text((x,y),o['text'],font=FO,fill=(30,40,60,255),anchor='mm')
            else: paste(c,o['img'],x,y,o['size'],o['size'])
        if i==q['correct']:
            rb=box*1.1 if q.get('invisible') else box
            r=img('ring_thin').resize((int(rb),int(rb))); t=Image.new('RGBA',r.size,(255,140,0,255)); t.putalpha(r.getchannel('A')); c.alpha_composite(t,(int(x-rb/2),int(y-rb/2)))
    d.rectangle([0,0,511,22],fill=(0,0,0,150)); d.text((4,3),f"{q['id']}  {q.get('say','')}",font=FS,fill=(255,255,255,255))
    return c.convert('RGB')
items=[q for q in J['questions'] if 'layout' in q]+[b for b in J['bank'] if b['pool']!='ql4_cu']+[b for b in J['bank'] if b['pool']=='ql4_cu']
S=0.62; w,h=int(512*S),int(600*S); per=12
os.makedirs('docs/tuyen-sinh-mau',exist_ok=True)
for f in glob.glob('docs/tuyen-sinh-mau/*.png'): os.remove(f)
for n in range(0,len(items),per):
    sheet=Image.new('RGB',(4*(w+2),3*(h+2)),(30,30,30))
    for k,q in enumerate(items[n:n+per]): sheet.paste(render(q).resize((w,h),Image.LANCZOS),((k%4)*(w+2),(k//4)*(h+2)))
    sheet.save(f'docs/tuyen-sinh-mau/mau_{n//per+1}.png')
print(len(items),'câu')
