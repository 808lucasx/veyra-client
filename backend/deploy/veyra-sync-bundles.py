#!/usr/bin/env python3
"""Install the newest published Veyra client mod release as launcher bundles.

Runs from veyra-sync-bundles.timer. Picks the newest published, non-prerelease GitHub
release tagged client-v*, verifies veyra-bundles.zip against its .sha256 and swaps it into
<data>/dist/launcher, which the API serves ahead of the shipped static files. Older mod jars
are kept so launchers holding a previous metadata.json can still finish their download.
"""

import hashlib
import io
import json
import os
import shutil
import sys
import urllib.request
import zipfile
from pathlib import Path

REPO = os.environ.get("VEYRA_RELEASE_REPO", "808lucasx/veyra-client")
DIST = Path(os.environ.get("VEYRA_DATA_DIR", "/var/lib/veyra-api")) / "dist"
STATE = DIST / ".client-release"
MAX_ZIP = 64 * 1024 * 1024


def get(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "veyra-sync-bundles", "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(req, timeout=60) as resp:
        data = resp.read(MAX_ZIP + 1)
    if len(data) > MAX_ZIP:
        raise ValueError(f"{url} is larger than {MAX_ZIP} bytes")
    return data


def newest_client_release() -> dict | None:
    releases = json.loads(get(f"https://api.github.com/repos/{REPO}/releases?per_page=50"))
    for release in releases:  # newest first
        if release["tag_name"].startswith("client-v") and not release["draft"] and not release["prerelease"]:
            return release
    return None


def safe_members(archive: zipfile.ZipFile) -> list[zipfile.ZipInfo]:
    members = []
    for info in archive.infolist():
        path = Path(info.filename)
        if path.is_absolute() or ".." in path.parts or path.parts[0] != "launcher":
            raise ValueError(f"unexpected archive entry {info.filename!r}")
        members.append(info)
    return members


def main() -> int:
    release = newest_client_release()
    if release is None:
        print("no published client release yet")
        return 0
    tag = release["tag_name"]
    if STATE.exists() and STATE.read_text().strip() == tag:
        return 0

    assets = {a["name"]: a["browser_download_url"] for a in release["assets"]}
    if "veyra-bundles.zip" not in assets or "veyra-bundles.zip.sha256" not in assets:
        print(f"{tag} has no veyra-bundles.zip(.sha256); skipping", file=sys.stderr)
        return 1
    data = get(assets["veyra-bundles.zip"])
    expected = get(assets["veyra-bundles.zip.sha256"]).decode().split()[0].lower()
    if hashlib.sha256(data).hexdigest() != expected:
        print(f"{tag}: veyra-bundles.zip checksum mismatch", file=sys.stderr)
        return 1

    staging = DIST / ".staging"
    shutil.rmtree(staging, ignore_errors=True)
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        archive.extractall(staging, members=safe_members(archive))
    new = staging / "launcher"
    for channel in ("stable", "nightly"):
        json.loads((new / "bundles" / channel / "metadata.json").read_text())  # must parse

    current = DIST / "launcher"
    if (current / "mods").is_dir():
        for jar in (current / "mods").iterdir():
            target = new / "mods" / jar.name
            if not target.exists():
                shutil.copy2(jar, target)

    DIST.mkdir(parents=True, exist_ok=True)
    old = DIST / ".previous"
    shutil.rmtree(old, ignore_errors=True)
    if current.exists():
        current.rename(old)
    new.rename(current)
    shutil.rmtree(old, ignore_errors=True)
    shutil.rmtree(staging, ignore_errors=True)
    STATE.write_text(tag + "\n")
    print(f"installed client bundles from {tag}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
