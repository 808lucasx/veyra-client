"""Apply verified frame timing and dragon clips without replacing fitted geometry.
Run with the private staging folder containing patch.json, then use publish-actions.py.
"""
from pathlib import Path
import hashlib
import io
import json
import subprocess
import sys
import zipfile


def stage(out):
    public = Path('/var/lib/veyra-api/dist/wardrobe')
    patch = json.loads((out/'patch.json').read_bytes())
    db = subprocess.check_output(['runuser','-u','postgres','--','psql','-XAt','-d','veyra_plus','-c',
        'select i.source_id,a.hash from veyra_wardrobe_import i join cosmetic c on c.id=i.cosmetic_id '
        'join asset a on a.id=c.asset_id where c.enabled'])
    catalog = dict(line.split('|') for line in db.decode().splitlines())
    updates = []
    for key, additions in patch.items():
        old = catalog[key]
        payload = (public/(old+'.zip')).read_bytes()
        if hashlib.sha256(payload).hexdigest()!=old:
            raise ValueError(key)
        with zipfile.ZipFile(io.BytesIO(payload)) as z:
            files = {path:z.read(path) for path in z.namelist()}
        changed = False
        for path, obj in additions.items():
            if path=='skin.png.mcmeta':
                a = obj['animation']
                png = files.get('skin.sheet',files['skin.png'])
                size = [int.from_bytes(png[p:p+4],'big') for p in (16,20)]
                frame = [a['width'],a['height']]
                if 'mesh.json' in files:
                    declared = json.loads(files['mesh.json'])['texture_size']
                else:
                    desc = json.loads(files['model.geo.json'])['minecraft:geometry'][0]['description']
                    declared = [desc['texture_width'],desc['texture_height']]
                if frame!=declared or size[0]!=frame[0] or size[1]%frame[1] or a.get('frametime',1)<1:
                    raise ValueError(key)
            elif path!='main.animation.json' or key not in ('6323','5604'):
                raise ValueError(path)
            if path in files and json.loads(files[path])==obj:
                continue
            if path=='main.animation.json' and set(json.loads(files[path])['animations'])!={'empty'}:
                raise ValueError('Unexpected dragon animation')
            files[path] = json.dumps(obj,separators=(',',':'),allow_nan=False).encode()
            changed = True
        if key=='9523' and 'skin.sheet' not in files:
            base = (out/'skin.png').read_bytes()
            if base[16:24]!=bytes.fromhex('0000010000000100'):
                raise ValueError('Invalid pet base frame')
            files['skin.sheet'] = files['skin.png']
            files['skin.png'] = base
            changed = True
        if not changed:
            continue
        buf = io.BytesIO()
        with zipfile.ZipFile(buf,'w') as archive:
            for path,data in files.items():
                archive.writestr(zipfile.ZipInfo(path),data,compress_type=zipfile.ZIP_DEFLATED)
        data = buf.getvalue()
        new = hashlib.sha256(data).hexdigest()
        (out/(new+'.zip')).write_bytes(data)
        (out/(new+'.png')).write_bytes((public/(old+'.png')).read_bytes())
        updates.append([int(key),old,new])
    (out/'changes.json').write_text(json.dumps(dict(actions=[],updates=updates)))
    print(len(updates),'verified updates')


if __name__=='__main__':
    stage(Path(sys.argv[1]))

