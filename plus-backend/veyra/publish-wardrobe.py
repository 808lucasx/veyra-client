#!/usr/bin/env python3
"""Verify a staged wardrobe and register it in the Veyra Plus catalog.

Run on the distribution host with a private staging directory containing
index.tsv and files/<sha256>.{zip,png}. Only stage the files named by the
index. The default is a database dry run. --publish activates the batch.
Source IDs are mapped to allocated server IDs, never used as equipment IDs.
"""
import argparse
import csv
import hashlib
import io
import os
import re
import subprocess
import zipfile
from pathlib import Path

TYPES = {slot: slot for slot in ("hat", "glasses", "boots", "backpack", "wings",
                                 "shoulder", "cape", "aura", "pet")}
TYPES.update(left_hand="glove", right_hand="glove")
ORIGIN = "https://89.144.42.173/veyra/dist/wardrobe/"
DEST = Path("/var/lib/veyra-api/dist/wardrobe")

# The separate mapping prevents collisions with other collections and keeps
# previously equipped IDs stable on re-import. Conflicting definitions abort.
SCHEMA = """
BEGIN;
SET LOCAL lock_timeout = '5s';
SELECT pg_advisory_xact_lock(hashtext('veyra_shared_wardrobe'));
CREATE TABLE IF NOT EXISTS veyra_wardrobe_import (
    source_id integer PRIMARY KEY,
    cosmetic_id integer UNIQUE NOT NULL REFERENCES cosmetic(id) ON DELETE CASCADE
);
CREATE TEMP TABLE incoming (
    source_id integer PRIMARY KEY, title text NOT NULL, kind cosmetic_type NOT NULL,
    slot body_slot NOT NULL, bundle text NOT NULL, cover text NOT NULL,
    digest text NOT NULL, cover_digest text NOT NULL
) ON COMMIT DROP;
COPY incoming FROM STDIN WITH (FORMAT csv);
"""
REGISTER = """
CREATE TEMP TABLE supplied ON COMMIT DROP AS
    SELECT DISTINCT bundle AS url, digest AS hash, 'bundle'::asset_kind AS kind,
                    'application/zip'::text AS mime FROM incoming
    UNION ALL
    SELECT DISTINCT cover, cover_digest, 'image'::asset_kind, 'image/png' FROM incoming;
CREATE UNIQUE INDEX ON supplied(url);
INSERT INTO asset (id, url, hash, asset_kind, content_type, created_at, updated_at)
SELECT nextval('asset_id_seq'), s.url, s.hash, s.kind, s.mime, now(), now()
FROM supplied s WHERE NOT EXISTS (SELECT FROM asset a WHERE a.url=s.url);
CREATE TEMP TABLE resolved ON COMMIT DROP AS
    SELECT s.url, a.id FROM supplied s JOIN asset a ON a.url=s.url
    AND a.hash=s.hash AND a.asset_kind=s.kind AND a.content_type=s.mime;
CREATE UNIQUE INDEX ON resolved(url);
CREATE TEMP TABLE batch ON COMMIT DROP AS
    SELECT i.*, b.id AS bundle_id, p.id AS cover_id,
           old.cosmetic_id AS previous_id,
           COALESCE(old.cosmetic_id, nextval('cosmetic_entity_id_seq')::integer) AS id
    FROM incoming i JOIN resolved b ON b.url=i.bundle JOIN resolved p ON p.url=i.cover
    LEFT JOIN veyra_wardrobe_import old USING (source_id);
DO $$
BEGIN
    IF (SELECT count(*) FROM batch) <> (SELECT count(*) FROM incoming)
       OR EXISTS (
           SELECT FROM batch b JOIN cosmetic c ON b.previous_id=c.id
           WHERE c.name IS DISTINCT FROM b.title OR c.type<>b.kind
              OR c.asset_id IS DISTINCT FROM b.bundle_id OR c.cover_asset_id IS DISTINCT FROM b.cover_id
              OR c.group_id IS NOT NULL OR c.enabled IS NOT TRUE
       ) THEN RAISE EXCEPTION 'Conflicting wardrobe assets or definitions'; END IF;
END $$;
INSERT INTO cosmetic (id, name, type, enabled, asset_id, cover_asset_id)
SELECT id, title, kind, true, bundle_id, cover_id FROM batch WHERE previous_id IS NULL;
INSERT INTO cosmetic_allowed_slot (cosmetic_id, slot)
SELECT id, slot FROM batch WHERE previous_id IS NULL;
INSERT INTO veyra_wardrobe_import (source_id, cosmetic_id)
SELECT source_id, id FROM batch WHERE previous_id IS NULL;
DO $$
BEGIN
    IF EXISTS (
        SELECT b.id FROM batch b LEFT JOIN cosmetic_allowed_slot a ON a.cosmetic_id=b.id
        GROUP BY b.id, b.slot HAVING count(a.slot)<>1 OR NOT bool_and(a.slot=b.slot)
    ) THEN RAISE EXCEPTION 'Wrong wardrobe slots'; END IF;
END $$;
SELECT count(*) AS verified, count(*) FILTER (WHERE previous_id IS NULL) AS added FROM batch;
"""


