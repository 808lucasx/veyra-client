#!/usr/bin/env python3
"""Give published wardrobe items and emotes new bundles, without touching their IDs, names or slots.

Run on the distribution host with a private staging directory containing
update.tsv (source id, with an e before that of an emote, current bundle SHA-256, new bundle SHA-256, and the
SHA-256 of a new cover or nothing) and files/ with <sha256>.zip for every new
bundle and <sha256>.png for every new cover. The covers of the other items stay.

The default is a dry run that changes nothing. --publish adds the files next to
the old ones, which stay for clients that still ask for them, writes
rollback.sql into the staging directory and then switches the items over.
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

ORIGIN = "https://89.144.42.173/veyra/dist/wardrobe/"
DEST = Path("/var/lib/veyra-api/dist/wardrobe")
MIB = 1024**2
DIGEST = re.compile("[0-9a-f]{64}")
CAPE = re.compile(r"(original/)?cape\.png(\.mcmeta)?|original/shader\.txt|original/[A-Za-z0-9_]+\.png")
MODEL = re.compile(r"skin\.png(\.mcmeta)?|skin\.sheet|main\.animation\.json|model\.geo\.json|model\.obj|mesh\.json|pet\.json"
                   r"|veyra_particles/[A-Za-z0-9_]+\.png")

EMOTE = re.compile(r"animations/main\.animation\.json|manifest\.json|mesh\.json|models/props\.obj|textures/props\.png|vanilla\.prop"
                   r"|veyra_particles/[A-Za-z0-9_]+\.png")

SCHEMA = """
BEGIN;
SET LOCAL lock_timeout = '5s';
SELECT pg_advisory_xact_lock(hashtext('veyra_shared_wardrobe'));
CREATE TEMP TABLE incoming (
    source_id text PRIMARY KEY, previous text NOT NULL, digest text NOT NULL, cover text
) ON COMMIT DROP;
COPY incoming FROM STDIN WITH (FORMAT csv);
"""
RESOLVE = """
CREATE TEMP TABLE batch ON COMMIT DROP AS
    SELECT i.*, c.id, c.type::text AS kind, c.asset_id AS old_asset, c.cover_asset_id AS old_cover, a.hash AS current
    FROM incoming i JOIN (
        SELECT source_id::text, cosmetic_id FROM veyra_wardrobe_import
        UNION ALL SELECT 'e'||source_id, cosmetic_id FROM veyra_emote_import
    ) w USING (source_id)
    JOIN cosmetic c ON c.id=w.cosmetic_id JOIN asset a ON a.id=c.asset_id;
"""
CHECK = """
DO $$
BEGIN
    IF (SELECT count(*) FROM batch) <> (SELECT count(*) FROM incoming) THEN RAISE EXCEPTION 'Unknown source ids'; END IF;
    IF EXISTS (SELECT FROM batch WHERE current NOT IN (previous, digest)) THEN RAISE EXCEPTION 'An item has changed since staging'; END IF;
END $$;
"""
SWITCH = """
CREATE TEMP TABLE supplied ON COMMIT DROP AS
    SELECT DISTINCT '{origin}'||digest||'.zip' AS url, digest AS hash, 'bundle'::asset_kind AS kind, 'application/zip'::text AS mime FROM incoming
    UNION SELECT DISTINCT '{origin}'||cover||'.png', cover, 'image'::asset_kind, 'image/png' FROM incoming WHERE cover IS NOT NULL;
INSERT INTO asset (id, url, hash, asset_kind, content_type, created_at, updated_at)
SELECT nextval('asset_id_seq'), s.url, s.hash, s.kind, s.mime, now(), now()
FROM supplied s WHERE NOT EXISTS (SELECT FROM asset a WHERE a.url=s.url);
UPDATE cosmetic c SET asset_id=a.id, updated_at=now() FROM batch b JOIN asset a ON a.url='{origin}'||b.digest||'.zip' AND a.hash=b.digest WHERE c.id=b.id;
UPDATE cosmetic c SET cover_asset_id=a.id FROM batch b JOIN asset a ON a.url='{origin}'||b.cover||'.png' AND a.hash=b.cover WHERE c.id=b.id;
DO $$
BEGIN
    IF EXISTS (SELECT FROM batch b JOIN cosmetic c USING (id) JOIN asset a ON a.id=c.asset_id WHERE a.hash<>b.digest)
    THEN RAISE EXCEPTION 'Not every item was switched'; END IF;
