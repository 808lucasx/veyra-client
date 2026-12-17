"""Prepare versioned attachment corrections using the native renderer calibration.
Copy attachment-fits.json into the staging folder as plans.json, then pass the folder as argv[1].
Run against the original production bundles. No catalog IDs or slots change.
"""
import json
import hashlib
import io
import zipfile
import sys
import subprocess
from pathlib import Path


def match_texture(geometry, png):
    # The renderer infers animation frames from the declared atlas dimensions.
    # Preserve every frame of high-resolution sheets by expressing UVs in texels.
    model = geometry["minecraft:geometry"][0]
    desc = model["description"]
    width = int.from_bytes(png[16:20], "big")
    height = int.from_bytes(png[20:24], "big")
    factor = width / desc["texture_width"]
    if factor == 1:
        return
    desc["texture_width"] = width
    desc["texture_height"] = round(desc["texture_height"] * factor)
    if height % desc["texture_height"]:
        raise ValueError("Invalid frame height")
    for bone in model["bones"]:
        for cube in bone.get("cubes", []):
            w,h,d = cube["size"]
            faces = cube["uv"]
            if isinstance(faces, list):
                u,v = faces
                faces = cube["uv"] = {
                    "north":{"uv":[u+d,v+d]}, "south":{"uv":[u+2*d+w,v+d]},
                    "east":{"uv":[u,v+d]}, "west":{"uv":[u+d+w,v+d]},
                    "up":{"uv":[u+d,v]}, "down":{"uv":[u+d+w,v+d],"uv_size":[w,-d]}
                }
            for side, face in faces.items():
                face.setdefault("uv_size", [d,h] if side in ("west","east") else
                                [w,d] if side in ("up","down") else [w,h])
                for field in ("uv", "uv_size"):
                    face[field] = [round(n * factor, 6) for n in face[field]]


def fit(files, plan):
    _, scale, x, y, z = plan
    offset = [x, y, z]
    geometry = json.loads(files["model.geo.json"])
    match_texture(geometry, files["skin.png"])
    if scale is None:
        files["model.geo.json"] = json.dumps(geometry, separators=(",",":")).encode()
        return
    bones = geometry["minecraft:geometry"][0]["bones"]
    animation = json.loads(files["main.animation.json"])
    # Keep articulation but discard duplicate placement/orbit tracks on the
    # specific original bundles identified by their SHA-256 in the fit table.
    key = plan[0]
    locks = {3037:"Wood", 3044:"root", 3083:"root", 3093:"Root", 3094:"Root",
             3103:"punch", 3122:"Root", 3204:"dodo", 3226:"phoenix"}
    for clip in animation["animations"].values():
        tracks = clip.setdefault("bones", {})
        if key in locks:
            node = tracks[locks[key]]
            node.pop("position", None)
            if key == 3044:
                node.pop("rotation", None)
        if not scale and 3026 <= key < 3476:
            for name in ("pet_root","player_root","pet root"):
                tracks.get(name,{}).pop("position", None)
        if 3366 <= key <= 3375:
            # All ten variants share a solar system. Keep only the selected rig.
            planet = "earth jupiter mars mercury neptune pluto saturn sun uranus venus".split()[key-3366]
            keep = {planet}
            for bone in bones:
                if bone.get("parent") in keep and not bone["name"].endswith("_orbit"):
                    keep.add(bone["name"])
            bones[:] = [b for b in bones if b["name"] in keep]
            bones[0].pop("parent", None)
            clip["bones"] = {n:v for n,v in tracks.items() if n in keep and n != planet}
            node = clip["bones"][planet+"_anim"]
            node.pop("position", None)
            if planet == "saturn":
                node.pop("rotation", None)
            if planet == "sun":
                # These cubes use explicit face UVs. Scale their physical dimensions only.
                node.pop("scale", None)
                for bone in bones:
                    for part in [bone, *bone.get("cubes",[])]:
                        for field in ("pivot","origin"):
                            if field in part:
                                part[field] = [p+(v-p)*.42 for p,v in zip([0,47,0],part[field])]
                        if "size" in part:
                            part["size"] = [s*.42 for s in part["size"]]
                offset[1] = -19
    if scale:
        # Keep motion relative to a stable player-space anchor. Names like
        # body and head on a pet must not bind to the player's own bones.
        names = {b["name"] for b in bones}
        for bone in bones:
            bone["name"] = "v_" + bone["name"]
            parent = bone.get("parent")
            bone["parent"] = "v_" + parent if parent in names else "veyra_mount"
        bones.insert(0, {"name":"veyra_mount", "pivot":[0,0,0]})
        for clip in animation["animations"].values():
            tracks = {"v_" + k: v for k,v in clip.get("bones", {}).items()}
            tracks["veyra_mount"] = {"position":offset, "scale":[scale]*3}
            clip["bones"] = tracks
    else:
        # Some rigs bypass parent animation. Move their bind pose and all
        # rotation centers together without changing atlas coordinates.
        def shift(obj, field):
            obj[field] = [round(v + d, 6) for v,d in zip(obj[field], offset)]
        for bone in bones:
            bone.setdefault("pivot",[0,0,0])
            shift(bone, "pivot")
            for cube in bone.get("cubes",[]):
                shift(cube,"origin")
                if "pivot" in cube:
                    shift(cube, "pivot")
    for path, obj in (("model.geo.json",geometry),("main.animation.json",animation)):
        files[path] = json.dumps(obj, separators=(",",":"),allow_nan=False).encode()


def stage(folder):
    public = Path("/var/lib/veyra-api/dist/wardrobe")
    plans = json.loads((folder/"plans.json").read_text())
    sql = "select cosmetic_id,source_id from veyra_wardrobe_import"
    ids = dict(line.split("|") for line in subprocess.check_output(
        ["runuser","-u","postgres","--","psql","-XAt","-d","veyra_plus","-c",sql]).decode().splitlines())
    updates = []
    preview = folder/"preview"
    preview.mkdir(exist_ok=True)
    for old, plan in plans.items():
        key = str(plan[0])
        src = (public/(old+".zip")).read_bytes()
        if hashlib.sha256(src).hexdigest() != old:
            raise ValueError(key)
        with zipfile.ZipFile(io.BytesIO(src)) as archive:
            files = {f:archive.read(f) for f in archive.namelist()}
        fit(files, plan)
        buf = io.BytesIO()
        with zipfile.ZipFile(buf,"w") as archive:
            for path, data in files.items():
                archive.writestr(zipfile.ZipInfo(path),data,compress_type=zipfile.ZIP_DEFLATED)
        data = buf.getvalue()
        new = hashlib.sha256(data).hexdigest()
        (folder/(new+".zip")).write_bytes(data)
        (folder/(new+".png")).write_bytes((public/(old+".png")).read_bytes())
        (preview/key).write_bytes(data)
        updates.append([int(ids[key]),old,new])
    (folder/"changes.json").write_text(json.dumps(dict(actions=[],updates=updates)))
    print(len(updates),file=sys.stderr)


if __name__=="__main__":
    stage(Path(sys.argv[1]))

