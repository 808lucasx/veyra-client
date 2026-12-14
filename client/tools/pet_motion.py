"""Compile original Lunar pet expression tracks into Veyra's Bedrock queries."""
import re
from layer_wardrobe import waves

VAR = re.compile(r'\b[vt]\.\w+')
ASSIGN = re.compile(r'([vt]\.\w+)\s*=(?!=)(.+)', re.S)


def strings(node):
    if isinstance(node, dict):
        for item in node.values():
            yield from strings(item)
    elif isinstance(node, list):
        for item in node:
            yield from strings(item)
    elif isinstance(node, str):
        yield node


def compile_tracks(bones):
    # Gecko scripts can read constants assigned on another axis, even a later bone.
    defaults = {}
    for value in strings(bones):
        for part in value.split(';'):
            match = ASSIGN.fullmatch(part.strip())
            if match:
                defaults.setdefault(match[1], match[2])
    defaults.update({'v.is_moving_smoothed':'math.clamp(q.ground_speed,0,1)',
                     'v.is_high_speed':'q.ground_speed>10', 'v.tick_delta':'1'})
    def expression(text):
        env = defaults.copy()
        result = None
        for part in text.split(';'):
            part = part.strip()
            if not part:
                continue
            match = ASSIGN.fullmatch(part)
            if match:
                env[match[1]] = match[2]
                result = match[2]
            else:
                result = part.removeprefix('return ').strip()
        def expand(s, stack=()):
            def sub(m):
                key = m[0]
                if key.startswith('v.lvs_y_step'):
                    return 'query.vertical_speed'
                if key not in env or key in stack or len(stack)>12:
                    return key
                return '('+expand(env[key], stack+(key,))+')'
            return VAR.sub(sub, s)
        if result is None or '{' in result:
            return 0
        result = expand(result)
        result = re.sub(r'\b(?:q|query|c)\.(\w+)',r'query.\1',result)
        result = re.sub(r'query\.(is_\w+?)_smooth(?:_easeoutsine)?\([\d.]+\)',r'query.\1',result)
        result = re.sub(r'query\.(?:local_y_velocity(?:_smoothed)?|instant_y_velocity|lvs_y)\b','query.vertical_speed',result)
        result = re.sub(r'query\.(?:local_z_velocity(?:_smoothed)?|lvs_z|ground_speed_smoothed)\b','query.ground_speed',result)
        result = re.sub(r'query\.(?:local_x_velocity(?:_smoothed)?|lvs_x)\b','query.local_x_velocity_smoothed',result)
        for key,target in [('is_crouching','is_sneaking'),('is_elytra_flying','is_gliding'),
                           ('head_x_rotation','target_x_rotation'),('head_y_rotation','target_y_rotation'),
                           ('distance_moved','modified_distance_moved'),('is_moving_smoothed','is_moving'),
                           ('anim_time','life_time')]:
            result = result.replace('query.'+key,'query.'+target)
        result = waves(result.replace('query.nutcracker_anim_speed', '90'))
        result = result.replace('math.clamp(q.ground_speed,0,1)', '(math.clamp(query.ground_speed,0,6)/6)')
        result = result.replace('c.distance_moved', 'query.modified_distance_moved')
        result = re.sub(r'lunar\.sigmoid\((.+?),\s*(-?[\d.]+),\s*([\d.]+)\)',
                        r'((2*\2)/(1+math.pow(\3,-(\1)))-(\2))',result)
        return result

    def convert(node):
        if isinstance(node,dict):
            if 'vector' in node:
                return convert(node['vector'])
            return {k:convert(v) for k,v in node.items()}
        if isinstance(node,list):
            return [convert(v) for v in node]
        return expression(node) if isinstance(node,str) else node
    return convert(bones)


def repair(key, clips, base):
    tracks = base['bones']
    prefix = 'v_' if 'veyra_mount' in tracks else ''
    if key in {'2495','2496','2498','2499','2500','2501','2503','2504','9251','4285','4121','4257','7928'}:
        source = clips['idle' if key=='4257' else 'main']
        if 'animation_length' in source:
            base['animation_length'] = source['animation_length']
        for bone, channels in compile_tracks(source['bones']).items():
            if bone in ('molang','molang_controller','controller'):
                continue
            tracks[prefix+bone] = channels
    if key=='3676':
        for channels in tracks.values():
            for channel, values in channels.items():
                channels[channel] = [v.replace('query.nutcracker_anim_speed','(query.ground_speed<0.25?384:90)') if isinstance(v,str) else v for v in values]
    if not base.get('animation_length'):
        # A procedural clip with no keyframes has no native clip clock.
        def clock(node):
            if isinstance(node,dict):
                return {k:clock(v) for k,v in node.items()}
            if isinstance(node,list):
                return [clock(v) for v in node]
            if isinstance(node,str):
                return node.replace('query.anim_time','query.life_time')
            return node
        base['bones'] = clock(tracks)


