# Turns models/model.py into the two packs (Java and Bedrock) and the bone list the plugin moves on Java.
# The model is right-handed with the front at -z. Java item models use the same axes. Bedrock mirrors x.
import json,os,shutil,struct,sys,zipfile,zlib
sys.dont_write_bytecode=True; sys.path.insert(0,'models')
from model import *
def png(px,path):
    raw=b''.join(b'\0'+b''.join(bytes(p) for p in r) for r in px); ch=lambda t,d: struct.pack('>I',len(d))+t+d+struct.pack('>I',zlib.crc32(t+d))
    open(path,'wb').write(b'\x89PNG\r\n\x1a\n'+ch(b'IHDR',struct.pack('>IIBBBBB',len(px[0]),len(px),8,6,0,0,0))+ch(b'IDAT',zlib.compress(raw,9))+ch(b'IEND',b''))
NS='ponypost'; SC=.9375; P=[toffee(),thistle()]; P[1].name='thistle'
def w(p,o): os.makedirs(os.path.dirname(p),exist_ok=True); json.dump(o,open(p,'w'),indent=1)
for d in('jpack','bpack'): shutil.rmtree(d,ignore_errors=True)
n4=lambda q: round(q,4)
w('jpack/pack.mcmeta',{"pack":{"description":"Toffee the pony and Thistle the donkey","min_format":97,"max_format":97}})
def settle(cubes):
    """Where one cube's back rests exactly on another cube, sink it in slightly. Bedrock draws both sides of every face, so they would flicker."""
    lo=[[c['o'][k]-c['inflate'] for k in range(3)] for c in cubes]; hi=[[c['o'][k]+c['size'][k]+c['inflate'] for k in range(3)] for c in cubes]; out=[[list(c['o']),list(c['size'])] for c in cubes]
    for i in range(len(cubes)):
        for j in range(len(cubes)):
            for ax in range(3):
                e=[k for k in range(3) if k!=ax]
                if i==j or min(min(hi[i][k],hi[j][k])-max(lo[i][k],lo[j][k]) for k in e)<=.05: continue
                small=lambda q: (hi[q][e[0]]-lo[q][e[0]])*(hi[q][e[1]]-lo[q][e[1]])
                if small(i)>small(j) or small(i)==small(j) and i<j: continue
                if abs(hi[i][ax]-lo[j][ax])>=.03 and abs(lo[i][ax]-hi[j][ax])>=.03: continue
                for k in e:                                  # and keep its edges off the other cube's edges
                    if abs(hi[i][k]-hi[j][k])<.03: out[i][1][k]-=.04
                    if abs(lo[i][k]-lo[j][k])<.03: out[i][0][k]+=.04; out[i][1][k]-=.04
                if abs(hi[i][ax]-lo[j][ax])<.03: out[i][1][ax]=cubes[i]['size'][ax]+.08
                if abs(lo[i][ax]-hi[j][ax])<.03: out[i][0][ax]=cubes[i]['o'][ax]-.08; out[i][1][ax]=cubes[i]['size'][ax]+.08
    return out
