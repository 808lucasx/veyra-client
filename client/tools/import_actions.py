"""Convert the indexed BOBJ action library into Veyra's Bedrock emote bundles.

Requires Python 3.12, numpy and Pillow. No source assets belong in the repository.
The dependency directory mirrors paths in the export's _shared/jit_index.full.
"""
import argparse
import collections
import hashlib
import json
from pathlib import Path

import numpy as np
from PIL import Image

from import_wardrobe import bundle, encode, load, png, publish

# Bedrock player model parts are siblings. Retarget world poses, not the
# source's hierarchical local rotations. Units below are model pixels.
PLAYER = {
    "head": ("head", (0, 24, 0), None),
    "body": ("low_body", (0, 24, 0), None),
    "rightArm": ("right_arm", (-5, 22, 0), "low_right_arm"),
    "leftArm": ("left_arm", (5, 22, 0), "low_left_arm"),
    "rightLeg": ("right_leg", (-1.9, 12, 0), "low_leg_right"),
    "leftLeg": ("left_leg", (1.9, 12, 0), "low_left_leg"),
}


def read_library(src):
    rest, actions, meshes = {}, {}, {}
    for file in [src/"entity/default.bobj", *sorted(src.glob("props*.bobj")),
                 src/"actions.bobj", *sorted(src.rglob("actions-*.bobj"))]:
        points, uvs, weights = [], [], []
        for line in file.read_text(encoding="utf-8").splitlines():
            if not line or line.startswith("#"):
                continue
            kind, *fields = line.split()
            if kind == "arm_bone":
                _, name, parent, *_ = line.split(" ")
                rest.setdefault(name, (parent, np.array(fields[-16:], float).reshape(4, 4)))
            elif kind == "o":
                faces = []
                meshes[fields[0]] = (points, uvs, weights, faces)
            elif kind == "v":
                points.append(tuple(map(float, fields[:3])))
                weights.append({})
            elif kind == "vw":
                weights[-1][fields[0]] = float(fields[1])
            elif kind == "vt":
                uvs.append(tuple(map(float, fields[:2])))
            elif kind == "f":
                faces.append([tuple(int(i)-1 for i in v.split("/")[:2]) for v in fields])
            elif kind == "an":
                action = actions.setdefault(fields[0], {})
            elif kind == "ao":
                bone = action.setdefault(fields[0], {})
            elif kind == "ag":
                keys = []
                bone[fields[0], int(fields[1])] = keys
            elif kind == "kf":
                t, value = map(float, fields[:2])
                handles = list(map(float, fields[3:7])) if len(fields) >= 7 else [t, value]*2
                keys.append([t, value, *handles, {"CONSTANT": 0, "BEZIER": 2}.get(fields[2], 1)])
    return rest, actions, meshes


def sample(keys, frames):
    if len(keys) == 1:
        return keys[0][1]
    array = np.array(keys)
    i = np.clip(np.searchsorted(array[:, 0], frames, side="right")-1, 0, len(keys)-2)
    lo, hi = array[i].T, array[i+1].T
    t = np.clip((frames-lo[0])/np.maximum(hi[0]-lo[0], 1e-8), 0, 1)
    result = np.where(lo[6] == 0, lo[1], lo[1] + t*(hi[1]-lo[1]))
    if (lo[6] == 2).any():
        # Blender handles encode both time and value. Invert the time curve.
        def cubic(t, a, b, c, d):
            u = 1-t
            return u**3*a + 3*u*u*t*b + 3*u*t*t*c + t**3*d
        a, b = 0., 1.
        for _ in range(13):
            mid = (a+b)/2
            before = cubic(mid, lo[0], lo[4], hi[2], hi[0]) < frames
            a, b = np.where(before, mid, a), np.where(before, b, mid)
        result = np.where(lo[6] == 2, cubic(mid, lo[1], lo[5], hi[3], hi[1]), result)
    result[frames <= keys[0][0]] = keys[0][1]
    result[frames >= keys[-1][0]] = keys[-1][1]
    return result


def skin_matrices(rest, action, frames, needed):
    cache = {}
    identity = np.broadcast_to(np.eye(4), (len(frames), 4, 4))

    def skin(name):
        if not name or name not in rest:
            return identity
        if name in cache:
            return cache[name]
        parent, bind = rest[name]
        transform = skin(parent)
        channels = action.get(name)
        if channels:
            local = identity.copy()
            scale = np.ones((len(frames), 3))
            for (kind, axis), keys in channels.items():
                if kind in ("location", "scale") and keys:
                    target = scale if kind == "scale" else local[:, :3, 3]
                    target[:, axis] = sample(keys, frames)
            for axis in (2, 1, 0):
                keys = channels.get(("rotation", axis))
                if not keys:
                    continue
                a = sample(keys, frames)
                r = identity.copy()
                x, y = (axis+1)%3, (axis+2)%3
                r[:, x, x] = r[:, y, y] = np.cos(a)
                r[:, x, y], r[:, y, x] = -np.sin(a), np.sin(a)
                local = local @ r
            local[:, :3, :3] *= scale[:, None, :]
            transform = transform @ bind @ local @ np.linalg.inv(bind)
        cache[name] = transform
        return transform

    return {name: skin(name) for name in needed}


