"""Build a private, content-addressed wardrobe from an exported cosmetics directory.
Usage: python import_wardrobe.py <directory> [--out directory]   (requires Pillow)
"""
import argparse
import concurrent.futures
import hashlib
import io
import json
import math
import os
import re
from pathlib import Path
import tempfile
import zipfile
import time

from PIL import Image

SLOTS = dict(cloaks="cape", companions="pet", pets="shoulder", wings="wings",
             suits="backpack", belts="backpack", shoes="boots", hats="hat",
             backpacks="backpack", bandanas="glasses", auras="aura", shields="left_hand",
             bodywear="backpack", glasses="glasses", neckwear="backpack",
             items_shovel="right_hand", items_sword="right_hand", items_hand="right_hand",
             wristwear="right_hand", masks="glasses")
PARTS = dict(bipedHead="head", bipedBody="body", bipedRightArm="rightArm",
             bipedLeftArm="leftArm", bipedLeftLeg="leftLeg", bipedRightLeg="rightLeg")
LIMIT = 4_000_000


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


def encode(value):
    return json.dumps(value, separators=(",", ":"), allow_nan=False).encode()


def png(image):
    buf = io.BytesIO()
    image.save(buf, format="PNG", compress_level=3)
    return buf.getvalue()


def resource(root, key):
    path = (root / key.removeprefix("lunar:")).resolve()
    if not path.is_relative_to(root):
        raise ValueError("Invalid resource path")
    return path


def texture(path, files, cape=False, legacy_wings=False):
    meta = Path(str(path) + ".mcmeta")
    anim = load(meta).get("animation", {}) if meta.exists() else {}
    with Image.open(path) as source:
        w, height = source.size
        h = anim.get("height", min(height, w) if anim else height)
        if height % h:
            # Some exports describe square frames even on cropped cape sheets.
            guess = round(w * 17 / 22) if cape else w
            n = max(1, round(height / guess))
            h = height // n if height % n == 0 else h
            if height % h and abs(height - n * h) <= 2 * n:
                # A few exports have stray scanlines after the last complete frame.
                pass
            elif height % h:
                raise ValueError(f"Bad frame size {w}x{h} on {height}")
        count = height // h
        image = source.convert("RGBA")
    if cape:
        full = abs(w / h - 2) < .01
        # The source contains the 22x17 occupied part of Minecraft's 64x32 atlas.
        scale = max(1, min(round(w / (64 if full else 22)), 16, int(math.sqrt(LIMIT / count / 2048))))
        tw, th = scale * 64, scale * 32
        cw, ch = (tw, th) if full else (scale * 22, scale * 17)
        sheet = Image.new("RGBA", (tw, th * count))
        for i in range(count):
            frame = image.crop((0, i*h, w, (i+1)*h))
            sheet.paste(frame.resize((cw, ch), Image.Resampling.LANCZOS), (0, i*th))
        files["cape.png"] = png(sheet)
        if count > 1:
            anim.update(width=tw, height=th)
            files["cape.png.mcmeta"] = encode({"animation": anim})
        return sheet.crop((scale, scale, 11*scale, 17*scale)), (tw, th)
    if (legacy_wings and w > 256) or w * height > LIMIT:
        factor = min((256 if legacy_wings else 512) / w, math.sqrt(LIMIT / (w * height)))
        w, h = max(1, int(w*factor)), max(1, int(h*factor))
        image = image.resize((w, h * count), Image.Resampling.LANCZOS)
    files["skin.png"] = png(image)
    if count > 1:
        files["skin.png.mcmeta"] = encode({"animation": dict(anim, width=w, height=h)})
    return image.crop((0, 0, w, h)), (w, h)


def wearable_obj(path, transforms, head):
    # Evaluate model-local transforms in reverse matrix order. OBJ Y points up
    # in the wardrobe, and the player's head/body pivot sits 24 pixels up.
    ops = []
    if head:
        ops.append(("rotate", dict(x=0, y=1, z=0, angle=90)))
    for step in transforms.get("t", []):
        values = step["values"]
        for key in ("player", "third_person", "none"):
            if key in values:
                ops.append((step["transformType"], values[key]))
        if "x" in values:
            ops.append((step["transformType"], values))

    def vertex(x, y, z):
        for kind, v in reversed(ops):
            a, b, c = (v[axis] for axis in "xyz")
            if kind == "translate":
                x, y, z = x+a, y+b, z+c
            elif kind == "scale":
                x, y, z = x*a, y*b, z*c
            elif kind == "rotate":
                angle = math.radians(v["angle"])
                co, si = math.cos(angle), math.sin(angle)
                norm = math.hypot(a, b, c)
                if not norm:
                    continue
                a, b, c = a/norm, b/norm, c/norm
                dot = (x*a+y*b+z*c)*(1-co)
                x, y, z = (x*co + (b*z-c*y)*si + a*dot,
                           y*co + (c*x-a*z)*si + b*dot,
                           z*co + (a*y-b*x)*si + c*dot)
        return f"v {x:.7f} {1.5-y:.7f} {z:.7f}"

    out = []
    for line in path.read_text(errors="replace").splitlines():
        p = line.split()
        if not p:
            continue
        if p[0] == "v":
            out.append(vertex(*map(float, p[1:4])))
        elif p[0] == "vt":
            out.append(line.strip())
        elif p[0] == "f":
            # Have Veyra compute face normals after the coordinate change.
            out.append("f " + " ".join("/".join(x.split("/")[:2]) for x in reversed(p[1:])))
    return "\n".join(out).encode()


