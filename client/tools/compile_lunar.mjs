// Compiles the original cosmetic definitions into src/main/resources/assets/veyra/lunar/controllers.bin.
// Usage: node compile_lunar.mjs EXPORT DEPENDENCIES SUPPLEMENTS LIVE.tsv BUNDLES MORPHS.json OUTPUT
// LIVE.tsv has one line per published cosmetic: source id, cosmetic id, slot, bundle SHA-256, name, enabled (t or f).
// BUNDLES holds the published archives as <sha256>.zip.
// MORPHS.json is Lunar's cosmetic_morphs.json, which names the particle effect of a cosmetic.
//
// A record is the bundle's SHA-256, a length and a gzipped JSON program. The bundle's own geometry is used unless it was
// moved or trimmed when it was published. Then the program carries the authored one.
import crypto from "node:crypto"
import fs from "node:fs"
import path from "node:path"
import zlib from "node:zlib"

const [source, dependencies, supplements, live, bundles, morphs, output] = process.argv.slice(2)
const parse = (bytes) => JSON.parse(bytes.toString("utf8").replace(/^\uFEFF/, ""))
const read = (file) => parse(fs.readFileSync(file))
const key = (name) => name.replace(/^lunar:/, "")
const PARTS = ["head", "body", "right_arm", "left_arm", "right_leg", "left_leg"]
const CONDITIONS = ["player", "third_person", "helmet", "chestplate", "leggings", "boots", "none"]

export function unzip(bytes) {
    let end = bytes.length - 22
    while (bytes.readUInt32LE(end) !== 0x06054b50) end--
    const files = {}
    let at = bytes.readUInt32LE(end + 16)
    for (let left = bytes.readUInt16LE(end + 10); left > 0; left--) {
        const [name, extra, comment] = [28, 30, 32].map((o) => bytes.readUInt16LE(at + o))
        const local = bytes.readUInt32LE(at + 42)
        const start = local + 30 + bytes.readUInt16LE(local + 26) + bytes.readUInt16LE(local + 28)
        const data = bytes.subarray(start, start + bytes.readUInt32LE(at + 20))
        files[bytes.toString("utf8", at + 46, at + 46 + name)] = bytes.readUInt16LE(at + 10) ? zlib.inflateRawSync(data) : data
        at += 46 + name + extra + comment
    }
    return files
}

function catalog() {
    const entries = new Map()
    for (const category of fs.readdirSync(source)) {
        const file = path.join(source, category, "catalog.json")
        if (!fs.existsSync(file)) continue
        for (const row of [read(file)].flat()) entries.set(String(row.id), { category, root: path.join(source, category, "assets"), ...row })
    }
    for (const file of fs.readdirSync(supplements, { recursive: true })) {
        const resource = file.replaceAll("\\", "/")
        const full = path.join(supplements, file)
        if (fs.statSync(full).isDirectory()) continue
        const digest = crypto.createHash("sha256").update(resource).digest("hex").slice(0, 12)
        entries.set(String(100000 + Number(BigInt("0x" + digest) % 899999n)), {
            category: resource.split("/")[3] ?? "", root: supplements, resource, geckolib: resource.endsWith(".gek.json"),
            type: resource.split("/")[1],
        })
    }
    return entries
}

function find(root, name) {
    for (const base of [root, dependencies, supplements]) {
        const file = path.join(base, key(name))
        if (fs.existsSync(file)) return file
    }
    throw new Error("Missing " + name)
}

const geometryOf = (json) => json["minecraft:geometry"]?.[0] ?? Object.entries(json).find(([k]) => k.startsWith("geometry."))[1]
const near = (a, b, limit) => [0, 1, 2].every((i) => Math.abs((a?.[i] ?? 0) - (b?.[i] ?? 0)) <= limit)

