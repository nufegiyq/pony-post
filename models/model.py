# Toffee the pony and Thistle the donkey as real game models: bones, whole-number cubes and one small painted texture each.
# Front is -z, up is +y, 16 units = one block. All painting is done here in code.
import json,math,os,random,struct,zlib
def h(c): return tuple(int(c[i:i+2],16) for i in (0,2,4))
CLEAR=(0,0,0,0)
def shade(c,k): return tuple(max(0,min(255,int(q*k))) for q in c[:3])+(255,)
class Pony:
    def __init__(s,name,seed): s.name=name; s.B={}; s.r=random.Random(seed); s.S=128; s.px=[[CLEAR]*128 for _ in range(128)]; s.items=[]
    def bone(s,n,parent,pivot,rot=(0,0,0)): s.B[n]=dict(parent=parent,pivot=pivot,rot=rot,cubes=[])
    def cube(s,b,o,size,paint,inflate=0): c=dict(o=o,size=size,inflate=inflate,paint=paint,uv=None); s.B[b]['cubes'].append(c); s.items.append(c)
    def noise(s,c,v=.07): return shade(c,1+s.r.uniform(-v,v)) if len(c)==3 else c
    def faces(s,c):
        w,hh,d=c['size']; u,v=c['uv']
        return dict(east=(u,v+d,d,hh),north=(u+d,v+d,w,hh),west=(u+d+w,v+d,d,hh),south=(u+2*d+w,v+d,w,hh),up=(u+d,v,w,d),down=(u+d+w,v,w,d))
    def finish(s):
        x=y=row=0
        for c in sorted(s.items,key=lambda c:-(c['size'][1]+c['size'][2])):
            w,hh,d=c['size']; W,H=2*(w+d),d+hh
            if x+W>128: x=0; y+=row; row=0
            c['uv']=(x,y); x+=W; row=max(row,H); assert y+H<=128,(s.name,'texture is full')
        for c in s.items:
            for f,(u,v,w,hh) in s.faces(c).items():
                for j in range(hh):
                    for i in range(w):
                        q=c['paint'](f,i,j,w,hh); s.px[v+j][u+i]=CLEAR if q is None else s.noise(q)
        return s
