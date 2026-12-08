#!/usr/bin/env python3
"""Mirror the PolyPlus cosmetics catalog into Veyra's server data.

Polyfrost allowed Veyra (a friends-only client) to use their cosmetics. The files are kept on
the server only, never in the public repository or release downloads, and veyra-api serves them
to signed-in players only.

Downloads plus.polyfrost.org/cosmetics and every file it references (bundles, capes, covers),
checks each against its SHA-256, stores it under <data>/plus/files/ and writes
<data>/plus/cosmetics.json with URLs pointing at veyra-api. Already-present files are kept.

    veyra-import-plus.py [--data /var/lib/veyra-api] [--public https://89.144.42.173/veyra]
"""
import argparse
import hashlib
import json
import os
import sys
import tempfile
import urllib.parse
import urllib.request

SOURCE = "https://plus.polyfrost.org"
USER_AGENT = "veyra-import-plus/1"


def fetch(url, limit=64 * 1024 * 1024):
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=60) as res:
        data = res.read(limit + 1)
    if len(data) > limit:
        raise ValueError(f"{url} is over {limit} bytes")
    return data


def write_atomic(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    fd, tmp = tempfile.mkstemp(dir=os.path.dirname(path), prefix=".part-")
    with os.fdopen(fd, "wb") as f:
        f.write(data)
    os.chmod(tmp, 0o644)
    os.replace(tmp, path)


def local_path(url):
    """files/<host>/<path> for an https URL, refusing anything that escapes the folder."""
    parts = urllib.parse.urlsplit(url)
    if parts.scheme != "https" or not parts.netloc.endswith("polyfrost.org"):
        raise ValueError(f"unexpected asset host: {url}")
    rel = os.path.normpath(parts.netloc + "/" + parts.path.lstrip("/"))
    if rel.startswith("..") or os.path.isabs(rel):
        raise ValueError(f"unsafe asset path: {url}")
    return rel.replace(os.sep, "/")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--data", default="/var/lib/veyra-api")
    ap.add_argument("--public", default="https://89.144.42.173/veyra")
    args = ap.parse_args()

    root = os.path.join(args.data, "plus")
    files = os.path.join(root, "files")
    public = args.public.rstrip("/") + "/plus/files/"

    catalog = json.loads(fetch(SOURCE + "/cosmetics"))
    fetched = kept = 0
    failed = []

    def mirror(url, sha256=None):
        nonlocal fetched, kept
        rel = local_path(url)
        path = os.path.join(files, rel)
        if os.path.isfile(path):
            if sha256 is None:
                kept += 1
                return public + rel
            with open(path, "rb") as f:
                if hashlib.sha256(f.read()).hexdigest() == sha256.lower():
                    kept += 1
                    return public + rel
        data = fetch(url)
        if sha256 is not None and hashlib.sha256(data).hexdigest() != sha256.lower():
            raise ValueError(f"checksum mismatch for {url}")
        write_atomic(path, data)
        fetched += 1
        return public + rel

    def rewrite(entry):
        for key, hash_key in (("url", "hash"), ("cover_url", None)):
            url = entry.get(key)
            if not url:
                continue
            try:
                entry[key] = mirror(url, entry.get(hash_key) if hash_key else None)
            except Exception as e:  # keep going; one broken file should not stop the import
                failed.append(f"{entry.get('id')}: {e}")
                entry[key] = None
        for variant in entry.get("variants", []) or []:
            rewrite(variant)

    for group in catalog.get("cosmetics", []):
        rewrite(group)

    write_atomic(os.path.join(root, "cosmetics.json"), json.dumps(catalog, separators=(",", ":")).encode())
    print(f"groups={len(catalog.get('cosmetics', []))} fetched={fetched} kept={kept} failed={len(failed)}")
    for line in failed:
        print("  failed", line, file=sys.stderr)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