/** The bones whose published parent differs from the authored one, or null if the published geometry can't be used. */
function parents(authored, published) {
    const mounted = published.bones.some((b) => b.name === "veyra_mount")
    const plain = (name) => (mounted && name?.startsWith("v_") ? name.slice(2) : name)
    const bones = new Map(published.bones.map((b) => [plain(b.name), b]))
    const changed = {}
    for (const bone of authored.bones) {
        const other = bones.get(bone.name)
        if (!other || !near(bone.pivot, other.pivot, 0.001) || !near(bone.rotation, other.rotation, 0.001)) return null
        const cubes = bone.cubes ?? []
        if (cubes.length !== (other.cubes?.length ?? 0)) return null
        for (let i = 0; i < cubes.length; i++) {
            // hairline offsets were added when publishing to stop coplanar faces flickering
            if (!near(cubes[i].origin, other.cubes[i].origin, 0.1) || !near(cubes[i].size, other.cubes[i].size, 0.2)) return null
        }
        const parent = plain(other.parent)
        if ((bone.parent ?? null) !== (parent === "veyra_mount" ? null : parent ?? null)) changed[bone.name] = bone.parent ?? ""
        bones.delete(bone.name)
    }
    bones.delete("veyra_mount")
    return [...bones.values()].some((b) => b.cubes?.length) ? null : changed
}

function operations(transformations) {
    const list = []
    for (const step of Array.isArray(transformations) ? transformations : []) {
        if (!step.transformType) continue
        const add = (when, v) => list.push([step.transformType[0], when, v.x, v.y, v.z, v.angle ?? 0])
        const named = CONDITIONS.filter((c) => step.values[c])
        named.forEach((c) => add(c, step.values[c]))
        if (!named.length && "x" in step.values) add("none", step.values)
    }
    // steps that leave the model where it is
    return list.filter(([kind, , x, y, z, angle]) => (kind === "t" ? x || y || z : kind === "s" ? x !== 1 || y !== 1 || z !== 1 : angle))
}

function controllers(config) {
    const machine = config.state_machine ?? {}
    const states = (list, ticks, easing) => list.filter((s) => s.anim).map((s) => ({
        anim: s.anim, plays_when: String(s.plays_when ?? 1),
        ticks: Number(s.transition_ticks ?? s.default_transition_ticks ?? ticks ?? 0), easing: s.transition_easing ?? easing,
    }))
    if (machine.controllers) {
        return machine.controllers.map((c) => states(c.states ?? [], c.default_transition_ticks ?? c.transition_ticks, c.transition_easing))
    }
    if (machine.anim) return [states([{ anim: machine.anim }])]
    return config.default_anim ? [states(Object.entries(config.default_anim).map(([anim, plays_when]) => ({ anim, plays_when })))] : []
}

// Rose Pedal has two identical falls per petal, staggered by 2.5 seconds,
// followed by 75 seconds with every petal at zero scale. Repeat one fall.
// Keep the preceding copy so late starters are already falling at time zero.
function loopRosePetals(clip) {
    const period = 20.0417
    clip.animation_length = period
    for (const [name, channels] of Object.entries(clip.bones)) {
        // Reset each flower's local tilt while its parent is invisible.
        const parent = clip.bones[name.replace("petal_rotation", "petal_xyz")]
        const start = Math.min(...Object.keys(parent.scale).map(Number))
        for (const [channel, keys] of Object.entries(channels)) {
            const first = Math.min(...Object.keys(keys).map(Number))
            const loop = {}
            for (const [time, value] of Object.entries(keys)) {
                const elapsed = Number(time) - first
                if (elapsed >= period - 0.0001) continue
                loop[(start + elapsed - period).toFixed(4)] = value
                loop[(start + elapsed).toFixed(4)] = value
            }
            channels[channel] = loop
        }
    }
}

