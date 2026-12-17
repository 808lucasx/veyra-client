"""Bake the export's GeckoLib easing into portable Bedrock keyframes.

Local: smooth_wardrobe.py export_folder supplemental_folder motion.json.gz
Host: smooth_wardrobe.py motion.json.gz staging_folder
"""
from pathlib import Path
import collections
import gzip
import hashlib
import io
import json
import math
import re
import subprocess
import sys
import zipfile
from fit_attachments import match_texture


def read(path):
    return json.loads(path.read_bytes())


def describe(export, extra, output):
    table = {}
    catalog = {row[0] for row in read(export/'_shared/cosmetics.full.json')}
    def record(key, folder, config):
        entry = read(config)
        resource = entry['animation'].removeprefix('lunar:')
        path = folder/resource
        if not path.exists():
            path = extra/resource
        if not path.exists():
            path = next(export.glob('*/assets/'+resource))
        result = []
        for clip, animation in read(path)['animations'].items():
            for bone, tracks in animation.get('bones', {}).items():
                for channel in ('position', 'rotation', 'scale'):
                    values = tracks.get(channel)
                    if not isinstance(values, dict):
                        continue
                    for timestamp, frame in values.items():
                        if not isinstance(frame, dict):
                            continue
                        easing = frame.get('easing')
                        if frame.get('lerp_mode') == 'step':
                            easing = 'step'
                        if easing and easing != 'linear':
                            result.append([clip, bone, channel, timestamp, easing, frame.get('easingArgs', [])])
        if result:
            table[key] = result

    for manifest in export.glob('*/catalog.json'):
        rows = read(manifest)
        for row in rows if isinstance(rows,list) else [rows]:
            if row['resource'].endswith('.gek.json'):
                folder = manifest.parent/'assets'
                record(row['id'], folder, folder/row['resource'])
    for config in extra.rglob('*.gek.json'):
        if (extra/read(config)['texture'].removeprefix('lunar:')).exists():
            key = config.relative_to(extra).as_posix()
            record(100000+int(hashlib.sha256(key.encode()).hexdigest()[:12],16)%899999, extra, config)
    with gzip.open(output, 'wt') as f:
        json.dump({'catalog':sorted(catalog), 'table':table}, f, separators=(',',':'))
    print(len(catalog), len(table), sum(map(len,table.values())))


def easing(name, args, t):
    kind, family = re.fullmatch(r'ease(InOut|In|Out)([A-Za-z]+)', name).groups()
    # Reflect the ease-in function to get the outbound half of the curve.
    reverse = kind == 'Out' or (kind == 'InOut' and t > .5)
    x = (1-t if reverse else t) * (2 if kind == 'InOut' else 1)
    powers = {'Quad':2,'Cubic':3,'Quart':4,'Quint':5}
    if family in powers:
        y = x**powers[family]
    elif family == 'Sine':
        y = 1-math.cos(x*math.pi/2)
        if kind == 'InOut':
            return (1-math.cos(math.pi*t))/2
    elif family == 'Circ':
        y = 1-math.sqrt(max(0,1-x*x))
    elif family == 'Expo':
        y = 2**(10*(x-1)) if x else 0
    elif family == 'Back':
        c = float(args[0]) if args else 1.70158
        if kind == 'InOut':
            c *= 1.525
        y = x*x*((c+1)*x-c)
    elif family == 'Elastic':
        period = .45 if kind == 'InOut' else .3
        y = 2**(10*(x-1))*math.cos((x-1)*2*math.pi/period) if x else 0
    elif family == 'Bounce':
        u = (1-x)*2.75
        center, offset = ((0,0) if u<1 else (1.5,.75) if u<2 else
                          (2.25,.9375) if u<2.5 else (2.625,.984375))
        y = 1-offset-(u-center)**2
    else:
        return t
    if kind == 'InOut':
        y *= .5
    return 1-y if reverse else y


