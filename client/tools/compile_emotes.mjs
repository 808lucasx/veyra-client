// Compiles Lunar's emote library into assets/veyra/lunar/emotes.bin: the jointed player body and the
// movement of its bones and of those its props hang from. The bundles only carry the six rigid parts of the vanilla
// model, and their props move in straight lines between ticks.
// Usage: node compile_emotes.mjs <emotes.json> <models directory> <output>
import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'

const [catalogue, models, output] = process.argv.slice(2)
const BONES = ['anchor', 'body', 'low_body', 'head', 'left_arm', 'low_left_arm', 'low_left_arm.end', 'right_arm',
    'low_right_arm', 'low_right_arm.end', 'right_leg', 'low_leg_right', 'left_leg', 'low_left_leg',
    // only carry particles
    'low_left_arm.item', 'low_right_arm.item', 'misc_bone_1', 'misc_bone_2', 'misc_bone_3', 'misc_gbone_1', 'misc_gbone_2', 'misc_gbone_3']
const KINDS = ['location', 'rotation', 'scale']
// steps the values are stored in, and the error a dropped key may cause
const STEP = 1 / 20000
const TOLERANCE = 1 / 8000

function read(file) {
    const out = { bones: new Map(), meshes: {}, actions: {} }
    const v = [], vt = [], vn = []
    let faces, action, bone, keys
    for (const line of fs.readFileSync(file, 'utf8').split('\n')) {
        const p = line.trim().split(/\s+/)
        switch (p[0]) {
            case 'arm_bone': {
                const raw = line.trim().split(' ')
                out.bones.set(raw[1], { parent: raw[2], rest: raw.slice(6, 22).map(Number) })
                break
            }
            case 'o': out.meshes[p[1]] = { v, vt, vn, faces: faces = [] }; break
            case 'v': v.push({ at: p.slice(1, 4).map(Number), weights: [] }); break
            case 'vw': v.at(-1).weights.push([p[1], +p[2]]); break
            case 'vt': vt.push([+p[1], 1 - p[2]]); break
            case 'vn': vn.push(p.slice(1, 4).map(Number)); break
            case 'f': faces.push(p.slice(1, 4).map(c => c.split('/').map(i => i - 1))); break
            case 'an': action = out.actions[p[1]] ??= {}; break
            case 'ao': bone = action[p[1]] ??= {}; break
            case 'ag': keys = bone[p[1] + p[2]] = []; break
            case 'kf': {
                const [f, value] = [+p[1], +p[2]]
                keys.push([f, value, p[3], +(p[4] ?? f), +(p[5] ?? 0), +(p[6] ?? f), +(p[7] ?? 0)])
            }
        }
    }
    return out
}

const bezier = (a, b, c, d, t) => (1 - t) ** 3 * a + 3 * (1 - t) ** 2 * t * b + 3 * (1 - t) * t * t * c + t ** 3 * d

function value(keys, frame) {
    if (frame <= keys[0][0]) return keys[0][1]
    if (frame >= keys.at(-1)[0]) return keys.at(-1)[1]
    let i = 0
    while (keys[i + 1][0] < frame) i++
    const [a, b] = [keys[i], keys[i + 1]]
    if (a[2] === 'CONSTANT') return a[1]
    if (a[2] === 'LINEAR') return a[1] + (b[1] - a[1]) * (frame - a[0]) / (b[0] - a[0])
    let lo = 0, hi = 1, t = .5
    for (let n = 0; n < 30; n++) {
        t = (lo + hi) / 2
        if (bezier(a[0], a[5], b[3], b[0], t) < frame) lo = t; else hi = t
    }
    return bezier(a[1], a[6], b[4], b[1], t)
}

let bytes = []
const byte = n => bytes.push(n & 255)
const uint = n => { while (n > 127) { byte(n & 127 | 128); n = Math.floor(n / 128) } byte(n) }
const int = n => uint(n < 0 ? -n * 2 - 1 : n * 2)
const float = n => bytes.push(...new Uint8Array(new Float32Array([n]).buffer))
const text = s => { const b = Buffer.from(s); uint(b.length); bytes.push(...b) }