function gecko(entry, files, states) {
    const config = read(path.join(entry.root, entry.resource))
    const program = { attached: config.attached_bone ?? "NONE", controllers: states ?? controllers(config) }
    const models = typeof config.model === "string" ? { [config.model]: "1" } : config.model
    const authored = Object.entries(models).map(([name, when]) => [when, read(find(entry.root, name))])
    const changed = authored.length === 1 ? parents(geometryOf(authored[0][1]), geometryOf(parse(files["model.geo.json"]))) : null
    if (changed === null) program.models = authored.map(([when, geometry]) => ({ when: String(when), geometry }))
    else if (Object.keys(changed).length) program.parents = changed

    const bones = new Set(authored.flatMap(([, geometry]) => geometryOf(geometry).bones.map((b) => b.name)))
    const all = read(find(entry.root, config.animation)).animations ?? {}
    program.animations = {}
    for (const { anim } of program.controllers.flat()) {
        const clip = all[anim]
        if (!clip) continue
        const { particle_effects, sound_effects, ...kept } = clip
        kept.bones = Object.fromEntries(Object.entries(clip.bones ?? {}).filter(([name]) => bones.has(name)))
        if (String(entry.id) === "5784" && anim === "main_slow_baked") loopRosePetals(kept)
        program.animations[anim] = kept
    }
    const steps = operations(config.transformations)
    if (steps.length) program.steps = steps
    if (config.offset_with_chestplate) program.chestplate_offset = true
    const hidden = PARTS.filter((part) => config["hide_" + part] === true)
    if (hidden.length) program.hide = hidden
    if (config.show_during_emote === false) program.emote = false
    if (config.render_first_person) program.first_person = config.render_first_person
    if (config.special_cosmetic_type === "minime") program.skin = true
    if (config.emissive_texture) program.emissive = true
    const options = (config.cosmetic_options ?? []).filter((o) => o.molang_query)
    if (options.length) program.options = Object.fromEntries(options.map((o) => [o.molang_query.replace(/^o\./, "option."), Number(o.default)]))
    return program
}

/**
 * Veyra decides where a companion walks, so its state machine becomes one list of clips: those of following its owner
 * and of wandering while it moves, then the ones for standing still.
 */
function companion(entry, files) {
    const config = read(path.join(entry.root, entry.resource))
    const clips = read(find(entry.root, config.animation)).animations ?? {}
    const named = (anim) => [anim, anim.replace(/ming$/, "")].find((name) => clips[name])
    const states = []
    const add = (animation, when) => {
        for (const [anim, condition] of Object.entries(typeof animation === "string" ? { [animation]: "1" } : animation ?? {})) {
            if (!named(anim)) continue
            const terms = [when, String(condition) === "1" ? "" : `(${condition})`].filter(Boolean)
            states.push({ anim: named(anim), plays_when: terms.join(" && ") || "1", ticks: COMPANION_TICKS })
        }
    }
    const state = (id) => config.states?.find((s) => s.id === id)?.animation
    add(state("playful_wander"), "q.companion_moving && q.companion_wandering")
    add(state("follow_owner"), "q.companion_moving")
    add(config.default_anim, "")
    const program = gecko(entry, files, [states])
    return { ...program, attached: "NONE", lift: 0 }
}

const COMPANION_TICKS = 5

const HEAD_CATEGORIES = ["hats", "glasses", "masks", "bandanas"]

/** A published OBJ already has its unconditional steps baked in, so a program only says what armour changes. */
function mesh(entry, models) {
    const folder = path.posix.dirname(entry.resource).replace(/\/textures$/, "")
    const model = models[folder.split("/").pop()]
    if (!model) throw new Error("No model entry for " + entry.resource)
    const program = { attached: model.part === "HEAD" ? "HEAD" : "SHOULDER", mesh: true, controllers: [], animations: {} }
    if (!model.armor) program.hidden_by_armor = true
    const steps = operations(model.t)
    if (steps.some(([, when]) => !["player", "third_person", "none"].includes(when))) {
        if (HEAD_CATEGORIES.includes(entry.category)) steps.unshift(["r", "none", 0, 1, 0, 90])
        program.steps = steps
    }
    return program
}

/** The faces of a ModelRenderer box of w by h by d pixels, for a box drawn at another size. */
function boxUv(u, v, w, h, d, mirrored) {
    const face = (x, y, width, height) => (mirrored ? { uv: [x + width, y], uv_size: [-width, height] } : { uv: [x, y], uv_size: [width, height] })
    const near = face(u, v + d, d, h)
    const far = face(u + d + w, v + d, d, h)
    return {
        up: face(u + d, v, w, d), down: face(u + d + w, v + d, w, -d),
        north: face(u + d, v + d, w, h), south: face(u + d + w + d, v + d, w, h),
        east: mirrored ? far : near, west: mirrored ? near : far,
    }
}

