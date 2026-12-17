"""Add the visible default controllers to already fitted wardrobe bundles.

Run locally with the export folder, motion.json.gz and layers.json.gz.
Run on the host with layers.json.gz and a fresh staging directory.
"""
import collections
import gzip
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import re
import zipfile

from smooth_wardrobe import archive, bake, encode, read


def waves(value):
    """Expand helper calls that Veyra's Bedrock engine cannot evaluate."""
    if isinstance(value, dict):
        return {key:waves(v) for key,v in value.items()}
    if isinstance(value, list):
        return [waves(v) for v in value]
    if not isinstance(value, str):
        return value
    value = re.sub(r'lunar\.lopsided_wave\(([^(),]+),\s*([-\d.]+)\)',
                   r'math.sin((\1)+math.cos(\1)*(\2))', value)
    value = re.sub(r'lunar\.linear_wave\(([^(),]+)(?:,\s*0)?\)',
                   r'(1-math.abs(math.mod(216000+(\1),360)-180)/180)',value)
    def move(m):
        fn = 'sin' if m[1]=='_sin' else 'cos'
        factor = 1 if m[1] else 20
        return (f'(math.{fn}(c.distance_moved*({m[2]})+({m[4]}))*{factor}'
                f'*math.clamp(q.ground_speed,0,1)*({m[3]}))')
    return re.sub(r'lunar\.movewave(_sin|_cos)?\(([^(),]+),([^(),]+),([^(),]+)\)',move,value)


def collect(export, motion, output):
    from import_wardrobe import bedrock_value
    with gzip.open(motion) as f:
        easing = json.load(f)['table']
    table = {}
    for manifest in export.glob('*/catalog.json'):
        if manifest.parent.name == 'companions':
            continue
        folder = manifest.parent/'assets'
        rows = read(manifest)
        for row in rows if isinstance(rows,list) else [rows]:
            if not row['resource'].endswith('.gek.json'):
                continue
            config = read(folder/row['resource'])
            controllers = config.get('state_machine',{}).get('controllers',[])
            defaults = []
            for controller in controllers:
                for state in controller['states']:
                    if str(state.get('plays_when')) in ('1','1.0'):
                        defaults.append(state['anim'])
                        break
            wings = manifest.parent.name=='wings'
            if len(set(defaults)) < 2 and not wings:
                continue
            path = folder/config['animation'].removeprefix('lunar:')
            if not path.exists():
                continue
            data = read(path)['animations']
            if wings:
                # The blade packs use a closed storage pose for their "main" clip.
                if row['id'] in (5279,5278,5272,5271):
                    defaults = [defaults[0],'moving',*defaults[2:]]
                for name,clip in data.items():
                    if name not in defaults[1:] and 'lunar.' in str(clip):
                        if not defaults:
                            defaults.append(name)
                        if name==defaults[0]:
                            defaults.append(name)
            # Keep the already fitted primary animation. Do not replay one-shot transitions.
            clips = {name:bedrock_value(waves(data[name])) for name in defaults[1:]
                     if name in data and not name.startswith('transition_') and data[name].get('bones')}
            if clips:
                bake({'animations':clips},easing.get(str(row['id']),[]),collections.Counter())
                table[row['id']] = clips
    with gzip.open(output,'wt') as f:
        json.dump(table,f,separators=(',',':'))
    print(len(table))


def resolve(value):
    if isinstance(value,dict):
        return {key:resolve(v) for key,v in value.items()}
    if isinstance(value,list):
        return [resolve(v) for v in value]
    if not isinstance(value,str):
        return value
    signals = {
        'time':'(query.life_time*180+query.modified_distance_moved*180)',
        'timing':'180', 'bpm':'120',
        'is_moving_smoothed':'math.clamp(query.modified_move_speed*2,0,1)',
        'moving_smoothed':'math.clamp(query.modified_move_speed*2,0,1)',
        'tick_delta':'1', 'heli_scale':'1',
    }
    value = re.sub(r'\bv\.(\w+)',lambda m:signals.get(m[1],m[0]),value)
    return value.rstrip().rstrip(';')


def merge(files, layers, slot, key):
    geometry = json.loads(files['model.geo.json'])
    names = {b['name'] for b in geometry['minecraft:geometry'][0]['bones']}
    prefix = 'v_' if 'veyra_mount' in names else ''
    data = json.loads(files['main.animation.json'])
    base = next(iter(data['animations'].values()))
    tracks = base.setdefault('bones',{})
    original = encode(data)
    for name,layer in layers.items():
        for bone, channels in layer['bones'].items():
            if prefix+bone not in names:
                continue
            for channel, value in channels.items():
                if channel not in ('rotation','scale','position'):
                    continue
                if slot=='shoulder' and bone in ('player_root','pet_root','pet root','root','cosmetic'):
                    continue
                target = tracks.setdefault(prefix+bone,{})
                if channel in target:
                    if slot!='wings' or name not in data['animations'] or channel!='rotation':
                        continue
                    if target[channel] != [0,0,0] and not any('math.' in str(t) and v==0 for t,v in zip(value,target[channel])):
                        continue
                target[channel] = value
                if layer.get('animation_length') and isinstance(value,dict):
                    base['animation_length'] = max(base.get('animation_length',0),layer['animation_length'])
                    base['loop'] = True
    if key=='4285' and 'veyra_mount' in tracks:
        # The hidden particle cloud used to extend below the squid's feet.
        tracks['veyra_mount']['position'][1] = 13.25
    if slot in ('shoulder','wings'):
        base['bones'] = resolve(tracks)
    payload = encode(data)
    if original==payload:
        return False
    if len(payload)>250000:
        raise ValueError('Animation too large')
    files['main.animation.json'] = payload
    return True


def stage(index, out):
    with gzip.open(index) as f:
        source = json.load(f)
    public = Path('/var/lib/veyra-api/dist/wardrobe')
    preview = out/'preview'
    preview.mkdir(parents=True,exist_ok=True)
    sql = """select i.source_id,c.id,s.slot,a.hash from veyra_wardrobe_import i
             join cosmetic c on c.id=i.cosmetic_id join cosmetic_allowed_slot s on s.cosmetic_id=c.id
             join asset a on a.id=c.asset_id where c.enabled"""
    db = subprocess.check_output(['runuser','-u','postgres','--','psql','-XAt','-d','veyra_plus','-c',sql])
    updates, listing = [], []
    for line in db.decode().splitlines():
        key,cid,slot,old = line.split('|')
        if key not in source and slot not in ('shoulder','wings'):
            continue
        with zipfile.ZipFile(public/(old+'.zip')) as z:
            files = {path:z.read(path) for path in z.namelist()}
        before = archive(files,True)
        if 'main.animation.json' not in files or not merge(files,source.get(key,{}),slot,key):
            continue
        data = archive(files)
        new = hashlib.sha256(data).hexdigest()
        (out/(new+'.zip')).write_bytes(data)
        (out/(new+'.png')).write_bytes((public/(old+'.png')).read_bytes())
        (preview/('old'+cid)).write_bytes(before)
        (preview/cid).write_bytes(archive(files,True))
        listing.extend([f'old{cid} {slot}', f'{cid} {slot}'])
        updates.append([int(key),old,new])
    (preview/'motion.list').write_text('\n'.join(listing)+'\n')
    (out/'changes.json').write_bytes(encode(dict(actions=[],updates=updates)))
    print(len(updates),'layered models')


if __name__ == '__main__':
    (collect if len(sys.argv)==4 else stage)(*map(Path,sys.argv[1:]))

