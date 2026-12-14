"""Build the patch consumed by plus-backend/veyra/publish-actions.py.

Pass the source export, verified JIT dependencies, import_actions.py output,
original wardrobe index.tsv and a new staging directory, in that order.
"""
import argparse
import concurrent.futures
import hashlib
from pathlib import Path

from import_wardrobe import bundle, convert, encode, load, png, publish


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("source", "dependencies", "actions", "index", "stage"):
        parser.add_argument(name, type=Path)
    args = parser.parse_args()
    args.stage.mkdir(parents=True, exist_ok=False)
    previous = {}
    for line in args.index.read_text(encoding="utf-8").splitlines():
        key, _, digest, _ = line.split("\t")
        previous[int(key)] = digest
    models = load(args.source/"_shared/models.full.json")

    def build(pair):
        category, entry = pair
        files, image = convert(args.source, category, entry, models, args.dependencies)
        data = bundle(files)
        digest = hashlib.sha256(data).hexdigest()
        key = entry["id"]
        if digest == previous[key]:
            return None
        image.thumbnail((128, 128))
        publish(args.stage/(digest+".zip"), data)
        publish(args.stage/(digest+".png"), png(image))
        return [key, previous[key], digest]

    pairs = [(category, item) for category in ("wings", "auras", "pets", "companions")
             for item in load(args.source/category/"catalog.json") if item["id"] in previous]
    with concurrent.futures.ThreadPoolExecutor(5) as pool:
        updates = [x for x in pool.map(build, pairs) if x]
    actions = load(args.actions/"actions.json")
    for key, _, digest, *_ in actions:
        archive = (args.actions/f"{int(key)}.zip").read_bytes()
        if hashlib.sha256(archive).hexdigest() != digest:
            raise ValueError(f"Stale action {key}")
        publish(args.stage/(digest+".zip"), archive)
        icon = args.actions/f"{int(key)}.png"
        if icon.exists():
            publish(args.stage/(digest+".png"), icon.read_bytes())
    publish(args.stage/"changes.json", encode(dict(actions=actions, updates=updates)))
    print("Staged", len(updates), "wearables and", len(actions), "emotes")


if __name__ == "__main__":
    main()