END $$;
SELECT count(*) AS switched, count(cover) AS covers FROM batch;
""".replace("{origin}", ORIGIN)


def psql(sql):
    return subprocess.run(["runuser", "-u", "postgres", "--", "psql", "-Xq", "-v", "ON_ERROR_STOP=1", "-d", "veyra_plus"],
                          input=sql.encode(), check=True, stdout=subprocess.PIPE).stdout.decode()


def check_bundle(path, digest):
    if path.is_symlink():
        raise ValueError("Unexpected symbolic link")
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"Wrong content in {path.name}")
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        names = archive.namelist()
        cape = "cape.png" in names
        emote = "manifest.json" in names
        if len(set(names)) != len(names) or not all((CAPE if cape else EMOTE if emote else MODEL).fullmatch(n) for n in names):
            raise ValueError(f"Unexpected files in {path.name}: {names}")
        if emote and "animations/main.animation.json" not in names:
            raise ValueError(f"Incomplete emote in {path.name}")
        if not cape and not emote and ("skin.png" not in names or len(set(names) & {"model.obj", "model.geo.json"}) != 1):
            raise ValueError(f"Incomplete model in {path.name}")
        # the limits of CosmeticAssetCache
        if len(data) > (24 if cape else 16)*MIB or sum(x.file_size for x in archive.infolist()) > 32*MIB or archive.testzip():
            raise ValueError(f"Bad archive {path.name}")


def check_cover(path, digest):
    data = path.read_bytes()
    if path.is_symlink() or hashlib.sha256(data).hexdigest() != digest or not data.startswith(b"\x89PNG\r\n\x1a\n") or len(data) > 262144:
        raise ValueError(f"Bad cover {path.name}")


def link_covers():
    """The website looks for a cover under the name of its bundle."""
    rows = psql("\\pset tuples_only on\n\\pset format unaligned\n"
                "SELECT a.hash||' '||b.url FROM cosmetic c JOIN asset a ON a.id=c.asset_id JOIN asset b ON b.id=c.cover_asset_id "
                f"WHERE a.url='{ORIGIN}'||a.hash||'.zip' AND b.url LIKE '{ORIGIN}%';\n")
    count = 0
    for digest, url in (x.split() for x in rows.splitlines() if x.strip()):
        source, target = DEST/url.rsplit("/", 1)[1], DEST/(digest+".png")
        if not target.exists():
            os.link(source, target)
            count += 1
    return count


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("stage", type=Path)
    parser.add_argument("--publish", action="store_true")
    args = parser.parse_args()
    folder = args.stage/"files"
    rows, expected = [], set()
    for line in (args.stage/"update.tsv").read_text(encoding="utf-8").splitlines():
        source, previous, digest, cover = (line + "\t"*(3 - line.count("\t"))).split("\t")
        if not re.fullmatch("e?[1-9][0-9]{0,5}", source) or not all(DIGEST.fullmatch(x) for x in (previous, digest, cover or digest)) or previous == digest:
            raise ValueError(f"Bad line for {source}")
        for name, check in ((digest+".zip", check_bundle), (cover and cover+".png", check_cover)):
            if name and name not in expected:
                check(folder/name, name[:64])
                expected.add(name)
        rows.append((source, previous, digest, cover))
    if {p.name for p in folder.iterdir()} != expected:
        raise ValueError("Stage must contain exactly the files update.tsv names")
    stream = io.StringIO()
    csv.writer(stream, lineterminator="\n").writerows(rows)
    start = SCHEMA + stream.getvalue() + "\\.\n" + RESOLVE + CHECK
    print(f"Checked {len(rows)} items and {len(expected)} files", flush=True)
    if not args.publish:
        # sequences advance even on rollback, so a dry run counts on its own
        print(psql(start + "CREATE TEMP SEQUENCE asset_id_seq START WITH 1500000000;\n" + SWITCH + "ROLLBACK;"))
        return
    rollback = args.stage/"rollback.sql"
    if rollback.exists():
        raise FileExistsError(f"{rollback} is from an earlier run. Move it away first")
    undo = psql(start + "\\pset tuples_only on\n\\pset format unaligned\n"
                "SELECT format('UPDATE cosmetic SET asset_id=%s, cover_asset_id=%L WHERE id=%s;', old_asset, old_cover, id) FROM batch;\nROLLBACK;")
    rollback.write_text("BEGIN;\n" + "\n".join(x for x in undo.splitlines() if x.startswith("UPDATE ")) + "\nCOMMIT;\n")
    for name in sorted(expected):
        target = DEST/name
        if target.exists():
            if target.read_bytes() != (folder/name).read_bytes():
                raise ValueError(f"Existing asset differs: {target}")
            continue
        (folder/name).chmod(0o644)
        os.link(folder/name, target)
    print(psql(start + SWITCH + "COMMIT;"))
    print("Covers linked:", link_covers())
    print(f"To go back: runuser -u postgres -- psql -d veyra_plus < {rollback}")


if __name__ == "__main__":
    main()