def coat(r,a,b,p=.25): return lambda f,x,y,w,hh: b if r.random()<p else a
def parcel(col,dark,string,label=True): # brown paper, thin string off-centre, an address label with a stamp
    def p(f,x,y,w,hh):
        if f=='down': return dark
        if label and f in('east','west','north','south') and w>=5 and hh>=4 and w-4<=x<w-1 and 1<=y<3: return h('c4523f') if (x,y)==(w-2,1) else h('f4ecd8')
        if x==1 or (f=='up' and y==hh//2): return string
        if f!='up' and y==0: return dark
        return col
    return p
def crate(a,b,c): # a small wooden box: frame, planks, nails
    def p(f,x,y,w,hh):
        if f=='up': return b if y%2 else a
        if x in(0,w-1): return c
        return b if y%2 else a
    return p
INK=h('17110f'); WHT=(255,255,255); PINK=h('ef9d97')
def face(base,over=None,eye=(3,2,3),at=None):   # eye: width, first row, height; at: first column of each
    def p(f,x,y,w,hh):
        if f=='north':
            ew,ey,eh=eye
            for ex in at or (0,w-ew):
                if ex<=x<ex+ew and ey<=y<ey+eh: return (WHT if (x==ex and y==ey) else INK)
        q=over(f,x,y,w,hh) if over else None
        return q if q is not None else base(f,x,y,w,hh)
    return p
def muzzle(a,b,r):
    def p(f,x,y,w,hh):
        if f=='north':
            if y==1 and x in (1,w-2): return h('8a5a50')
            if y==hh-2 and abs(x-(w-1)/2)<=1: return h('8a5a50')
        return b if r.random()<.2 else a
    return p
def toffee():
    P=Pony('toffee',3); r=P.r
    A,A2,A3=h('7b5138'),h('6a4430'),h('58382a'); H,H2,H3=h('efd49c'),h('ddb978'),h('c79d5c'); GR,GR2,CR=h('5f8a48'),h('4d733b'),h('e8dbb4'); LE,LE2,GO=h('94623e'),h('7a4e30'),h('eec04f')
    fur=lambda f,x,y,w,hh: A3 if r.random()<.14 else A2 if r.random()<.35 else A
    def strands(seed): return lambda x: random.Random(seed*97+x//1).random()
    def hair(edge,cols=(H,H2,H3)): # painted locks; edge(face,x,w) says how far down each strand reaches
        def p(f,x,y,w,hh):
            if f=='down': return None
            if f!='up':
                e=edge(f,x,w,hh)
                if y>=e: return None
                if y>=e-1.2: return cols[2]
            return cols[(x*7+(y//3)*3+x//2)%3 if r.random()<.75 else r.randrange(3)]
        return p
    P.bone('root',None,(0,0,0)); P.bone('body','root',(0,8,0))
    P.cube('body',(-6,5,-9),(12,10,18),fur)
    k=random.Random(5); cut=[k.choice((3,4,4,5,5)) for _ in range(80)]
    P.cube('body',(-6,1,-9),(12,6,18),lambda f,x,y,w,hh: None if f in('up','down') or y>=cut[x+('north','east','south','west').index(f)*19] else (A3 if y>=cut[x+('north','east','south','west').index(f)*19]-1 else (A,A2,A2,A3)[(x*5+y//2)%4]),.35)
    P.bone('neck','body',(0,12,-7),(-20,0,0))
    P.cube('neck',(-4,11,-11),(8,9,6),fur)
    k2=random.Random(8); m1=[k2.choice((9,10,11,12,13)) for _ in range(60)]
    # slimmer towards the back, where it meets the body
    P.cube('neck',(-4,10,-9),(8,13,4),hair(lambda f,x,w,hh: 0 if f=='north' else m1[x+(20 if f=='west' else 0)+(40 if f=='south' else 0)]),.35)
    P.cube('neck',(-3,10,-5),(6,13,2),hair(lambda f,x,w,hh: 0 if f=='north' else m1[x+(30 if f=='west' else 8)+(40 if f=='south' else 0)]),.45)
    LV=h('7dab4c'),h('d8883a')
    def scarf(f,x,y,w,hh): return GR if y in(0,hh-1) else CR
    P.cube('neck',(-5,13,-12),(10,3,8),scarf,.1)
    P.cube('body',(.8,5,-10),(3,8,1),lambda f,x,y,w,hh: (GR2 if x%2 else None) if y==hh-1 and f in('north','south') else GR if (y//2)%2 else CR)
    P.bone('head','body',(0,19,-11))
    P.cube('head',(-5,16,-18),(10,9,8),face(fur,lambda f,x,y,w,hh: PINK if f=='north' and y==6 and x in(0,w-1) else None,(2,2,3),(0,7)))
    P.cube('head',(-4,16,-21),(8,4,3),muzzle(h('d8b594'),h('caa482'),r))
    fr=[8,7,5,3,2,2,1,1,1,2] # the fringe falls over one eye
    k3=random.Random(4); sd=[k3.choice((4,5,6,7,8)) for _ in range(40)]
    P.cube('head',(-5,16,-18),(10,9,8),hair(lambda f,x,w,hh: fr[x] if f=='north' else (9 if f=='south' else sd[x]-(3 if (f=='east' and x>5) or (f=='west' and x<2) else 0))),.45)
    # joins the mane on the head to the mane on the neck; part of the head, so it turns along
    k4=random.Random(11); bk1=[k4.choice((8,9,9,10)) for _ in range(40)]
    P.cube('head',(-4,14,-11),(8,11,3),hair(lambda f,x,w,hh: 0 if f=='north' else bk1[x+(10 if f=='west' else 0)+(20 if f=='south' else 0)]),.55)
    ear=lambda f,x,y,w,hh: h('d79a86') if f=='north' and x==1 and y>0 else A2
    P.bone('ear_l','head',(3.5,25,-13),(0,0,-10)); P.cube('ear_l',(2,24,-14),(3,4,2),ear)
    P.bone('ear_r','head',(-3.5,25,-13),(0,0,10)); P.cube('ear_r',(-5,24,-14),(3,4,2),ear)
    for n,x,z in(('leg_fl',1.5,-8),('leg_fr',-5.5,-8),('leg_bl',1.5,4),('leg_br',-5.5,4)):
        P.bone(n,'root',(x+2,7,z+2)); P.cube(n,(x,0,z),(4,7,4),lambda f,x,y,w,hh: h('3b2a22') if y==hh-1 and f!='up' else A2)
        ft=[random.Random(x_).choice((4,4,4)) for x_ in range(8)]
        P.cube(n,(x,1,z),(4,3,4),lambda f,x,y,w,hh: H3 if f=='up' else None if f=='down' or y>=ft[x] else (H,H2,H)[(x+y)%3],.4)
    P.bone('tail','body',(0,14,9),(-20,0,0)); tl=[8,10,11,9]
    P.cube('tail',(-2,3,8),(4,11,4),hair(lambda f,x,w,hh: tl[x]),.2)
    # blanket and bags
    P.cube('body',(-6,6,0),(12,9,7),lambda f,x,y,w,hh: None if f in('down','north','south') else (GO if f!='up' and y==hh-1 else CR if (y if f=='up' else x)in(1,5) else GR),.3)
    bag=lambda f,x,y,w,hh: GO if f in('east','west') and y in(2,3) and x==2 else LE if y<2 or f=='up' else LE2
    P.cube('body',(6,6,1),(3,6,5),bag,.2); P.cube('body',(-9,6,1),(3,6,5),bag,.2)
    P.cube('body',(-4,15,0),(8,4,7),crate(h('c08f55'),h('a67844'),h('6f4a28')),.1)
    P.bone('pack2','body',(0,19,3),(0,-12,0)); P.cube('pack2',(-3,19,1),(6,4,5),parcel(h('dcb47c'),h('b98d57'),h('7a4f2e')),.1)
    P.bone('pack3','body',(0,23,3),(0,20,0)); P.cube('pack3',(-2,23,1),(5,2,4),parcel(h('efe6cf'),h('cfc2a0'),h('5b6f8a'),False),.1)
    IR=h('4a4a54')
    P.bone('lantern','body',(-8,13,-4)); P.cube('lantern',(-9.2,7,-6),(3,5,3),lambda f,x,y,w,hh: IR if f in('up','down') or y in(0,hh-1) else (h('ffd873')+(254,) if x!=1 else h('fff3c4')+(254,))); P.cube('lantern',(-8.2,12,-5),(1,2,1),lambda *a: IR)
    P.cube('neck',(-6.4,14,-6),(2,1,2),lambda *a: LV[1])      # one orange leaf; the green ones looked like cut-off scarf
    return P.finish()
def thistle(eye=(2,3,2)):
    P=Pony('donkey',6); r=P.r
    A,A2=h('f1e4cc'),h('e2d1b2'); C1,C2,C3=h('a8623a'),h('934f2e'),h('7a3f25'); H,H2=h('8a4a2c'),h('6f3920'); YE,YE2=h('f0bd42'),h('d99f2c'); BA,BA2,BA3=h('d6aa69'),h('bb8c4c'),h('9d7238'); RE=h('d2654a')
    def coatp(blobs):
        def p(f,x,y,w,hh):
            for g,cx,cy,rx,ry in blobs:
                if g==f and ((x-cx)/rx)**2+((y-cy)/ry)**2<1.05: return C2 if r.random()<.3 else C1
            return A2 if r.random()<.22 else A
        return p
    P.bone('root',None,(0,0,0)); P.bone('body','root',(0,12,0))
    spots=coatp((('west',4,3,4.6,4.6),('west',14,3,3.6,5),('east',11,4,4.5,4.5),('east',1,2,3.5,4),('up',7,4,4,4),('up',3,13,4,4),('south',6,2,4,4)))
    cross=lambda f,x,y,w,hh: C3 if (f=='up' and (x in(4,5) or y in(4,5))) or (f in('east','west') and y<4 and (x in(4,5) if f=='west' else x in(11,12))) else spots(f,x,y,w,hh)
    P.cube('body',(-5,9,-8),(10,9,17),cross)
    P.bone('neck','body',(0,14,-6),(-40,0,0)); P.cube('neck',(-3,14,-10),(6,10,6),coatp((('west',5,2,3,4),)))
    mn=[9,10,11,10,9,8,9,10]
    P.cube('neck',(-1,14,-5),(2,12,3),lambda f,x,y,w,hh: None if f=='down' else C3 if (x+y)%3==0 else H2,.2)
    P.cube('neck',(-4,16,-11),(8,3,8),lambda f,x,y,w,hh: WHT if y==1 and x%3==1 and f!='up' else YE2 if y==2 else YE,.15)
    P.bone('bandana','neck',(0,17,-11),(37,0,0)); P.cube('bandana',(-4,12,-12),(8,5,1),lambda f,x,y,w,hh: None if f in('north','south') and (x<y or x>w-1-y) else None if f in('east','west','down') else WHT if (x+y)%3==1 and y<4 and 0<x<w-1 else YE if y else YE2)
    # a donkey's head: carried low and forward, narrow, with a long heavy pale nose
    P.bone('head','body',(0,21,-12.5),(-5,0,0))
    P.cube('head',(-4,17,-19),(8,8,8),face(coatp((('west',2,2,6,6),('up',7,3,3.6,5))),lambda f,x,y,w,hh: (C2 if r.random()<.3 else C1) if f=='north' and x>=5 and y<=5 else None,eye,(1,5)))
    P.cube('head',(-3,15,-24),(6,5,6),lambda f,x,y,w,hh: h('7d5a4c') if f=='north' and ((y==1 and x in(1,4)) or (y==3 and 1<x<4)) else (A2 if r.random()<.22 else A) if (f=='west' and x<3) or (f=='east' and x>3) or (f=='up' and y>3) else h('ecc9b0') if (f!='up' and y>=3) or r.random()<.12 else h('fbe3cf'))
    P.cube('head',(-1,25,-19),(2,3,8),lambda f,x,y,w,hh: None if f=='down' else C3 if (x+y)%3==0 else H2,.1); P.cube('head',(-1,21,-20),(2,6,1),lambda f,x,y,w,hh: None if f=='north' and y==hh-1 and x else C3 if (x+y)%3==0 else H2)
    # long ears held out to the sides and a little back, not straight up
    tip=h('4d3226'); ear=lambda f,x,y,w,hh: tip if y<2 or f=='up' else PINK if f=='north' and x==1 and y<hh-1 else A
    P.bone('ear_l','head',(3,24,-13),(12,0,-54)); P.cube('ear_l',(1.5,24,-14),(3,6,2),ear)
    P.bone('ear_r','head',(-3,24,-13),(12,0,54)); P.cube('ear_r',(-4.5,24,-14),(3,6,2),lambda f,x,y,w,hh: tip if y<2 or f=='up' else C1 if f!='north' or x!=1 or y==hh-1 else PINK)
    for n,x,z,pt in(('leg_fl',1,-7,0),('leg_fr',-5,-7,0),('leg_bl',1,4,1),('leg_br',-5,4,0)):
        P.bone(n,'root',(x+2,10,z+2)); P.cube(n,(x,0,z),(4,10,4),lambda f,x,y,w,hh,pt=pt: h('5a3b2c') if y>=hh-2 and f!='up' else C1 if pt and y<4 else A2 if r.random()<.25 else A,-.04)
    P.bone('tail','body',(0,17,8),(-14,0,0)); P.cube('tail',(-1,10,8),(1,7,1),lambda *a: C1)
    P.cube('tail',(-1.5,7,7.5),(2,4,2),lambda f,x,y,w,hh: tip if (x+y)%3==0 else H2)
    P.cube('body',(-5,11,0),(10,7,8),lambda f,x,y,w,hh: None if f in('down','north','south') else WHT if (y if f=='up' else x)in(1,6) else RE,.3)
    bk=lambda f,x,y,w,hh: BA3 if y==0 else (BA,BA2)[(x//2+y)%2]
    FL=(h('f08db0'),(250,250,250),h('f6cd48'),h('8ab2ef')); top=[1,0,2,0,1,2,0]
    def fl(f,x,y,w,hh):
        if f in('up','down'): return None
        if f in('north','south'): x=0 if f=='north' else 4
        q=y-top[x//3]
        return None if q<0 or x%3==2 else FL[(x//3)%4] if q<2 else (h('6b9c46') if x%3==0 else None)
    for x in(5,-9): P.cube('body',(x,10,1),(4,5,7),bk,.1); P.cube('body',(x+1+(x<0),15,1),(1,4,7),fl)
    P.cube('body',(-3,18,1),(6,4,6),parcel(h('dcb47c'),h('b98d57'),h('7a4f2e')),.1)
    return P.finish()
