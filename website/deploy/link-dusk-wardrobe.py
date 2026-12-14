"""Add the wardrobe link to the deployed Dusk home page, preserving its other content."""
from pathlib import Path
import shutil
import datetime

site = Path('/var/www/veyra-site')
index = site/'index.html'
js = site/'assets/dusk/main.js'
html = index.read_text()
script = js.read_text()
if '/assets/cosmetics/' in html:
    raise SystemExit('Cosmetics link already present')
anchor = '<a href="#mods">Mods</a>'
find = "find(a=>$(a.hash).getBoundingClientRect()"
if any(html.count(token) != 1 for token in (anchor, '/assets/dusk/main.js', 'Every slot is free.</p>')) or script.count(find) != 1:
    raise SystemExit("Unexpected Dusk homepage version")
backup = Path('/var/backups') / ('veyra-site-' + datetime.datetime.now().strftime('%Y%m%d%H%M%S'))
backup.mkdir(mode=0o700)
for file in (index, js):
    shutil.copy2(file, backup/file.name)
html = html.replace(anchor, anchor+'<a href="/assets/cosmetics/">Cosmetics</a>')
html = html.replace('Every slot is free.</p>', 'Every slot is free.</p><a class="inline" href="/assets/cosmetics/">Try on cosmetics →</a>')
html = html.replace('/assets/dusk/main.js', '/assets/dusk/main.js?v=wardrobe')
script = script.replace(find,"find(a=>a.hash && $(a.hash)?.getBoundingClientRect()")
script = script.replace("if(location.hash==='#cosmetics'){select(2);$('#features').scrollIntoView()}",
                        "if(location.hash==='#cosmetics') location.replace('/assets/cosmetics/');")
for file, data in ((js, script), (index, html)):
    temp = file.with_suffix(file.suffix+'.new')
    temp.write_text(data)
    temp.chmod(0o644)
    temp.replace(file)
print('Saved original files in',backup)

