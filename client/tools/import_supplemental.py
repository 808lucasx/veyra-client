"""Build complete additional cosmetics from the export's verified JIT assets.
The source folder mirrors index paths. Additional IDs are separate from catalog IDs.
"""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import tempfile
from PIL import Image
import import_wardrobe as imp
from fit_attachments import match_texture, fit


def adjust(files, key):
    if key in (467224,865282,696929):
        geo=json.loads(files['model.geo.json'])
        bones=geo['minecraft:geometry'][0]['bones']
        anim=json.loads(files['main.animation.json'])
        # The constellation is a separate overhead effect. Keep only the shoulder rig here.
        anchors={b['name'] for b in bones if b['name']=='constellation'}
        for b in bones:
            if b.get('parent') in anchors:
                anchors.add(b['name'])
        bones[:]=[b for b in bones if b['name'] not in anchors]
        for clip in anim['animations'].values():
            tracks=clip['bones']
            for name in anchors:
                tracks.pop(name,None)
            tracks.get('taurus',{}).pop('position',None)
        files['main.animation.json']=imp.encode(anim)
        files['model.geo.json']=imp.encode(geo)
    offsets={940703:(-.45,-2.9,.4),401785:(-7.45,-14.95,0),361283:(-7.85,20.65,1),
             467224:(7,-9.8,2),865282:(-7.5,-10.4,0),696929:(-7.5,-10.6,0),
             430882:(0,0,2.1),859994:(0,0,.7),239244:(0,0,2.6)}
    if key in offsets:
        fit(files, [3026,0,*offsets[key]])



def generate(export, assets, out):
    transforms = imp.load(export/'_shared/models.full.json')
    paths = {r[2].removeprefix('lunar:') for r in imp.load(export/'_shared/cosmetics.full.json')}
    index = {x.split()[0]:x.split()[1] for x in (export/'_shared/jit_index.full').read_text().splitlines() if x.strip()}
    for path in assets.rglob('*'):
        if path.is_file() and hashlib.sha1(path.read_bytes()).hexdigest() != index[path.relative_to(assets).as_posix()]:
            raise ValueError(path)
    resources = []
    for path in sorted(assets.rglob('*')):
        key = path.relative_to(assets).as_posix()
        if key in paths or not path.is_file():
            continue
        if key.endswith('.gek.json'):
            config = imp.load(path)
            if not (assets/config['texture'].removeprefix('lunar:')).exists():
                print("Missing texture", key)
                continue
            category = 'pets' if '/hats/penguin_scarf/' in key else key.split('/')[3]
            title = path.name.split('.')[0]
            if path.parent.name == 'textures':
                title = path.parent.parent.name + ' (' + title + ')'
        elif key.endswith('.webp') and path.parent.name in ('cloaks','wings'):
            category = path.parent.name
            title = path.name.split('.')[0]
        elif key.endswith('.webp') and path.with_suffix('.obj').exists():
            category = 'bodywear'
            title = path.stem
        else:
            continue
        title = title.replace('newanglewings','angel_wings').replace('polar_bearr','polar_bear').replace('winterwonderlandwings','winter_wonderland_wings')
        title = title.replace('whiteblack','white_and_black').replace('blackandwhite','black_and_white').replace('lightblue','light_blue')
        title = re.sub(r'[_-]+',' ',title).title()
        resources.append((category,key,title))
    folder = out/'files'
    folder.mkdir(parents=True,exist_ok=True)
    records = []
    with tempfile.TemporaryDirectory(dir=out) as tmp:
        root = Path(tmp)
        for cat,key,title in resources:
            target = root/cat/'assets'
            if not target.exists():
                shutil.copytree(assets,target)
            path = target/key
            if cat=='cloaks' and not Path(str(path)+'.mcmeta').exists():
                with Image.open(path) as image:
                    w,h = image.size
                frame = round(w*17/22)
                if h>frame and h%frame==0:
                    Path(str(path)+'.mcmeta').write_text(json.dumps({'animation':{'height':frame,'width':w,'frametime':2}}))
            e={'resource':key,'geckolib':key.endswith('.gek.json'),'name':title}
            files,image=imp.convert(root,cat,e,transforms,assets)
            if 'model.geo.json' in files:
                geo=json.loads(files['model.geo.json'])
                match_texture(geo,files['skin.png'])
                if key=='cosmetics/wings/winterwonderlandwings.webp':
                    for bone in geo['minecraft:geometry'][0]['bones']:
                        bone['pivot'][2]-=.88
                        for c in bone['cubes']:
                            c['origin'][2]-=.88
                files['model.geo.json']=imp.encode(geo)
            # Derive stable keys independently of listing order.
            source_id=100000+int(hashlib.sha256(key.encode()).hexdigest()[:12],16)%899999
            adjust(files,source_id)
            data=imp.bundle(files)
            digest=hashlib.sha256(data).hexdigest()
            image.thumbnail((128,128))
            imp.publish(folder/(digest+'.zip'),data)
            imp.publish(folder/(digest+'.png'),imp.png(image))
            records.append([source_id,imp.SLOTS[cat],digest,title])
    if len(set(x[0] for x in records))!=len(records):
        raise ValueError('Duplicate supplemental ID')
    imp.publish(out/'index.tsv', ''.join('\t'.join(map(str,x))+'\n' for x in records).encode())
    print(len(records),'supplemental cosmetics')


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    for key in ('export','assets','out'):
        parser.add_argument(key,type=Path)
    args=parser.parse_args()
    generate(args.export,args.assets,args.out)

