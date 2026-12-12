#!/usr/bin/env python3
"""Keep the launcher's data and mod bundles in step with OneClient, as Veyra.

Runs from veyra-sync-bundles.timer and rebuilds <data>/dist/launcher, which veyra-api serves
at /dist/launcher ahead of the shipped static files:

1. Client mod jars: the newest published GitHub release tagged client-v* carries
   veyra-bundles.zip (launcher/mods/*.jar). Older jars are kept so launchers holding a previous
   metadata.json can still finish their download.
2. Launcher data: every public file OneClient's launcher reads (version list and art, bad-mod
   lists, disable warnings, mod priority, servers, tos, improvements) is mirrored from
   data-v2.polyfrost.org/oneclient, with "/oneclient/" paths and OneClient naming rewritten.
3. Mod bundles: OneClient's generated .mrpack bundles (HUD, Performance, QoL, Utility, SkyBlock,
   per Minecraft version) are mirrored with the same mods, downloaded by the launcher from
   Modrinth's CDN as before. The PolyPlus entry is replaced by the Veyra client jar of that
   Minecraft version (Veyra is a renamed PolyPlus fork and provides its mod id).

Nothing is swapped in unless every step succeeds.
"""

import hashlib
import io
import json
import os
import re
import shutil
import sys
import urllib.parse
import urllib.request
import zipfile
from pathlib import Path

REPO = os.environ.get("VEYRA_RELEASE_REPO", "808lucasx/veyra-client")
UPSTREAM = os.environ.get("VEYRA_UPSTREAM_DATA", "https://data-v2.polyfrost.org")
UPSTREAM_TREE = "https://api.github.com/repos/Polyfrost/DataStorageV2/git/trees/main?recursive=1"
PUBLIC = os.environ.get("VEYRA_PUBLIC_URL", "https://89.144.42.173/veyra").rstrip("/")
DATA = Path(os.environ.get("VEYRA_DATA_DIR", "/var/lib/veyra-api"))
DIST = DATA / "dist"
LOCAL_JARS = Path(os.environ.get("VEYRA_LOCAL_JARS", "/var/lib/veyra-api/jars"))
MIN_CLIENT = (1, 0, 0)  # 0.x was the pre-OneClient custom mod; never ship it again
MAX = 1024 * 1024 * 1024
TEXT = (".json", ".md", ".txt")
UPSTREAM_MOD_ID = "Iw9mZi4a"  # PolyPlus on Modrinth
# Polyfrost's legal documents never apply to Veyra; static/launcher/tos.json is Veyra's.
VEYRA_OWNED = {"tos.json"}


def get(url: str, accept: str = "*/*") -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "veyra-sync-bundles", "Accept": accept})
    with urllib.request.urlopen(req, timeout=120) as resp:
        data = resp.read(MAX + 1)
    if len(data) > MAX:
        raise ValueError(f"{url} is larger than {MAX} bytes")
    return data


def rebrand(text: str) -> str:
    text = text.replace("/oneclient/", "/launcher/").replace("oneclient/generated/", "launcher/generated/")
    text = re.sub(r"\bOneClient\b", "Veyra", text)
    text = re.sub(r"\bPolyPlus\b|\bPoly\+", "Veyra", text)
    return text


