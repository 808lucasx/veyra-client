// Compiles Lunar's particle schemes into assets/veyra/lunar/particles.bin. The textures come with the bundles.
// Usage: node compile_particles.mjs <particles directory> <emotes.json> <cosmetic_morphs.json> <output>
import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'

const [source, emoteFile, itemFile, output] = process.argv.slice(2)
const read = file => JSON.parse(fs.readFileSync(file, 'utf8'))
const configuration = read(path.join(source, 'configuration.json'))
const { emotes } = read(emoteFile)
const items = Object.values(read(itemFile))

const schemes = {}
function scheme(name) {
    if (schemes[name]) return name
    const { description, curves, components } = read(path.join(source, 'schemes', name + '.particle.json')).particle_effect
    const { material, texture, bone } = description.basic_render_parameters
    const kept = {}
    for (const [key, value] of Object.entries(components)) {
        if (key.startsWith('blockbuster:')) {
            if (value.enabled) throw new Error(`${name} uses ${key}`)
            continue
        }
        if (key === 'minecraft:particle_motion_collision' && value.enabled === 0) continue
        kept[key.replace('minecraft:', '')] = value
    }
    schemes[name] = { material, texture, ...(bone && { bone }), ...(curves && { curves }), components: kept }
    return name
}

const effects = {}
function effect(name) {
    const entry = configuration[name]
    if (!entry) throw new Error('No effect ' + name)
    effects[name] ??= entry.morphs.map(({ morph, bone, start, length, fade_in, fade_out, translate, rotation, scale }) => {
        const [, particle] = morph.match(/Scheme:"(\w+)"/) ?? []
        const [, block] = morph.match(/Block:"(?:minecraft:)?(\w+)"/) ?? []
        if (!particle && !block) throw new Error('Unknown part ' + morph)
        return {
            ...(particle ? { scheme: scheme(particle) } : { block, fade: [fade_in, fade_out] }), bone, start, length,
            ...(translate?.some(v => v) && { translate }), ...(rotation?.some(v => v) && { rotation }), ...(scale?.some(v => v !== 1) && { scale }),
        }
    })
    return name
}

const played = {}
for (const { name, morph, particleEffect } of emotes) {
    if (morph) played[name] = { effect: effect(morph) }
    if (particleEffect) (played[name] ??= {}).stream = scheme(particleEffect)
}
for (const { morph } of items) effect(morph)
fs.writeFileSync(output, zlib.gzipSync(JSON.stringify({ schemes, effects, emotes: played }), { level: 9 }))
console.log(`${Object.keys(schemes).length} schemes, ${Object.keys(effects).length} effects, ${Object.keys(played).length} emotes, ${fs.statSync(output).size} bytes`)
console.log([...new Set(Object.values(schemes).map(s => s.texture))].sort().join('\n'))