const wide = read(path.join(models, 'entity/default.bobj'))
const slim = read(path.join(models, 'entity/slim.bobj'))

const { emotes, meshes: looks } = JSON.parse(fs.readFileSync(catalogue, 'utf8'))
const walk = dir => fs.readdirSync(dir, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(dir, e.name)) : [path.join(dir, e.name)])
const props = {}
for (const file of walk(models).filter(f => /props[^/\\]*\.bobj$/.test(f)).sort()) {
    const { bones, meshes } = read(file)
    Object.assign(props, meshes)
    for (const [name, bone] of bones) if (!wide.bones.has(name)) wide.bones.set(name, bone)
}

/** The frames of the sheet a prop's texture is, and how many ticks each stays. */
function sheet(name) {
    if (!looks[name]?.animated_texture) return [1, 1]
    const file = path.join(models, '../textures', path.basename(looks[name].texture))
    const { animation } = JSON.parse(fs.readFileSync(file + '.mcmeta', 'utf8'))
    const bytes = fs.readFileSync(file)
    if (bytes.toString('latin1', 12, 16) !== 'VP8L') throw new Error('Cannot read the size of ' + file)
    const size = bytes.readUInt32LE(21)
    const [width, height] = [(size & 0x3fff) + 1, (size >>> 14 & 0x3fff) + 1]
    return [height / (animation.height ?? width), animation.frametime ?? 1]
}

/** What an emote holds, in the order import_actions.py numbers the parts of its props: bone, first frame and texture frame. */
function parts(emote) {
    const list = []
    for (const { name, show_at: show } of emote.meshes ?? []) {
        const { v, faces } = props[name]
        const bones = new Set(faces.map(face => {
            const held = new Set(face.flatMap(([i]) => v[i].weights.filter(([, w]) => w > 0).map(([bone]) => bone)))
            if (held.size !== 1) throw new Error(name + ' bends')
            return [...held][0]
        }))
        const [count, ticks] = sheet(name)
        for (let index = 0; index < count; index++) for (const bone of bones) list.push({ bone, show, index, count, ticks })
    }
    return list
}

// a bone comes after the one that carries it
function need(name) {
    if (!name || BONES.includes(name)) return
    need(wide.bones.get(name).parent)
    BONES.push(name)
}
for (const emote of emotes) for (const { bone } of parts(emote)) need(bone)

uint(BONES.length)
for (const name of BONES) {
    const bone = wide.bones.get(name)
    text(name)
    uint(BONES.indexOf(bone.parent) + 1)
    bone.rest.forEach(float)
}

function body({ meshes: { body: { v, vt, vn, faces } } }) {
    const vertices = new Map(), corners = []
    for (const [p, t, n] of faces.flat()) {
        const key = [...v[p].at, ...v[p].weights.flat(), ...vt[t], ...vn[n]].join()
        if (!vertices.has(key)) vertices.set(key, { id: vertices.size, p: v[p], t: vt[t], n: vn[n] })
        corners.push(vertices.get(key).id)
    }
    uint(vertices.size)
    for (const { p, t, n } of vertices.values()) {
        ;[...p.at, ...t, ...n].forEach(float)
        const weights = p.weights.filter(([name, w]) => w > 0 && BONES.includes(name))
        const lost = p.weights.find(([name, w]) => w > 0 && !BONES.includes(name))
        if (lost) throw new Error('Unknown bone ' + lost)
        uint(weights.length)
        for (const [name, w] of weights) { uint(BONES.indexOf(name)); float(w) }
    }
    // two triangles that share their diagonal become one quad
    const tris = [], quads = []
    for (let i = 0; i < corners.length; i += 3) tris.push(corners.slice(i, i + 3))
    const open = new Map()
    for (const tri of tris) {
        let found
        for (let k = 0; k < 3 && !found; k++) {
            const [a, b, c] = [tri[k], tri[(k + 1) % 3], tri[(k + 2) % 3]]
            const other = open.get(b + ',' + a)
            if (other) { found = true; other.quad.splice(0, 4, a, other.tip, b, c); for (const e of other.edges) open.delete(e) }
        }
        if (found) continue
        const quad = [...tri, tri[2]], edges = []
        for (let k = 0; k < 3; k++) {
            const e = tri[k] + ',' + tri[(k + 1) % 3]
            edges.push(e)
            open.set(e, { quad, tip: tri[(k + 2) % 3], edges })
        }
        quads.push(quad)
    }
    uint(quads.length)
    quads.flat().forEach(uint)
    return [vertices.size, tris.length, quads.length]
}
console.log('Body (vertices, triangles, quads):', body(wide), body(slim))