def write(path: Path, data: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


# ---- 1. client jars -----------------------------------------------------------------------------

def client_jars(new: Path) -> None:
    mods = new / "mods"
    mods.mkdir(parents=True, exist_ok=True)
    for source in (LOCAL_JARS,):
        if source.is_dir():
            for jar in source.glob("*.jar"):
                shutil.copy2(jar, mods / jar.name)

    releases = json.loads(get(f"https://api.github.com/repos/{REPO}/releases?per_page=50", "application/vnd.github+json"))
    release = next((r for r in releases if r["tag_name"].startswith("client-v") and not r["draft"] and not r["prerelease"]), None)
    if release is None:
        print("no published client release; using the deployed jars")
        return
    assets = {a["name"]: a["browser_download_url"] for a in release["assets"]}
    if "veyra-bundles.zip" not in assets or "veyra-bundles.zip.sha256" not in assets:
        raise ValueError(f"{release['tag_name']} has no veyra-bundles.zip(.sha256)")
    data = get(assets["veyra-bundles.zip"])
    expected = get(assets["veyra-bundles.zip.sha256"]).decode().split()[0].lower()
    if hashlib.sha256(data).hexdigest() != expected:
        raise ValueError(f"{release['tag_name']}: veyra-bundles.zip checksum mismatch")
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for info in archive.infolist():
            path = Path(info.filename)
            if path.is_absolute() or ".." in path.parts:
                raise ValueError(f"unexpected archive entry {info.filename!r}")
            if len(path.parts) == 3 and path.parts[:2] == ("launcher", "mods") and path.suffix == ".jar":
                write(mods / path.name, archive.read(info))
    print(f"client jars from {release['tag_name']}")
    for jar in mods.glob("*.jar"):
        if not is_current(jar):
            jar.unlink()


def is_current(jar: Path) -> bool:
    version = jar.name[len("veyra-"):].split("+")[0]
    parts = tuple(int(x) if x.isdigit() else 0 for x in re.split(r"[.-]", version)[:3])
    return jar.name.startswith("veyra-") and parts >= MIN_CLIENT


def jar_for(mods: Path, mc: str) -> Path | None:
    """Newest veyra-<version>+<mc>.jar for this Minecraft version (26.1.2 falls back to 26.1)."""
    def version_key(p: Path):
        v = p.name[len("veyra-"):].split("+")[0]
        return [int(x) if x.isdigit() else 0 for x in re.split(r"[.-]", v)]
    candidates, parts = [mc], mc.split(".")
    while len(parts) > 2:
        parts = parts[:-1]
        candidates.append(".".join(parts))
    for want in candidates:
        jars = sorted(mods.glob(f"veyra-*+{want}.jar"), key=version_key)
        if jars:
            return jars[-1]
    return None


# ---- 2. launcher data ---------------------------------------------------------------------------

def mirror_data(new: Path) -> None:
    tree = json.loads(get(UPSTREAM_TREE, "application/vnd.github+json"))
    if tree.get("truncated"):
        raise ValueError("upstream tree listing is truncated")
    count = 0
    for entry in tree["tree"]:
        path = entry["path"]
        if entry["type"] != "blob" or not path.startswith("data/oneclient/"):
            continue
        rel = path[len("data/oneclient/"):]
        if any(part.startswith(".") for part in rel.split("/")) or rel.startswith("bundles/metadata"):
            continue
        if rel in VEYRA_OWNED:
            continue  # Veyra's own copy in static/ is served instead
        data = get(f"{UPSTREAM}/oneclient/{urllib.parse.quote(rel)}")
        if rel.endswith(TEXT):
            data = rebrand(data.decode("utf-8")).encode("utf-8")
        if rel == "funfacts.txt":
            data = b"".join(line for line in data.splitlines(keepends=True) if b"polyfrost" not in line.lower())
        write(new / rel, data)
        count += 1
    print(f"mirrored {count} launcher data files")


# ---- 3. bundles ---------------------------------------------------------------------------------

def rebuild_pack(raw: bytes, mods: Path) -> tuple[bytes, str]:
    src = zipfile.ZipFile(io.BytesIO(raw))
    index = json.loads(src.read("modrinth.index.json"))
    mc = index.get("dependencies", {}).get("minecraft", "")
    for key in ("name", "summary", "updateUrl"):
        if isinstance(index.get(key), str):
            index[key] = rebrand(index[key])
    jar = jar_for(mods, mc)
    files, outcome = [], "none"
    for f in index.get("files", []):
        is_plus = f.get("id") == UPSTREAM_MOD_ID or re.match(r"mods/polyplus-[^/]*\.jar$", f.get("path", ""))
        if not is_plus:
            files.append(f)
            continue
        if jar is None:
            outcome = "dropped"
            continue
        data = jar.read_bytes()
        files.append({
            **f,
            "path": f"mods/{jar.name}",
            "hashes": {"sha1": hashlib.sha1(data).hexdigest(), "sha512": hashlib.sha512(data).hexdigest()},
            "id": "veyra",
            "downloads": [f"{PUBLIC}/dist/launcher/mods/{urllib.parse.quote(jar.name)}"],
            "fileSize": len(data),
        })
        outcome = "veyra"
    index["files"] = files
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as dst:
        for info in sorted(src.infolist(), key=lambda i: i.filename):
            body = json.dumps(index, indent=4).encode() if info.filename == "modrinth.index.json" else src.read(info)
            zi = zipfile.ZipInfo(info.filename, date_time=(1980, 1, 1, 0, 0, 0))
            zi.external_attr = info.external_attr
            zi.compress_type = zipfile.ZIP_DEFLATED
            dst.writestr(zi, body)
    return out.getvalue(), outcome


def mirror_bundles(new: Path) -> None:
    mods = new / "mods"
    for channel in ("stable", "nightly"):
        meta = json.loads(get(f"{UPSTREAM}/oneclient/bundles/{channel}/metadata.json"))
        built = 0
        for loaders in meta.get("versions", {}).values():
            for entries in loaders.values():
                for entry in entries:
                    path = entry["path"]
                    if not path.startswith("/oneclient/bundles/") or ".." in path:
                        raise ValueError(f"unexpected bundle path {path}")
                    raw = get(UPSTREAM + urllib.parse.quote(path))
                    if hashlib.sha1(raw).hexdigest() != entry.get("sha1", "").lower():
                        raise ValueError(f"checksum mismatch for {path}")
                    data, outcome = rebuild_pack(raw, mods)
                    if outcome == "dropped":
                        print(f"  no Veyra jar for {path}; PolyPlus entry removed", file=sys.stderr)
                    rel = path[len("/oneclient/"):]
                    write(new / rel, data)
                    entry["path"] = "/launcher/" + rel
                    entry["sha1"] = hashlib.sha1(data).hexdigest()
                    built += 1
        text = json.dumps(meta, indent=4).encode()
        write(new / "bundles" / channel / "metadata.json", text)
        if channel == "stable":
            write(new / "bundles" / "metadata.json", text)
        print(f"{channel}: {built} bundles")


def main() -> int:
    staging = DIST / ".staging"
    shutil.rmtree(staging, ignore_errors=True)
    new = staging / "launcher"
    try:
        client_jars(new)
        mirror_data(new)
        mirror_bundles(new)
    except Exception as e:
        print(f"sync failed, keeping the current files: {e}", file=sys.stderr)
        shutil.rmtree(staging, ignore_errors=True)
        return 1

    DIST.mkdir(parents=True, exist_ok=True)
    current, old = DIST / "launcher", DIST / ".previous"
    shutil.rmtree(old, ignore_errors=True)
    if current.exists():
        current.rename(old)
    new.rename(current)
    shutil.rmtree(old, ignore_errors=True)
    shutil.rmtree(staging, ignore_errors=True)
    print("launcher data updated")
    return 0


if __name__ == "__main__":
    sys.exit(main())
