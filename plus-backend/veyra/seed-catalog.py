#!/usr/bin/env python3
"""Veyra: upload the mirrored PolyPlus catalogue into this backend.

Reads the catalogue written by backend/deploy/veyra-import-plus.py (groups with
variants, files already mirrored on disk) and creates each variant through the
admin upload endpoint, cover included, so nothing has to be rendered here.

    VEYRA_PLUS_ADMIN_TOKEN=... seed-catalog.py [catalog.json] [files_dir] [api]

Idempotent: variants whose asset hash the backend already holds are skipped.
Never ships the files anywhere but this server's own storage.
"""

import hashlib
import json
import os
import sys
import urllib.error
import urllib.request
import uuid

CATALOG = sys.argv[1] if len(sys.argv) > 1 else "/var/lib/veyra-api/plus/cosmetics.json"
FILES = sys.argv[2] if len(sys.argv) > 2 else "/var/lib/veyra-api/plus/files"
API = (sys.argv[3] if len(sys.argv) > 3 else "http://127.0.0.1:8796").rstrip("/")
MIRROR_PREFIX = "/veyra/plus/files/"
TOKEN = os.environ["VEYRA_PLUS_ADMIN_TOKEN"]
SEEN = os.path.join(os.path.dirname(CATALOG), "seeded-hashes.txt")


def local(url):
    if not url:
        return None
    path = url.split(MIRROR_PREFIX, 1)[-1]
    full = os.path.normpath(os.path.join(FILES, path))
    if not full.startswith(os.path.normpath(FILES) + os.sep) or not os.path.isfile(full):
        return None
    return full


def multipart(fields, files):
    boundary = uuid.uuid4().hex
    out = []
    for name, value in fields:
        out.append(f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"\r\n\r\n{value}\r\n'.encode())
    for name, path, ctype in files:
        with open(path, "rb") as fh:
            data = fh.read()
        head = (f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"; '
                f'filename="{os.path.basename(path)}"\r\nContent-Type: {ctype}\r\n\r\n').encode()
        out.append(head + data + b"\r\n")
    out.append(f"--{boundary}--\r\n".encode())
    return b"".join(out), f"multipart/form-data; boundary={boundary}"


def ctype(path):
    return {"png": "image/png", "zip": "application/zip", "json": "application/json"}.get(
        path.rsplit(".", 1)[-1].lower(), "application/octet-stream")


def main():
    groups = json.load(open(CATALOG))["cosmetics"]
    seen = set(open(SEEN).read().split()) if os.path.exists(SEEN) else set()
    made = skipped = failed = 0
    for group in groups:
        variants = group.get("variants") or [group]
        grouped = bool(group.get("grouped")) and len(variants) > 1
        for order, variant in enumerate(variants):
            asset = local(variant.get("url"))
            if not asset:
                print(f"no local file for {group['name']} / {variant.get('name')}", file=sys.stderr)
                failed += 1
                continue
            digest = hashlib.sha256(open(asset, "rb").read()).hexdigest()
            if digest in seen:
                skipped += 1
                continue
            kind = variant.get("type") or group["type"]
            fields = [("type", kind), ("name", group["name"] if grouped else (variant.get("name") or group["name"])),
                      ("enabled", "true")]
            if kind != "emote":
                fields += [("slots", s) for s in (variant.get("allowed_slots") or group.get("allowed_slots") or [])]
            if grouped:
                fields += [("group", group["name"]), ("variant_name", variant.get("name") or ""),
                           ("variant_order", str(order))]
            files = [("file", asset, ctype(asset))]
            cover = local(variant.get("cover_url"))
            if cover:
                files.append(("cover", cover, "image/png"))
            body, content_type = multipart(fields, files)
            request = urllib.request.Request(f"{API}/cosmetics/manage/create", data=body, method="POST",
                                             headers={"Content-Type": content_type, "X-Api-Token": TOKEN})
            try:
                with urllib.request.urlopen(request, timeout=300) as response:
                    response.read()
                made += 1
                seen.add(digest)
                with open(SEEN, "a") as fh:
                    fh.write(digest + "\n")
            except urllib.error.HTTPError as err:
                failed += 1
                print(f"{group['name']} / {variant.get('name')}: {err.code} {err.read()[:300]!r}", file=sys.stderr)
    print(f"created={made} skipped={skipped} failed={failed}")


if __name__ == "__main__":
    main()
