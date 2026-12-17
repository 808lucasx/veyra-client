// Adds the shader's name and images to the bundles of Lunar's shader capes, after pack_originals.mjs.
// Usage: node pack_shaders.mjs SHADER_TEXTURES.json IMAGES EXPORT BUNDLES
// IMAGES holds the samplers' images as <folder>/<name>.png, BUNDLES the <source id>.zip files to change.
import fs from "node:fs"
import path from "node:path"
import { unzip, zip } from "./pack_particles.mjs"

const [index, images, source, bundles] = process.argv.slice(2)
if (!bundles) throw new Error("Usage: node pack_shaders.mjs SHADER_TEXTURES.json IMAGES EXPORT BUNDLES")
const shaders = new Map(Object.entries(JSON.parse(fs.readFileSync(index, "utf8"))).map(([texture, shader]) => [texture.replace(/\.webp$/, ""), shader]))
const catalog = JSON.parse(fs.readFileSync(path.join(source, "cloaks/catalog.json"), "utf8").replace(/^\uFEFF/, ""))
for (const entry of catalog) {
    const shader = shaders.get(entry.resource.replace(/^lunar:/, "").replace(/\.png$/, ""))
    if (!shader) continue
    const bundle = path.join(bundles, entry.id + ".zip")
    const files = unzip(fs.readFileSync(bundle))
    files["original/shader.txt"] = Buffer.from(path.basename(shader.fragment.value, ".fsh"))
    for (const [name, image] of Object.entries(shader.samplers ?? {})) {
        files[`original/${name}.png`] = fs.readFileSync(path.join(images, ...image.replace(/\.webp$/, ".png").split("/").slice(-2)))
    }
    fs.writeFileSync(bundle, zip(files))
    console.log(entry.id, entry.name, files["original/shader.txt"].toString())
}