def wings():
    """The original 256-unit dragon atlas has separate upper and tip membranes."""
    bones, tracks = [], {}
    for side, label in ((1, "left"), (-1, "right")):
        for tip in (False, True):
            name = label + ("Tip" if tip else "Wing")
            pivot = [side * (13 if tip else 2), 21, 3]
            x = pivot[0] - (11 if side < 0 else 0)
            v = 200 if tip else 144
            u = 56 if side > 0 else 0
            faces = {"north": {"uv": [u, v], "uv_size": [-56 * side, -56]},
                     "south": {"uv": [112-u, v], "uv_size": [56 * side, -56]}}
            spar = {face: {"uv": [116, 140 if tip else 96], "uv_size": [56, 4 if tip else 8]}
                    for face in ("north", "south", "up", "down", "east", "west")}
            bone = dict(name=name, pivot=pivot, cubes=[
                dict(origin=[x, 10, 3], size=[11, 11, .04], uv=faces),
                dict(origin=[x, 20.45, 2.45], size=[11, 1.1, 1.1], uv=spar)])
            if tip:
                bone["parent"] = label+"Wing"
            bones.append(bone)
            frequency = "query.life_time * 180"
            tracks[name] = dict(rotation=[
                0 if tip else -8,
                f"{side} * (12 + 19 * math.cos({frequency} + 110))" if tip else
                f"{side} * (-27 + 17 * math.sin({frequency}))",
                side * (27 if tip else -32)])
    desc = dict(identifier="geometry.wings", texture_width=256, texture_height=256)
    geo = {"format_version": "1.12.0", "minecraft:geometry": [dict(description=desc, bones=bones)]}
    return geo, dict(main=dict(loop=True, animation_length=2, bones=tracks))


def bedrock_value(value, scale=False):
    """Translate GeckoLib vector wrappers and common movement channels."""
    if isinstance(value, dict):
        if "vector" in value:
            return bedrock_value(value["vector"], scale)
        return {key: bedrock_value(v, scale or key == 'scale') for key, v in value.items()}
    if isinstance(value, list):
        return [bedrock_value(v, scale) for v in value]
    if not isinstance(value, str):
        return value
    # Neutral defaults keep toggles from hiding the entire model.
    value = re.sub(r"\boption\.size(?:\s*\?\?\s*5)?", "5", value)
    value = value.replace("option.hide_platform", "0")
    value = re.sub(r"lunar\.sigmoid\(([^,()]+),\s*([\d.]+),\s*([\d.]+)\)",
                   r"((2 * \2) / (1 + math.pow(\3, -(\1))) - \2)", value)
    value = re.sub(r"lunar\.speed_vibration\(([\d.]+)\)", r"(\1 * math.sin(query.life_time*720))", value)
    signals = {
        "is_crouching": "is_sneaking", "is_elytra_flying": "is_gliding",
        "head_x_rotation": "target_x_rotation", "head_y_rotation": "target_y_rotation",
        "local_z_velocity_smoothed": "modified_move_speed", "lvs_z": "modified_move_speed",
        "local_y_velocity_smoothed": "vertical_speed", "lvs_y": "vertical_speed",
        "distance_moved": "modified_distance_moved", "is_moving_smoothed": "is_moving",
    }
    value = re.sub(r"\b(?:q|query|c)\.(\w+)", lambda m: "query." + signals.get(m[1], m[1]), value)
    # Custom Molang helpers have no runtime in a Bedrock-only pack.
    if "lunar." in value or "option." in value or re.search(r"(?<![=<>!])=(?!=)", value):
        return 1 if scale else 0
    return value