def verified_rows(stage, folder):
    checked = {}
    seen = set()
    for line in (stage/"index.tsv").read_text(encoding="utf-8").splitlines():
        key, slot, digest, title = line.split("\t")
        key = int(key)
        if key in seen or not 0 < key < 1000000 or not title.strip() or len(title) > 256:
            raise ValueError(f"Bad entry {key}")
        seen.add(key)
        if not re.fullmatch("[0-9a-f]{64}", digest):
            raise ValueError(f"Invalid digest for {key}")
        if digest not in checked:
            model, cover = folder/(digest+".zip"), folder/(digest+".png")
            if model.is_symlink() or cover.is_symlink():
                raise ValueError("Unexpected symbolic link")
            data = model.read_bytes()
            image = cover.read_bytes()
            if hashlib.sha256(data).hexdigest() != digest or not image.startswith(b"\x89PNG\r\n\x1a\n"):
                raise ValueError(f"Invalid file for {key}")
            if len(data) > (16 if slot == "cape" else 8)*1024**2 or len(image) > 262144:
                raise ValueError(f"Oversize file for {key}")
            with zipfile.ZipFile(io.BytesIO(data)) as archive:
                names = archive.namelist()
                allowed = {"cape.png", "cape.png.mcmeta"} if slot == "cape" else {
                    "skin.png", "skin.png.mcmeta", "skin.sheet", "main.animation.json", "model.geo.json", "model.obj", "mesh.json", "pet.json"}
                if not set(names) <= allowed or len(set(names)) != len(names):
                    raise ValueError(f"Unexpected files for {key}")
                if ("cape.png" if slot == "cape" else "skin.png") not in names:
                    raise ValueError(f"Missing texture for {key}")
                if slot != "cape" and len(set(names) & {"model.obj", "model.geo.json"}) != 1:
                    raise ValueError(f"Invalid geometry for {key}")
                if sum(x.file_size for x in archive.infolist()) > (32 if slot == "cape" else 16)*1024**2 or archive.testzip():
                    raise ValueError(f"Bad archive for {key}")
            checked[digest] = hashlib.sha256(image).hexdigest()
        yield key, title, TYPES[slot], slot, ORIGIN+digest+".zip", ORIGIN+digest+".png", digest, checked[digest]
    if not seen or len(seen) > 20000:
        raise ValueError("Unexpected collection size")
    expected = {h+ext for h in checked for ext in (".png", ".zip")}
    if {p.name for p in folder.iterdir()} != expected:
        raise ValueError("Stage must contain exactly the indexed files")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("stage", type=Path)
    parser.add_argument("--publish", action="store_true")
    parser.add_argument("--append", action="store_true", help="Add verified content to an existing wardrobe")
    args = parser.parse_args()
    folder = args.stage/"files"
    if not folder.exists():
        folder = DEST
    rows = list(verified_rows(args.stage, folder))
    stream = io.StringIO()
    csv.writer(stream, lineterminator="\n").writerows(rows)
    print(f"Checked {len(rows)} entries", flush=True)
    if args.publish and folder != DEST:
        if DEST.exists():
            if not args.append:
                raise FileExistsError(DEST)
            for path in folder.iterdir():
                target = DEST / path.name
                if target.exists():
                    if target.read_bytes() != path.read_bytes():
                        raise ValueError(f"Existing asset differs: {target}")
                    continue
                path.chmod(0o644)
                os.link(path, target)
        else:
            folder.chmod(0o755)
            os.rename(folder, DEST)
    # PostgreSQL sequences advance even on rollback. Use temporary counters in a dry run.
    reserve = "" if args.publish else """
CREATE TEMP SEQUENCE cosmetic_entity_id_seq START WITH 1500000000;
CREATE TEMP SEQUENCE asset_id_seq START WITH 1500000000;
"""
    sql = SCHEMA + stream.getvalue() + "\\.\n" + reserve + REGISTER + ("COMMIT;" if args.publish else "ROLLBACK;")
    subprocess.run(["runuser", "-u", "postgres", "--", "psql", "-Xq", "-v", "ON_ERROR_STOP=1",
                    "-d", "veyra_plus"], input=sql.encode(), check=True)


if __name__ == "__main__":
    main()
