"""Compile original animation programs for the deployed Veyra wardrobe.
Usage: python compile_lunar.py EXPORT LIVE_GEOMETRY.json.gz OUTPUT [EXTRA_ASSETS]
LIVE_GEOMETRY maps source ID to [cosmetic ID, slot, hash, geometry, animation, files].
"""
import gzip
import json
import hashlib
import sys
import collections
from pathlib import Path


def read(path):
    return json.loads(path.read_bytes())


def dragon_wings():
    """WingModel.render(.13, .0625) converted from ModelRenderer to Bedrock pixel coordinates."""
    import math
    scale = .13
    wings = [dict(name='base',pivot=[0,24,0],rotation=[-15,0,0])]
    tracks = {}
    for side,label in [(1,'left'),(-1,'right')]:
        for tip in (False,True):
            name=label+('Tip' if tip else 'Wing')
            x=side*(68 if tip else 12)*scale
            y=24-13*scale
            z=6*scale
            pivot=[x,y,z]
            width=56*scale
            edge=x if side>0 else x-width
            radius=(2 if tip else 4)*scale
            v=144 if tip else 88
            uv={face:dict(uv=[56 if side>0 else 0,v],uv_size=[-56*side,56]) for face in ('up','down')}
            cubes=[dict(origin=[edge,y-radius,z-radius],size=[width,radius*2,radius*2],uv=[112,136 if tip else 88]),
                   dict(origin=[edge,y,z+2*scale],size=[width,0,width],uv=uv)]
            wings.append(dict(name=name,parent=label+'Wing' if tip else 'base',pivot=pivot,cubes=cubes))
            # Mirrored second wing, with the original 2-radian tip phase lag.
            angle=side*180/math.pi
            tracks[name]=dict(rotation=[0,0,f'{angle}*(math.sin(query.life_time*180+114.591559)+0.5)*0.75'] if tip else
                              ['(0.125+math.cos(query.life_time*180)*0.2)*57.29578',angle*.75,
                               f'{angle}*(math.sin(query.life_time*180)+0.125)*0.8'])
    desc=dict(identifier='geometry.lunar_wings',texture_width=256,texture_height=256)
    geometry={'format_version':'1.12.0','minecraft:geometry':[dict(description=desc,bones=wings)]}
    return dict(geometry=geometry,controllers=[[dict(anim='main')]],animations=dict(main=dict(loop=True,bones=tracks)))


def compile_programs(src, live, dest, extra=None):
    dest.mkdir(exist_ok=True, parents=True)
    data = json.load(gzip.open(live))
    index = {}
    for catalog in src.glob('*/catalog.json'):
        rows = read(catalog)
        root = catalog.parent/'assets'
        for row in rows if isinstance(rows,list) else [rows]:
            if row['resource'].endswith('.gek.json'):
                index[str(row['id'])] = root, root/row['resource']
    if extra:
        for path in extra.rglob('*.gek.json'):
            key = path.relative_to(extra).as_posix()
            index[str(100000+int(hashlib.sha256(key.encode()).hexdigest()[:12],16)%899999)] = extra,path
    programs = {}
    stats = collections.Counter()
    for key,(cid,slot,digest,geo,old,files) in data.items():
        if slot=='pet':
            continue
        if key not in index:
            if slot=='wings' and {'v_leftWing','leftWing'}.intersection(next(iter(old['animations'].values()))['bones']):
                programs[digest]=gzip.compress(json.dumps(dragon_wings(),separators=(',',':')).encode(),mtime=0)
                stats['legacy wings']+=1
            else:
                stats['other '+slot]+=1
            continue
        root,path = index[key]
        config = read(path)
        location = config['animation'].removeprefix('lunar:')
        animation = read(root/location if (root/location).exists() else extra/location)
        sm = config.get('state_machine',{})
        controllers = [c.get('states',[]) for c in sm.get('controllers',[])]
        if not controllers and 'anim' in sm:
            controllers = [[dict(anim=sm['anim'])]]
        if not controllers and 'default_anim' in config:
            controllers = [[dict(anim=k,plays_when=v) for k,v in config['default_anim'].items()]]
        if not controllers or not animation.get('animations'):
            stats['no controller '+slot]+=1
            continue
        bones = {b['name'] for b in geo['minecraft:geometry'][0]['bones']}
        prefix = 'v_' if 'veyra_mount' in bones else ''
        base = next(iter(old.get('animations',{}).values()),{}).get('bones',{})
        mount = base.get('veyra_mount')
        for clip in animation['animations'].values():
            tracks = {}
            for name,channels in clip.get('bones',{}).items():
                if prefix+name not in bones:
                    continue
                # Preserve the calibrated body attachment and orbit exclusions.
                if slot=='shoulder':
                    locks = {3037:'Wood',3044:'root',3083:'root',3093:'Root',3094:'Root',
                             3103:'punch',3122:'Root',3204:'dodo',3226:'phoenix'}
                    if name==locks.get(cid) or (name in ('pet_root','player_root','pet root') and
                            'position' not in base.get(prefix+name,{})):
                        channels.pop('position',None)
                    if cid==3044 and name=='root':
                        channels.pop('rotation',None)
                    if 3366<=cid<=3375 and name.endswith('_anim'):
                        channels.pop('position',None)
                        if name=='saturn_anim':
                            channels.pop('rotation',None)
                    if key in ('6323','5604') and name=='center_of_gravity' and clip is animation['animations'].get('main_flying'):
                        channels['position']['vector'][0]-=1.25
                tracks[prefix+name]=channels
            clip['bones']=tracks
        used = {s.get('anim') for controller in controllers for s in controller}
        if not any(any(t for t in clip.get('bones',{}).values())
                   for name,clip in animation['animations'].items() if name in used):
            stats['static']+=1
            continue
        obj=dict(controllers=controllers,animations=animation['animations'],mount=mount)
        raw=json.dumps(obj,ensure_ascii=False,separators=(',',':'),allow_nan=False).encode()
        programs[digest]=gzip.compress(raw,compresslevel=5,mtime=0)
        stats[slot]+=1
    with (dest/'controllers.bin').open('wb') as out:
        for key,payload in sorted(programs.items()):
            out.write(bytes.fromhex(key))
            out.write(len(payload).to_bytes(4,'big'))
            out.write(payload)
    for name in ('constants.molang','functions.molang'):
        (dest/name).write_bytes((src/'_shared/molang'/name).read_bytes())
    print(len(programs),stats)


if __name__=='__main__':
    compile_programs(*map(Path,sys.argv[1:]))