def convert(root, category, entry, transforms, dependencies=None):
    assets = (root/category/"assets").resolve()
    path = resource(assets, entry["resource"])
    files = {}
    g = load(path) if entry["geckolib"] else {}
    tex = resource(assets, g["texture"]) if g else path
    cover, size = texture(tex, files, category == "cloaks", category == "wings" and not g)
    if category == "cloaks":
        return files, cover
    model = g.get("model")
    if isinstance(model, dict):
        model = next((k for k, v in model.items() if v.startswith("!")), next(iter(model)))
    def resolve(key):
        p = resource(assets, key)
        return p if p.exists() or dependencies is None else resource(dependencies.resolve(), key)

    if category == "wings" and not model:
        geo, clips = wings()
    elif model:
        geo = load(resolve(model))
        animation = resolve(g["animation"])
        if animation.exists():
            clips = load(animation)["animations"]
        else:
            raise FileNotFoundError(animation)
        bones = geo["minecraft:geometry"][0]["bones"]
        names = {b["name"] for b in bones}
        for bone in bones:
            parent = PARTS.get(bone["name"])
            if parent and parent not in names:
                bone["parent"] = parent
        if not any(b.get("cubes") for b in bones):
            raise ValueError("No renderable geometry in export")
        if category != "companions":
            state = g.get("state_machine", {})
            preferred = state.get("anim") or next((s.get("anim") for ctrl in state.get("controllers", [])
                                                   for s in ctrl["states"] if str(s.get("plays_when")) in ("1", "1.0")
                                                   and s.get("anim") in clips), None)
            first = next((key for key in (preferred, "main", "idle", "walk") if key in clips), next(iter(clips), None))
            if entry.get("id") in (6323, 5604) and first == "empty":
                # These dragons use the placeholder for the AFK layer alone.
                # The fitted pet root already has its player-space translation.
                first = "main_flying"
                rig = clips[first]["bones"]
                rig["pet_root"].pop("position", None)
                # Center the flight arc outside the player's head.
                rig["center_of_gravity"]["position"]["vector"][0] -= 1.25
            clips = {first: clips[first]} if first else {}
    else:
        folder = path.parent.parent if path.parent.name == "textures" else path.parent
        name = folder.name
        mesh = folder / (name + ".obj")
        files["model.obj"] = wearable_obj(mesh, transforms.get(name, {}), category in ("hats","glasses","masks","bandanas"))
        files["mesh.json"] = encode({"texture_size": size})
        return files, cover
    if category == "wings" and g and "simple_2d_wings.anim.json" in g["animation"]:
        # Resolve the shared motion helpers to Bedrock queries supported by Veyra.
        for clip in clips.values():
            for bone, side in (("left", 1), ("right", -1)):
                if bone in clip["bones"]:
                    clip["bones"][bone]["rotation"] = [
                        "12.25 - math.clamp(query.ground_speed * 2, 0, 12.25)",
                        f"{side} * (math.sin(query.life_time * 128) * 22.5 - 28)", 0]
    files["model.geo.json"] = encode(geo)
    if clips:
        files["main.animation.json"] = encode({"format_version": "1.8.0", "animations": bedrock_value(clips)})
    if category == "companions":
        if "skin.png.mcmeta" in files:
            files["skin.sheet"] = files["skin.png"]
            files["skin.png"] = png(cover)
        files["pet.json"] = encode({"name": entry["name"]})
    return files, cover


def bundle(files):
    stream = io.BytesIO()
    with zipfile.ZipFile(stream, "w") as archive:
        for name, data in files.items():
            info = zipfile.ZipInfo(name)
            archive.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=2)
    return stream.getvalue()


def publish(path, data):
    if path.exists() and path.read_bytes() == data:
        return
    with tempfile.NamedTemporaryFile(dir=path.parent, delete=False) as tmp:
        tmp.write(data)
    try:
        for retry in range(5):
            try:
                os.replace(tmp.name, path)
                return
            except PermissionError:
                time.sleep(.1 * (retry + 1))
        os.replace(tmp.name, path)
    finally:
        Path(tmp.name).unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("--dependencies", type=Path, help="Verified shared assets laid out by index path")
    parser.add_argument("--out", type=Path, default=Path.home()/".veyra"/"wardrobe")
    args = parser.parse_args()
    root, out = args.source.resolve(), args.out.resolve()
    out.mkdir(parents=True, exist_ok=True)
    models = load(root/"_shared/models.full.json")
    rows = []
    for category in SLOTS:
        catalog = load(root/category/"catalog.json")
        for entry in catalog if isinstance(catalog, list) else [catalog]:
            # Particle-only records and a boot skeleton have no authored geometry.
            if entry["id"] in (5856, 5857, 9282):
                print("Unavailable geometry", entry["name"])
                continue
            rows.append((category, entry))
    ids = {e["id"] for _, e in rows}
    if len(ids) != len(rows) or not all(isinstance(n, int) and 0 < n < 1000000 for n in ids):
        raise ValueError("Invalid or duplicate IDs")

    def build(row):
        category, e = row
        try:
            files, image = convert(root, category, e, models, args.dependencies)
            data = bundle(files)
            if len(data) > (16 if category == "cloaks" else 8) * 1024**2:
                raise ValueError("Bundle too large")
            digest = hashlib.sha256(data).hexdigest()
            image.thumbnail((128, 128))
            publish(out/(digest+".png"), png(image))
            publish(out/(digest+".zip"), data)
            name = " ".join(e["name"].split())
            return f"{e['id']}\t{SLOTS[category]}\t{digest}\t{name}"
        except Exception as exc:
            print("FAILED", category, e["id"], e["resource"], exc, flush=True)

    index = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=5) as pool:
        for i, line in enumerate(pool.map(build, rows), 1):
            if line:
                index.append(line)
            if i % 500 == 0:
                print(i, "processed", flush=True)
    if len(index) != len(rows) or not index:
        raise SystemExit(f"Only converted {len(index)} of {len(rows)}. Index unchanged.")
    publish(out/"index.tsv", ("\n".join(index)+"\n").encode())
    print("Installed", len(index), "cosmetics in", out)


if __name__ == "__main__":
    main()