def channel(values, default):
    rounded = np.round(values, 3)
    if np.all(rounded == default):
        return None
    if np.all(rounded == rounded[0]):
        return rounded[0].tolist()
    # Omit interior samples of linear or stationary segments.
    keep = np.r_[True, (abs(np.diff(rounded, 2, axis=0)) > .002).any(axis=1), True]
    return {str(i/20): rounded[i].tolist() for i in np.flatnonzero(keep)}


def track(skin, pivot, lower=None, show=0, sprite=None):
    point = np.array([*pivot, 16.])
    offset = (skin @ point)[:, :3] - point[:3]
    mat = skin[:, :3, :3].copy()
    scale = np.linalg.norm(mat, axis=1)
    mat /= np.maximum(scale[:, None, :], 1e-7)
    if lower is not None:
        # A rigid limb follows the segment from its shoulder/hip to its
        # articulated wrist/ankle. Keep roll from the upper joint.
        end = point - [0, 12, 0, 0]
        axis = (skin @ point - lower @ end)[:, :3]
        axis /= np.maximum(np.linalg.norm(axis, axis=1, keepdims=True), 1e-6)
        z = np.cross(mat[:, :, 0], axis)
        norm = np.linalg.norm(z, axis=1, keepdims=True)
        z /= np.maximum(norm, 1e-6)
        valid = norm[:, 0] > .01
        mat[valid] = np.stack((np.cross(axis, z), axis, z), axis=2)[valid]
    # Convert Blender world axes to the Java model's Y-down, -Z forward frame.
    mat *= np.outer([1, -1, -1], [1, -1, -1])
    offset[:, 2] *= -1
    angles = np.stack([np.arctan2(mat[:, 2, 1], mat[:, 2, 2]),
                       np.arctan2(-mat[:, 2, 0], np.hypot(mat[:, 0, 0], mat[:, 1, 0])),
                       np.arctan2(mat[:, 1, 0], mat[:, 0, 0])], axis=1)
    rotation = np.rad2deg(np.unwrap(angles, axis=0))
    scale[:int(show)] = 0
    data = {"position": channel(offset, 0), "rotation": channel(rotation, 0), "scale": channel(scale, 1)}
    if sprite:
        # Keep a single atlas frame visible until the next sprite boundary.
        frame, count, ticks = sprite
        steps = {}
        previous, last = False, [0, 0, 0]
        for i, size in enumerate(scale):
            active = (i // ticks) % count == frame
            if i and active != previous:
                steps[str(round(i/20 - .0001, 4))] = last
            last = np.round(size, 3).tolist() if active else [0, 0, 0]
            steps[str(i/20)] = last
            previous = active
        data["scale"] = steps
    return {k: v for k, v in data.items() if v is not None}


def pair_faces(faces, points):
    """Match triangles sharing their vertices and UVs. Keep the original diagonal."""
    if len(faces) <= 4096:
        return faces
    edges, pairs, combined, used = {}, [], [], set()
    for i, face in enumerate(faces):
        if len(face) != 3:
            continue
        for k in range(3):
            u, v, w = face[k:] + face[:k]
            if (v, u) in edges:
                j, z = edges[v, u]
                a, b, c, d = (np.array(points[x[0]]) for x in (u, z, v, w))
                n1, n2 = np.cross(b-a, c-a), np.cross(c-a, d-a)
                quality = np.dot(n1,n2) / max(np.linalg.norm(n1)*np.linalg.norm(n2), 1e-16)
                if quality > 0.25:
                    pairs.append((quality, i, j, [u, z, v, w]))
            edges[u, v] = i, w
    for _, i, j, quad in sorted(pairs, reverse=True):
        if i not in used and j not in used:
            combined.append(quad)
            used.update((i, j))
    return combined + [face for i, face in enumerate(faces) if i not in used]


def make_props(entry, library, textures, src, files):
    wanted = entry.get("meshes", [])
    if not wanted:
        return {}
    # Use one texture atlas per performance, respecting per-object UVs.
    images, layers = [], []
    for part in wanted:
        name = part["name"]
        stem = Path(textures.get(name, {}).get("texture", name)).stem
        path = src/"textures"/(stem+".webp")
        if path.exists():
            image = Image.open(path).convert("RGBA")
        elif textures[name]["texture"].startswith("minecraft:") and name in {
            "christmas_dog", "christmas_snow", "christmas_snowballs", "christmas_ice"
        }:
            # Reserve the UV region. EmoteBundles fills it from Minecraft at load time.
            if "vanilla.prop" in files:
                raise ValueError("Unexpected second game texture")
            files["vanilla.prop"] = name.encode()
            image = Image.new("RGBA", (64, 32) if stem == "wolf" else (16, 16))
        else:
            raise FileNotFoundError(path)
        if textures.get(name, {}).get("animated_texture"):
            meta = load(Path(str(path)+".mcmeta"))["animation"]
            height = meta.get("height", image.width)
            count = image.height // height
            if not count or image.height % height:
                raise ValueError(f"Bad sprite sheet {path}")
            for i in range(count):
                images.append(image.crop((0, i*height, image.width, (i+1)*height)))
                layers.append((part, (i, count, max(1, meta.get("frametime", 1)))))
        else:
            images.append(image)
            layers.append((part, None))
    w, h = sum(im.width for im in images), max(im.height for im in images)
    w, h = (1 << (value-1).bit_length() for value in (w, h))
    atlas = Image.new("RGBA", (w, h))
    parts, layout, obj = {}, {}, []
    xoff = 0
    indices = {}
    for (part, sprite), image in zip(layers, images):
        atlas.paste(image, (xoff, 0))
        points, uv, weights, faces = library[part["name"]]
        groups = collections.defaultdict(list)
        for face in faces:
            influences = collections.Counter()
            for v, _ in face:
                influences.update(weights[v])
            bone = influences.most_common(1)[0][0] if influences else "anchor"
            groups[bone].append(face)
        for bone, group in groups.items():
            label = f"prop{len(parts)}"
            obj.append("o "+label)
            parts[label] = (bone, float(part["show_at"]), sprite)
            layout[label] = {"parent": "root", "pivot": [0, 0, 0]}
            for face in pair_faces(group, points):
                corners = []
                for v, vt in face:
                    key = (part["name"], xoff, v, vt)
                    if key not in indices:
                        indices[key] = len(indices)+1
                        x, y, z = points[v]
                        u, t = uv[vt]
                        obj.append(f"v {-x:.6f} {y:.6f} {-z:.6f}")
                        obj.append(f"vt {(xoff+u*image.width)/w:.7f} {1-(1-t)*image.height/h:.7f}")
                    i = indices[key]
                    corners.append(f"{i}/{i}")
                obj.append("f "+" ".join(corners))
        xoff += image.width
    files["textures/props.png"] = png(atlas)
    files["models/props.obj"] = "\n".join(obj).encode()
    files["mesh.json"] = encode({"bones": layout, "texture_size": [w, h]})
    return parts


def convert(entry, library, textures, src):
    rest, actions, meshes = library
    files = {}
    props = make_props(entry, meshes, textures, src, files)
    frames = np.arange(entry["duration"]+1, dtype=float)
    needed = {x for bone, _, lower in PLAYER.values() for x in (bone, lower) if x}
    needed.update(bone for bone, _, _ in props.values())
    skin = skin_matrices(rest, actions["emote_"+entry["name"]], frames, needed)
    bones = {name: track(skin[bone], pivot, skin.get(lower))
             for name, (bone, pivot, lower) in PLAYER.items()}
    for name, (bone, show, sprite) in props.items():
        bones[name] = track(skin[bone], (0, 0, 0), show=show, sprite=sprite)
    body = {"animation_length": entry["duration"]/20, "loop": entry["looping"],
            "bones": {name: data for name, data in bones.items() if data}}
    files["animations/main.animation.json"] = encode({"format_version": "1.8.0", "animations": {"main": body}})
    manifest = {"format": 1, "kind": "emote", "id": entry["name"], "animations": ["main"],
                "rules": {"allow_walking": not entry.get("stopOnMove", False)}}
    if props:
        manifest.update(geometry="props", textures=[{"id": "props"}])
    files["manifest.json"] = encode(manifest)
    return bundle(files)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("export", type=Path)
    parser.add_argument("dependencies", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    src = args.dependencies/"emotes"
    catalog = load(args.export/"_shared/emotes/emotes.json")
    library = read_library(src/"models")
    args.output.mkdir(exist_ok=True, parents=True)
    records = []
    for entry in catalog["emotes"]:
        data = convert(entry, library, catalog["meshes"], src)
        key = entry["id"]
        publish(args.output/f"{key}.zip", data)
        icon = src/"icons"/f"{key}.webp"
        if icon.exists():
            publish(args.output/f"{key}.png", png(Image.open(icon).convert("RGBA")))
        records.append([key, entry["name"].replace("_", " ").title(), hashlib.sha256(data).hexdigest(),
                        entry["author"], entry["duration"], entry["looping"]])
    publish(args.output/"actions.json", encode(records))
    print("Converted", len(records), "emotes")


if __name__ == "__main__":
    main()