rig=[]; ents=[]
for m in P:
    os.makedirs(f'jpack/assets/{NS}/textures/item',exist_ok=True); png(m.px,f'jpack/assets/{NS}/textures/item/{m.name}.png')
    os.makedirs('bpack/textures/entity',exist_ok=True)
    # On Bedrock a low alpha means "shines by itself", so only the lantern's panes get it
    png([[(q[:3]+(60,) if q[3]==254 else q) for q in r] for r in m.px],f'bpack/textures/entity/{m.name}.png')
    bones=[]
    for n,b in m.B.items():
        pv,rt=b['pivot'],b['rot']; rig.append(' '.join(map(str,[m.name,n,b['parent'] or '-',*map(n4,pv),*rt,1 if b['cubes'] else 0])))
        els=[]; cubes=[]
        for c,(o,s) in zip(b['cubes'],settle(b['cubes'])):
            f={k:(u,v,u+a,v+h_) for k,(u,v,a,h_) in m.faces(c).items()}; u1,v1,u2,v2=f['down']; f['down']=(u1,v2,u2,v1)
            i=c['inflate']
            fr=[n4(8+o[k]-pv[k]-i) for k in range(3)]; to=[n4(8+o[k]-pv[k]+s[k]+i) for k in range(3)]
            assert all(-16<=q<=32 for q in fr+to),(m.name,n,fr,to)
            blank=lambda k:(lambda x,y,ww,hh: all(m.px[y+j][x+i_][3]==0 for j in range(hh) for i_ in range(ww)))(*m.faces(c)[k])
            els.append({"from":fr,"to":to,"faces":{k:{"uv":[q/8 for q in a],"texture":"#coat"} for k,a in f.items() if not blank(k)}})
            uv={}
            for k,(a1,b1,a2,b2) in f.items():
                if blank(k): continue
                uv[k]={"uv":[a2,b2],"uv_size":[a1-a2,b1-b2]} if k in('up','down') else {"uv":[a1,b1],"uv_size":[a2-a1,b2-b1]}
            q={"origin":[n4(-(o[0]+s[0])),n4(o[1]),n4(o[2])],"size":[n4(k) for k in s],"uv":uv}
            if i: q["inflate"]=i
            cubes.append(q)
        if els:
            w(f'jpack/assets/{NS}/models/item/{m.name}_{n}.json',{"textures":{"coat":f"{NS}:item/{m.name}","particle":f"{NS}:item/{m.name}"},"elements":els})
            w(f'jpack/assets/{NS}/items/{m.name}_{n}.json',{"model":{"type":"minecraft:model","model":f"{NS}:item/{m.name}_{n}"}})
        g={"name":n,"pivot":[-pv[0] if pv[0] else 0,pv[1],pv[2]]}
        if b['parent']: g["parent"]=b['parent']
        if any(rt): g["rotation"]=[-rt[0],-rt[1],rt[2]]
        if cubes: g["cubes"]=cubes
        bones.append(g)
    w(f'bpack/models/entity/{m.name}.geo.json',{"format_version":"1.12.0","minecraft:geometry":[{"description":{"identifier":f"geometry.{NS}.{m.name}","texture_width":128,"texture_height":128,"visible_bounds_width":5,"visible_bounds_height":4,"visible_bounds_offset":[0,1.2,0]},"bones":bones}]})
    lamp='lantern' in m.B
    w(f'bpack/entity/{m.name}.entity.json',{"format_version":"1.10.0","minecraft:client_entity":{"description":{"identifier":f"{NS}:{m.name}","materials":{"default":"entity_alphatest","lamp":"entity_emissive_alpha"},"textures":{"default":f"textures/entity/{m.name}"},"geometry":{"default":f"geometry.{NS}.{m.name}"},
      "scripts":{"scale":str(SC),"animate":["idle","look",{"walk":"query.modified_move_speed > 0.01"}]},"animations":{"idle":f"animation.{NS}.{m.name}.idle","look":f"animation.{NS}.look","walk":f"animation.{NS}.{m.name}.walk"},"render_controllers":[f"controller.render.{NS}.{m.name}"]}}})
    w(f'bpack/render_controllers/{m.name}.json',{"format_version":"1.8.0","render_controllers":{f"controller.render.{NS}.{m.name}":{"geometry":"Geometry.default","materials":[{"*":"Material.default"}]+([{"lantern":"Material.lamp"}] if lamp else []),"textures":["Texture.default"]}}})
    t="query.life_time"; k,am=(110.0,30) if lamp else (85.0,27); sp="math.min(query.modified_move_speed * 6.0, 1.0)"; up=lambda ph: f"math.max(0, math.sin(query.modified_distance_moved * {k} + {ph})) * 1.8 * {sp}"; c=lambda ph: f"math.cos(query.modified_distance_moved * {k} + {ph}) * {am} * {sp}"
    idle={"body":{"position":[0,f"math.sin({t}*100)*0.1",0]},"tail":{"rotation":[0,0,f"math.sin({t}*80)*9"]},
      "ear_l":{"rotation":[0,0,f"math.sin({t}*47) > 0.95 ? math.sin({t}*1100)*10 : 0"]},"ear_r":{"rotation":[0,0,f"math.sin({t}*61+50) > 0.95 ? math.sin({t}*1100)*10 : 0"]}}
    walk={"body":{"position":[0,f"math.abs(math.sin(query.modified_distance_moved * {k})) * 0.5 * {sp}",0],"rotation":[0,0,f"math.sin(query.modified_distance_moved * {k}) * {2.5 if lamp else 1.2} * {sp}"]},**{l:{"rotation":[c(q),0,0],"position":[0,up(q),0]} for l,q in(("leg_fl",0),("leg_br",0),("leg_fr",180),("leg_bl",180))}}
    if lamp:
        idle["lantern"]={"rotation":[f"math.sin({t}*90)*4",0,0]}; walk["lantern"]={"rotation":[c(40).replace(f"* {am} *","* 14 *"),0,0]}
        walk["pack2"]={"rotation":[0,0,c(0).replace(f"* {am} *","* 3 *")]}; walk["pack3"]={"rotation":[0,0,c(60).replace(f"* {am} *","* 5 *")]}
    A={f"animation.{NS}.{m.name}.idle":{"loop":True,"bones":idle},f"animation.{NS}.{m.name}.walk":{"loop":True,"bones":walk}}
    if lamp: A[f"animation.{NS}.look"]={"loop":True,"bones":{"head":{"rotation":["query.target_x_rotation","query.target_y_rotation",0]}}}
    w(f'bpack/animations/{m.name}.json',{"format_version":"1.8.0","animations":A})
    print(m.name,sum(1 for b in m.B.values() if b['cubes']),'moving parts')
w('bpack/manifest.json',{"format_version":2,"header":{"name":"Pony Post","description":"Toffee the pony and Thistle the donkey","uuid":"0b9a6c1e-52f4-4c0a-8a37-3e8b7f1d6a21","version":[0,3,0],"min_engine_version":[1,21,0]},"modules":[{"type":"resources","uuid":"c47d2f90-1e6b-4b58-9d3c-7a5e20f4b812","version":[0,3,0]}]})
w('bpack/textures/textures_list.json',[f"textures/entity/{m.name}" for m in P])
shutil.copy(f'jpack/assets/{NS}/textures/item/toffee.png','jpack/pack.png'); shutil.copy('jpack/pack.png','bpack/pack_icon.png')
open('rig.txt','w').write('\n'.join(rig)+'\n')
def pack(d,out): # fixed dates, so the same model always gives the same file
    with zipfile.ZipFile(out,'w',zipfile.ZIP_DEFLATED) as z:
        for r,ds,fs in os.walk(d):
            ds.sort()
            for f in sorted(fs): i=zipfile.ZipInfo(os.path.relpath(os.path.join(r,f),d),(2026,1,1,0,0,0)); i.compress_type=zipfile.ZIP_DEFLATED; z.writestr(i,open(os.path.join(r,f),'rb').read())
pack('jpack','ponypost-java.zip'); pack('bpack','ponypost.mcpack')
print('java',os.path.getsize('ponypost-java.zip'),'bedrock',os.path.getsize('ponypost.mcpack'))