const actions = {}
for (const file of walk(models).filter(f => /actions[^/\\]*\.bobj$/.test(f)).sort()) Object.assign(actions, read(file).actions)
let worst = 0, kept = 0
uint(emotes.length)
for (const emote of emotes) {
    const action = actions['emote_' + emote.name]
    if (!action) throw new Error('No action for ' + emote.name)
    text(emote.name)
    uint(emote.duration)
    byte((emote.looping ? 1 : 0) | (emote.renderCloak === false ? 2 : 0))
    const held = parts(emote)
    uint(held.length)
    for (const { bone, show, index, count, ticks } of held) [BONES.indexOf(bone), show, index, count, ticks].forEach(uint)
    const header = bytes
    bytes = []
    for (const name of BONES) for (const kind of KINDS) for (const axis of [0, 1, 2]) {
        const keys = action[name]?.[kind + axis] ?? []
        if (!keys.length) { uint(0); continue }
        const at = (f, before) => value(keys, before ? f - 1e-4 : f)
        const ends = Array.from({ length: emote.duration + 1 }, (_, f) => [Math.round(at(f, true) / STEP), Math.round(at(f) / STEP)])
        const between = ends.map((_, f) => [.25, .5, .75].map(d => at(f + d)))
        const fits = (a, b) => {
            const [from, to] = [ends[a][1] * STEP, ends[b][0] * STEP]
            for (let f = a; f < b; f++) {
                const line = x => from + (to - from) * (x - a) / (b - a)
                if (f > a && (ends[f][0] !== ends[f][1] || Math.abs(line(f) - ends[f][1] * STEP) > TOLERANCE)) return false
                if (b > a + 1 && between[f].some((v, i) => Math.abs(line(f + (i + 1) / 4) - v) > TOLERANCE)) return false
            }
            return true
        }
        const picked = [0]
        while (picked.at(-1) < emote.duration) {
            const a = picked.at(-1)
            let b = a + 1, step = 1
            while (b + step <= emote.duration && fits(a, b + step)) { b += step; step *= 2 }
            for (; step >= 1; step >>= 1) if (b + step <= emote.duration && fits(a, b + step)) b += step
            picked.push(b)
            for (let f = a; f < b; f++) between[f].forEach((v, i) => {
                worst = Math.max(worst, Math.abs(v - (ends[a][1] + (ends[b][0] - ends[a][1]) * (f + (i + 1) / 4 - a) / (b - a)) * STEP))
            })
        }
        kept += picked.length
        uint(picked.length)
        let frame = 0, last = 0
        for (const f of picked) {
            // a jump is stored as the value it leaves followed by the one it lands on
            const [before, after] = ends[f]
            uint((f - frame) * 2 + (before === after ? 0 : 1))
            int(before - last)
            if (before !== after) int(after - before)
            frame = f
            last = after
        }
    }
    const tracks = bytes
    bytes = header
    uint(tracks.length)
    for (const b of tracks) bytes.push(b)
}
fs.writeFileSync(output, zlib.gzipSync(Buffer.from(bytes), { level: 9 }))
console.log(`${emotes.length} emotes, ${kept} keys, worst error between frames ${worst.toFixed(4)}, ${fs.statSync(output).size} bytes`)
