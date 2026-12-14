"""Refresh the public Veyra wardrobe from the enabled catalog."""
from pathlib import Path
import json
import os
import re
import subprocess
import tempfile

SQL = """
SELECT json_build_array(c.id, c.type, c.name, c.variant_name, g.name,
  coalesce(a.storage_path, a.hash), coalesce(p.storage_path, case when p.url is not null then a.hash end),
  (select string_agg(s.slot::text, ',') from cosmetic_allowed_slot s where s.cosmetic_id=c.id))
FROM cosmetic c
JOIN asset a ON a.id=c.asset_id
LEFT JOIN asset p ON p.id=c.cover_asset_id
LEFT JOIN cosmetic_group g ON g.id=c.group_id
WHERE c.enabled AND coalesce(g.enabled,true) ORDER BY c.id;
"""


def catalog():
    output = subprocess.check_output(["runuser", "-u", "postgres", "--", "psql", "-XAt",
                                      "-v", "ON_ERROR_STOP=1", "-d", "veyra_plus", "-c", SQL])
    rows = []
    for line in output.decode().splitlines():
        key, kind, name, variant, group, asset, cover, slots = json.loads(line)
        for path in (asset, cover):
            if path and not re.fullmatch(r"[a-f0-9]{64}|[\w-]+/[\w.-]+\.(?:png|webp|zip)", path):
                raise ValueError(f"Unexpected asset for {key}")
        title = group if group and name in (variant, "Default") else name
        if title == "Default":
            title = "Classic " + kind.title()
        if variant and variant.lower() not in ("default", title.lower()):
            title += " · " + variant
        rows.append([key, kind, title, asset, cover if cover != asset else "", slots])
    return rows

if __name__ == "__main__":
    rows = catalog()
    if not rows or len(set(r[0] for r in rows)) != len(rows):
        raise SystemExit("Empty catalog or duplicate IDs")
    target = Path("/var/www/veyra-site/assets/cosmetics/catalog.json")
    data = json.dumps(rows, separators=(",", ":"), ensure_ascii=False).encode()
    if not target.exists() or target.read_bytes() != data:
        with tempfile.NamedTemporaryFile(dir=target.parent, delete=False) as tmp:
            tmp.write(data)
        os.chmod(tmp.name, 0o644)
        os.replace(tmp.name, target)
    print(f"{len(rows)} enabled cosmetics")

