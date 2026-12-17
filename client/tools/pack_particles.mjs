// Adds the textures of Lunar's particles to published bundles, which the client draws with the schemes in particles.bin.
// Usage: node pack_particles.mjs PARTICLES.bin TEXTURES OUTPUT (emote|effect):NAME=BUNDLE.zip...
// TEXTURES holds Lunar's textures as PNG. OUTPUT gets the new archives under the names of the old ones.
import fs from 'node:fs'
import path from 'node:path'
import zlib from 'node:zlib'
import { pathToFileURL } from 'node:url'

export function unzip(bytes) {
    let end = bytes.length - 22
    while (bytes.readUInt32LE(end) !== 0x06054b50) end--
    const files = {}
    let at = bytes.readUInt32LE(end + 16)
    for (let left = bytes.readUInt16LE(end + 10); left > 0; left--) {
        const [name, extra, comment] = [28, 30, 32].map(o => bytes.readUInt16LE(at + o))
        const local = bytes.readUInt32LE(at + 42)
        const start = local + 30 + bytes.readUInt16LE(local + 26) + bytes.readUInt16LE(local + 28)
        const data = bytes.subarray(start, start + bytes.readUInt32LE(at + 20))
        files[bytes.toString('utf8', at + 46, at + 46 + name)] = bytes.readUInt16LE(at + 10) ? zlib.inflateRawSync(data) : data
        at += 46 + name + extra + comment
    }
    return files
}

/** The same files always give the same archive. */
export function zip(files) {
    const parts = [], directory = []
    let at = 0
    for (const name of Object.keys(files).sort()) {
        if (name.endsWith('/')) continue
        const bytes = files[name], packed = zlib.deflateRawSync(bytes, { level: 9 }), title = Buffer.from(name)
        const header = Buffer.alloc(26)
        header.writeUInt16LE(20, 0)
        header.writeUInt16LE(0x800, 2)
        header.writeUInt16LE(8, 4)
        header.writeUInt16LE(0x21, 8)
        header.writeUInt32LE(zlib.crc32(bytes), 10)
        header.writeUInt32LE(packed.length, 14)
        header.writeUInt32LE(bytes.length, 18)
        header.writeUInt16LE(title.length, 22)
        parts.push(Buffer.from('PK\x03\x04'), header, title, packed)
        const tail = Buffer.alloc(14)
        tail.writeUInt32LE(at, 10)
        directory.push(Buffer.from('PK\x01\x02\x14\x00'), header, tail, title)
        at += 30 + title.length + packed.length
    }
    const list = Buffer.concat(directory), end = Buffer.alloc(22)
    end.write('PK\x05\x06', 'latin1')
    end.writeUInt16LE(parts.length / 4, 8)
    end.writeUInt16LE(parts.length / 4, 10)
    end.writeUInt32LE(list.length, 12)
    end.writeUInt32LE(at, 16)
    return Buffer.concat([...parts, list, end])
}

/** The files with the textures that the emote or effect needs, by their names in a bundle. */
export function textures(library, folder, kind, name) {
    const emote = kind === 'emote' ? library.emotes[name] : { effect: name }
    if (!emote) throw new Error('No particles for ' + name)
    const schemes = (library.effects[emote.effect] ?? []).map(part => part.scheme).filter(Boolean)
    if (emote.stream) schemes.push(emote.stream)
    const files = {}
    for (const scheme of schemes) {
        const texture = library.schemes[scheme].texture
        if (texture.startsWith('minecraft:')) continue
        const file = texture.split('/').pop()
        const title = texture.includes(':') ? file.replace(/\.\w+$/, '') : 'default_' + file
        files[`veyra_particles/${title}.png`] = fs.readFileSync(path.join(folder, title + '.png'))
    }
    return files
}

if (import.meta.url === pathToFileURL(process.argv[1]).href) {
    const [packed, folder, output, ...bundles] = process.argv.slice(2)
    const library = JSON.parse(zlib.gunzipSync(fs.readFileSync(packed)))
    fs.mkdirSync(output, { recursive: true })
    for (const entry of bundles) {
        const [, kind, name, bundle] = entry.match(/^(emote|effect):(\w+)=(.+)$/)
        const added = textures(library, folder, kind, name)
        const out = path.join(output, path.basename(bundle))
        fs.writeFileSync(out, zip({ ...unzip(fs.readFileSync(bundle)), ...added }))
        console.log(name, Object.keys(added).join(' ') || 'only needs the game', fs.statSync(out).size)
    }
}