def walk_cycle(config, clips, name, base):
    from smooth_wardrobe import bake, encode
    from collections import Counter
    move = next((x for x in ('walk','moving','move') if x in clips and x != name),None)
    if not move:
        return None
    original = clips[move]
    cycle = {'loop':True}
    if original.get('animation_length'):
        cycle['animation_length'] = original['animation_length']
    tracks = base['bones']
    prefix = 'v_' if 'veyra_mount' in tracks else ''
    bones = cycle['bones'] = {prefix+key:val for key,val in compile_tracks(original['bones']).items()}
    if prefix:
        bones['veyra_mount'] = tracks['veyra_mount']
    data={'format_version':'1.8.0','animations':{move:cycle}}
    curves = []
    for bone, channels in original['bones'].items():
        for channel, values in channels.items():
            if isinstance(values,dict):
                for timestamp, frame in values.items():
                    if isinstance(frame,dict) and frame.get('easing') not in (None,'linear'):
                        curves.append([move,bone,channel,timestamp,frame['easing'],frame.get('easingArgs',[])])
    bake(data,curves,Counter())
    conditions = ' '.join(s.get('plays_when','') for ctrl in config['state_machine'].get('controllers',[])
                          for s in ctrl['states'] if s.get('anim') in ('idle',move))
    threshold = re.search(r'(?:ground_speed(?:_smoothed)?|absolute_speed)\s*[><]=?\s*([\d.]+)',conditions)
    speed = float(threshold[1]) if threshold else 0.25
    return (str(speed)+'\n').encode()+encode(data)

def stage(export, audit, bundles, output):
    """Build the pet patch from the original fitted archives and the pre-patch audit."""
    import csv
    import hashlib
    import json
    import zipfile
    from smooth_wardrobe import archive, encode

    source = export / 'pets' / 'assets'
    catalog = {str(row['id']): row for row in json.loads((source.parent / 'catalog.json').read_bytes())}
    output.mkdir(exist_ok=True, parents=True)
    updates = []
    with audit.open(encoding='utf-8-sig', newline='') as stream:
        for row in csv.DictReader(stream):
            key = row['Source ID']
            if row['Category'] != 'pets' or key not in catalog:
                continue
            config = json.loads((source / catalog[key]['resource']).read_bytes())
            clips = json.loads((source / config['animation'].removeprefix('lunar:')).read_bytes())['animations']
            old = row['Bundle SHA256']
            path = bundles / (old + '.zip')
            if hashlib.sha256(path.read_bytes()).hexdigest() != old:
                raise ValueError(f'Unexpected input bundle for pet {key}')
            with zipfile.ZipFile(path) as z:
                files = {f:z.read(f) for f in z.namelist()}
            animation = json.loads(files['main.animation.json'])
            name, base = next(iter(animation['animations'].items()))
            before = encode(animation)
            if int(key) in {9449,9447,9373,9251,9183,7928,6641,6302,6299,6298,6151,4285,
                            4257,4121,4119,3676,2504,2503,2501,2500,2499,2498,2496,2495}:
                repair(key,clips,base)
            walk = walk_cycle(config, clips, name, base)
            if walk:
                files['walk.motion'] = walk
            if before == encode(animation) and not walk:
                continue
            files['main.animation.json'] = json.dumps(animation,separators=(',',':')).encode()
            payload = archive(files)
            digest = hashlib.sha256(payload).hexdigest()
            (output / (digest + '.zip')).write_bytes(payload)
            updates.append([int(key),old,digest])
    (output / 'changes.json').write_bytes(encode(dict(actions=[],updates=updates)))


if __name__ == '__main__':
    import sys
    from pathlib import Path
    if len(sys.argv) != 5:
        raise SystemExit('pet_motion.py EXPORT_ROOT AUDIT_CSV FITTED_ARCHIVES OUTPUT')
    stage(*map(Path,sys.argv[1:]))