def bake(animation, instructions, stats, limit=24):
    grouped = collections.defaultdict(dict)
    for clip, bone, channel, time, name, args in instructions:
        grouped[clip,bone,channel][time] = name,args
    changed = False
    for (clip,bone,channel), keys in grouped.items():
        tracks = animation['animations'].get(clip,{}).get('bones',{})
        live = tracks.get(bone,tracks.get('v_'+bone,{}))
        frames = live.get(channel)
        if not isinstance(frames,dict) or not keys.keys() <= frames.keys():
            continue
        ordered = sorted(frames,key=float)
        # Re-running the patch must never subdivide previously baked curves.
        if any(len(x.partition('.')[2])>5 for x in ordered):
            continue
        added = {}
        for a,b in zip(ordered,ordered[1:]):
            if b not in keys or frames[a]==frames[b]:
                continue
            name,args = keys[b]
            start, end = float(a),float(b)
            dt = end-start
            if dt < .0001:
                continue
            if name=='step':
                added[f'{end-.00001:.7f}'] = frames[a]
                stats['steps']+=1
                continue
            left,right = frames[a],frames[b]
            if not all(isinstance(v,list) and len(v)==3 for v in (left,right)):
                continue
            n = min(24,max(4,math.ceil(dt*30)))
            if 'Elastic' in name or 'Bounce' in name:
                n = max(16,n)
            n = min(n,limit)
            for i in range(1,n):
                blend = easing(name,args,i/n)
                vector = []
                for x,y in zip(left,right):
                    if x==y:
                        vector.append(x)
                    elif isinstance(x,(int,float)) and isinstance(y,(int,float)):
                        vector.append(round(x+(y-x)*blend,6))
                    else:
                        vector.append(f'({x})+(({y})-({x}))*({blend:.7f})')
                added[f'{start+dt*i/n:.7f}'] = vector
            stats['curves']+=1
        if added:
            changed = True
            frames.update(added)
            live[channel] = dict(sorted(frames.items(), key=lambda p:float(p[0])))
    return changed


def encode(data):
    return json.dumps(data, separators=(',',':'), allow_nan=False).encode()


def archive(files, preview=False):
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, 'w') as z:
        for path, data in files.items():
            if preview and path.endswith('.png'):
                data = data[:24]
            z.writestr(zipfile.ZipInfo(path),data,compress_type=zipfile.ZIP_DEFLATED)
    return buf.getvalue()


def stage(index, out):
    with gzip.open(index) as f:
        source = json.load(f)
    public = Path('/var/lib/veyra-api/dist/wardrobe')
    preview = out/'preview'
    preview.mkdir(parents=True,exist_ok=True)
    sql = """select i.source_id,c.id,s.slot,a.hash from veyra_wardrobe_import i
             join cosmetic c on c.id=i.cosmetic_id join cosmetic_allowed_slot s on s.cosmetic_id=c.id join asset a on a.id=c.asset_id where c.enabled"""
    db = subprocess.check_output(['runuser','-u','postgres','--','psql','-XAt','-d','veyra_plus','-c',sql])
    rows = [line.split('|') for line in db.decode().splitlines()]
    missing = set(source['catalog']) - {int(row[0]) for row in rows}
    if missing:
        raise ValueError(sorted(missing))
    print(len(source['catalog']), 'source IDs verified;',len(rows),'imports')
    stats = collections.Counter()
    updates, listing = [], []
    for key,cid,slot,old in rows:
        if slot=='cape':
            continue
        with zipfile.ZipFile(public/(old+'.zip')) as z:
            if 'model.geo.json' not in z.namelist():
                continue
            files = {path:z.read(path) for path in z.namelist()}
        changed = False
        geo = json.loads(files['model.geo.json'])
        desc = geo['minecraft:geometry'][0]['description']
        png = files['skin.png']
        width = int.from_bytes(png[16:20],'big')
        if width != desc['texture_width']:
            try:
                match_texture(geo,png)
                files['model.geo.json'] = encode(geo)
                stats['atlas']+=1
                changed = True
            except ValueError:
                stats['unaligned']+=1
        if key in source['table'] and 'main.animation.json' in files:
            animation = json.loads(files['main.animation.json'])
            for limit in (24,8,4,2):
                counts = collections.Counter()
                if not bake(animation,source['table'][key],counts,limit):
                    break
                data = encode(animation)
                if len(data) <= 250000:
                    files['main.animation.json'] = data
                    stats.update(counts)
                    stats['motion']+=1
                    changed = True
                    break
                animation = json.loads(files['main.animation.json'])
            else:
                raise ValueError(f'Animation exceeds native limit: {cid}')
        if not changed:
            continue
        data = archive(files)
        if len(data)>8*1024**2 or sum(map(len,files.values()))>16*1024**2:
            raise ValueError(cid)
        new = hashlib.sha256(data).hexdigest()
        (out/(new+'.zip')).write_bytes(data)
        (out/(new+'.png')).write_bytes((public/(old+'.png')).read_bytes())
        (preview/cid).write_bytes(archive(files, True))
        listing.append(f'{cid} {slot}')
        updates.append([int(key),old,new])
    (preview/'motion.list').write_text('\n'.join(listing)+'\n')
    (out/'changes.json').write_bytes(encode(dict(actions=[],updates=updates)))
    print(len(updates), stats)


if __name__ == '__main__':
    (describe if len(sys.argv)==4 else stage)(*map(Path,sys.argv[1:]))

