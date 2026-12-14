"""Verify and install a staged wardrobe patch. Existing cosmetic IDs and slots stay intact."""
from pathlib import Path
import hashlib
import json
import os
import re
import subprocess
import sys
import zipfile

ORIGIN = "https://89.144.42.173/veyra/dist/wardrobe/"
PUBLIC = Path("/var/lib/veyra-api/dist/wardrobe")


def publish(stage):
    data = json.loads((stage / "changes.json").read_text())
    rows = []
    files = set()
    for key, prev, digest, title, author in (
        [(k, p, h, None, None) for k, p, h in data["updates"]] +
        [(k, None, h, t, a) for k, t, h, a, *_ in data["actions"]]
    ):
        if not re.fullmatch("[0-9a-f]{64}", digest):
            raise ValueError(key)
        archive = stage / (digest + ".zip")
        cover = stage / (digest + ".png")
        if archive.is_symlink() or cover.is_symlink() or archive.stat().st_size > 8 * 1024**2:
            raise ValueError(key)
        if hashlib.sha256(archive.read_bytes()).hexdigest() != digest:
            raise ValueError(key)
        with zipfile.ZipFile(archive) as z:
            names = set(z.namelist())
            if prev:
                valid = "skin.png" in names and len(names & {"model.geo.json", "model.obj"}) == 1
                valid = valid and names <= {"skin.png", "skin.png.mcmeta", "skin.sheet", "model.geo.json", "model.obj",
                                            "mesh.json", "main.animation.json", "pet.json"}
            else:
                valid = "animations/main.animation.json" in names
            if not valid or len(names) != len(z.infolist()) or z.testzip():
                raise ValueError(key)
        files.add(archive)
        thumb = None
        if cover.exists():
            png = cover.read_bytes()
            if not png.startswith(b"\x89PNG\r\n\x1a\n") or len(png) > 262144:
                raise ValueError(key)
            thumb = hashlib.sha256(png).hexdigest()
            files.add(cover)
        rows.append(dict(source_id=key, previous=prev, digest=digest, title=title,
                         credit=author, thumb=thumb))
    for f in files:
        dest = PUBLIC / f.name
        if dest.exists():
            if dest.read_bytes() != f.read_bytes():
                raise ValueError(f.name)
        else:
            f.chmod(0o644)
            os.link(f, dest)
    feed = json.dumps(rows).replace("'", "''")
    sql = f"""
BEGIN;
SET LOCAL standard_conforming_strings=on;
CREATE TABLE IF NOT EXISTS veyra_emote_import (
    source_id integer PRIMARY KEY, cosmetic_id integer UNIQUE NOT NULL REFERENCES cosmetic(id) ON DELETE CASCADE
);
LOCK TABLE veyra_emote_import, veyra_wardrobe_import IN EXCLUSIVE MODE;
CREATE TEMP TABLE feed AS SELECT *, '{ORIGIN}'||digest||'.zip' AS bundle,
    '{ORIGIN}'||digest||'.png' AS preview
FROM jsonb_to_recordset('{feed}'::jsonb) AS x(source_id int,previous text,digest text,title text,credit text,thumb text);
CREATE UNIQUE INDEX ON feed(source_id,(previous IS NULL));
INSERT INTO asset (id,url,hash,asset_kind,content_type,created_at,updated_at)
SELECT nextval('asset_id_seq'),url,h,kind,mime,now(),now() FROM (
    SELECT bundle url,digest h,'bundle'::asset_kind kind,'application/zip' mime FROM feed
    UNION SELECT preview,thumb,'image'::asset_kind,'image/png' FROM feed WHERE thumb IS NOT NULL
) s WHERE NOT EXISTS (SELECT FROM asset a WHERE a.url=s.url);
CREATE TEMP TABLE entries AS
SELECT f.*,a.id bundle_id,b.id preview_id FROM feed f
JOIN asset a ON a.url=f.bundle AND a.hash=f.digest AND a.asset_kind='bundle'
LEFT JOIN asset b ON b.url=f.preview AND b.hash=f.thumb AND b.asset_kind='image';
UPDATE cosmetic c SET asset_id=e.bundle_id,cover_asset_id=e.preview_id,updated_at=now()
FROM entries e JOIN veyra_wardrobe_import i USING(source_id)
WHERE e.previous IS NOT NULL AND i.cosmetic_id=c.id AND c.asset_id IN (SELECT id FROM asset WHERE hash=e.previous);
UPDATE cosmetic c SET asset_id=e.bundle_id,cover_asset_id=e.preview_id,updated_at=now()
FROM entries e JOIN veyra_emote_import i USING(source_id)
WHERE e.previous IS NULL AND i.cosmetic_id=c.id AND c.type='emote' AND c.name=e.title
AND c.asset_id IN (SELECT id FROM asset WHERE url='{ORIGIN}'||hash||'.zip')
AND (c.asset_id IS DISTINCT FROM e.bundle_id OR c.cover_asset_id IS DISTINCT FROM e.preview_id);
CREATE TEMP TABLE new_actions AS
SELECT e.*,nextval('cosmetic_entity_id_seq')::integer AS id FROM entries e
LEFT JOIN veyra_emote_import i USING(source_id)
WHERE e.previous IS NULL AND i.cosmetic_id IS NULL;
INSERT INTO cosmetic(id,name,type,description,asset_id,cover_asset_id,enabled,created_at,updated_at)
SELECT id,title,'emote', 'Animation by '||credit,bundle_id,preview_id,true,now(),now() FROM new_actions;
INSERT INTO veyra_emote_import SELECT source_id,id FROM new_actions;
DO $$
BEGIN
 IF (SELECT count(*) FROM entries) <> (SELECT count(*) FROM feed)
 OR EXISTS (SELECT FROM entries e
 LEFT JOIN veyra_wardrobe_import w ON e.previous IS NOT NULL AND w.source_id=e.source_id
 LEFT JOIN veyra_emote_import m ON e.previous IS NULL AND m.source_id=e.source_id
 LEFT JOIN cosmetic c ON c.id=COALESCE(w.cosmetic_id,m.cosmetic_id)
 WHERE c.enabled IS NOT TRUE OR c.asset_id IS DISTINCT FROM e.bundle_id
 OR (e.thumb IS NOT NULL AND e.preview_id IS NULL) OR c.cover_asset_id IS DISTINCT FROM e.preview_id
 OR (e.previous IS NULL AND (c.type<>'emote' OR c.name<>e.title)))
 THEN RAISE EXCEPTION 'Conflicting catalog entries'; END IF;
END $$;
SELECT count(*) AS verified, count(*) FILTER (WHERE previous IS NULL) AS actions FROM entries;
SELECT count(*) AS enabled, count(*) FILTER (WHERE type='emote') AS emotes FROM cosmetic WHERE enabled;
COMMIT;
"""
    subprocess.run(["runuser", "-u", "postgres", "--", "psql", "-Xq", "-v", "ON_ERROR_STOP=1",
                    "-d", "veyra_plus"], input=sql.encode(), check=True)


if __name__ == "__main__":
    publish(Path(sys.argv[1]))

