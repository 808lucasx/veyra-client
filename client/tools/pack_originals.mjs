// Puts Lunar's own, full size textures into already published wardrobe bundles.
// Usage: node pack_originals.mjs EXPORT LIVE.tsv BUNDLES OUTPUT
// Capes keep cape.png for older clients, the launcher and the website, and gain original/cape.png.
// Other items get the original in place of skin.png (skin.sheet for companions).
// OUTPUT gets <source id>.zip for every bundle that changed. Pixels are never touched.
import fs from "node:fs"
import path from "node:path"
import zlib from "node:zlib"
import { unzip, zip } from "./pack_particles.mjs"

const PNG_HEADER = 8
const size = png => [png.readUInt32BE(16), png.readUInt32BE(20)]
const json = file => JSON.parse(fs.readFileSync(file, "utf8").replace(/^\uFEFF/, ""))

function chunk(type, data) {
    const out = Buffer.alloc(data.length + 12)
    out.writeUInt32BE(data.length)
    out.write(type, 4, "latin1")
    data.copy(out, 8)
    out.writeUInt32BE(zlib.crc32(out.subarray(4, data.length + 8)) >>> 0, data.length + 8)
    return out
}

/** Drops stray scanlines below the last frame, which a few exports have. */
function shorten(png, rows) {
    const [width] = size(png)
    const channels = { 2: 3, 6: 4 }[png[25]]
    if (!channels || png[24] !== 8 || png[28]) throw new Error("Unexpected PNG layout")
    const parts = []
    for (let at = PNG_HEADER; at < png.length;) {
        const length = png.readUInt32BE(at)
        if (png.toString("latin1", at + 4, at + 8) === "IDAT") parts.push(png.subarray(at + 8, at + 8 + length))
        at += length + 12
    }
    const header = Buffer.from(png.subarray(16, 29))
    header.writeUInt32BE(rows, 4)
    const pixels = zlib.inflateSync(Buffer.concat(parts)).subarray(0, rows * (width * channels + 1))
    return Buffer.concat([png.subarray(0, PNG_HEADER), chunk("IHDR", header), chunk("IDAT", zlib.deflateSync(pixels, { level: 9 })), chunk("IEND", Buffer.alloc(0))])
}

/** The height of a frame, found as import_wardrobe.py does. */
function frameHeight(width, height, animation, cape) {
    if (!animation) return height
    const declared = animation.height ?? Math.min(height, width)
    if (height % declared === 0) return declared
    const guess = cape ? Math.round(width * 17 / 22) : width
    const count = Math.max(1, Math.round(height / guess))
    if (height % count === 0) return height / count
    if (Math.abs(height - count * declared) <= 2 * count) return declared
    throw new Error(`Bad frames of ${declared} on ${height}`)
}

function original(file, cape) {
    let png = fs.readFileSync(file)
    const animation = fs.existsSync(file + ".mcmeta") ? json(file + ".mcmeta").animation : null
    const [width, full] = size(png)
    const height = frameHeight(width, full, animation, cape)
    const frames = Math.floor(full / height)
    if (full !== frames * height) png = shorten(png, frames * height)
    const meta = frames > 1 ? Buffer.from(JSON.stringify({ animation: { ...animation, width, height } })) : null
    return { png, meta, width, height }
}

const [source, live, bundles, output] = process.argv.slice(2)
if (!output) throw new Error("Usage: node pack_originals.mjs EXPORT LIVE.tsv BUNDLES OUTPUT")
fs.mkdirSync(output, { recursive: true })
const published = new Map(fs.readFileSync(live, "utf8").trim().split("\n").map(line => line.trim().split("\t")).map(row => [row[0], row[3]]))
let capes = 0, items = 0, same = 0
for (const category of fs.readdirSync(source)) {
    const catalog = path.join(source, category, "catalog.json")
    if (!fs.existsSync(catalog)) continue
    for (const entry of [json(catalog)].flat()) {
        const bundle = path.join(bundles, published.get(String(entry.id)) + ".zip")
        if (!fs.existsSync(bundle)) continue
        const assets = path.join(source, category, "assets")
        const find = key => path.join(assets, key.replace(/^lunar:/, ""))
        const file = find(entry.geckolib ? json(find(entry.resource)).texture : entry.resource)
        const cape = category === "cloaks"
        const files = unzip(fs.readFileSync(bundle))
        const texture = original(file, cape)
        const name = cape ? "original/cape.png" : files["skin.sheet"] ? "skin.sheet" : "skin.png"
        if (cape) {
            // a few have the whole 64x32 layout, which was never resized
            if (texture.width === texture.height * 2) { same++; continue }
            capes++
        } else {
            const [width] = size(files[name])
            if (width === texture.width) { same++; continue }
            items++
            if (files["mesh.json"]) files["mesh.json"] = Buffer.from(JSON.stringify({ ...JSON.parse(files["mesh.json"]), texture_size: [texture.width, texture.height] }))
            if (name === "skin.sheet") throw new Error("Resized companion " + entry.id)
        }
        files[name] = texture.png
        delete files[name + ".mcmeta"]
        if (texture.meta) files[name + ".mcmeta"] = texture.meta
        const packed = zip(files)
        const limit = (cape ? 24 : 16) * 1024 ** 2
        if (packed.length > limit) throw new Error(`${entry.id} is too large: ${packed.length}`)
        fs.writeFileSync(path.join(output, entry.id + ".zip"), packed)
    }
}
console.log({ capes, items, same })