/** WingModel.render(.13, .0625), converted from ModelRenderer boxes to Bedrock pixels. */
function dragonWings() {
    const scale = 0.13
    const bones = [{ name: "base", pivot: [0, 24, 0], rotation: [15, 0, 0] }]
    const tracks = {}
    for (const [side, label] of [[1, "left"], [-1, "right"]]) {
        for (const tip of [false, true]) {
            const name = label + (tip ? "Tip" : "Wing")
            const pivot = [side * (tip ? 68 : 12) * scale, 24 - 13 * scale, 6 * scale]
            const width = 56 * scale
            const edge = side > 0 ? pivot[0] : pivot[0] - width
            const radius = (tip ? 2 : 4) * scale
            const bar = boxUv(112, tip ? 136 : 88, 56, tip ? 4 : 8, tip ? 4 : 8, side > 0)
            const { up, down } = boxUv(-56, tip ? 144 : 88, 56, 0, 56, side > 0)
            // each side of the membrane has its own texture, and nothing here is culled
            const gap = 0.02
            bones.push({
                name, parent: tip ? label + "Wing" : "base", pivot,
                cubes: [
                    { origin: [edge, pivot[1] - radius, pivot[2] - radius], size: [width, radius * 2, radius * 2], uv: bar },
                    { origin: [edge, pivot[1] - gap, pivot[2] + 2 * scale], size: [width, 2 * gap, width], uv: { up, down } },
                ],
            })
            const angle = (-side * 180) / Math.PI
            tracks[name] = tip
                ? { rotation: [0, 0, `${angle}*(math.sin(query.life_time*180+114.591559)+0.5)*0.75`] }
                : { rotation: ["-(0.125+math.cos(query.life_time*180)*0.2)*57.29578", angle * 0.75, `${angle}*(math.sin(query.life_time*180)+0.125)*0.8`] }
        }
    }
    const description = { identifier: "geometry.lunar_wings", texture_width: 256, texture_height: 256 }
    return {
        attached: "SHOULDER", lift: 1.5, controllers: [[{ anim: "main", plays_when: "1", ticks: 0 }]],
        animations: { main: { loop: true, bones: tracks } },
        models: [{ when: "1", geometry: { "minecraft:geometry": [{ description, bones }] } }],
    }
}

function compile() {
    const entries = catalog()
    const models = read(path.join(source, "_shared/models.full.json"))
    const particles = read(morphs)
    const programs = new Map()
    const counts = {}
    const count = (what) => (counts[what] = (counts[what] ?? 0) + 1)
    for (const line of fs.readFileSync(live, "utf8").trim().split("\n")) {
        const [id, , slot, digest, name, enabled] = line.trim().split("\t")
        if (enabled !== "t" || slot === "cape") continue
        const entry = entries.get(id)
        if (!entry) {
            console.log("No source for", id, name)
            continue
        }
        const files = unzip(fs.readFileSync(path.join(bundles, digest + ".zip")))
        let program
        try {
            if (slot === "pet") program = companion(entry, files)
            else if (entry.geckolib) program = gecko(entry, files)
            else if (files["model.obj"]) program = mesh(entry, models)
            else if (slot === "wings") program = dragonWings()
            else throw new Error("No authored model")
        } catch (error) {
            console.log("Kept as published:", id, slot, name, "-", error.message)
            count("kept as published")
            continue
        }
        if (particles[id]) {
            if (particles[id].cycleTimeTicks !== 60) throw new Error("Another cycle for " + name)
            program.particles = particles[id].morph
        }
        // Lunar leaves the cape of a player with a backpack out
        if (entry.category === "backpacks") program.cape = false
        count(program.mesh ? "mesh" : entry.geckolib ? (program.models ? "authored geometry" : "published geometry") : "legacy wings")
        const json = Buffer.from(JSON.stringify(program))
        programs.set(digest, zlib.gzipSync(json, { level: 9 }))
    }
    const out = []
    for (const digest of [...programs.keys()].sort()) {
        const payload = programs.get(digest)
        const size = Buffer.alloc(4)
        size.writeUInt32BE(payload.length)
        out.push(Buffer.from(digest, "hex"), size, payload)
    }
    fs.mkdirSync(output, { recursive: true })
    fs.writeFileSync(path.join(output, "controllers.bin"), Buffer.concat(out))
    for (const name of ["constants.molang", "functions.molang"]) {
        fs.copyFileSync(path.join(source, "_shared/molang", name), path.join(output, name))
    }
    console.log(programs.size, "programs", counts)
}

compile()
