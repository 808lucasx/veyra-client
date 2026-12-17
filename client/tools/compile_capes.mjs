// Wraps the fragment shaders of Lunar's shader capes for the client's pipelines. The shaders themselves stay as they are.
// Usage: node compile_capes.mjs SHADER_TEXTURES.json SHADERS OUTPUT
// SHADER_TEXTURES.json is Lunar's index, SHADERS holds its .fsh files (in any folder), OUTPUT is assets/veyra/shaders.
import fs from "node:fs"
import path from "node:path"

const [index, shaders, output] = process.argv.slice(2)
if (!output) throw new Error("Usage: node compile_capes.mjs SHADER_TEXTURES.json SHADERS OUTPUT")
const sources = new Map(fs.readdirSync(shaders, { recursive: true }).filter(file => file.endsWith(".fsh")).map(file => [path.basename(file, ".fsh"), path.join(shaders, file)]))
for (const folder of ["include", "core", "effect/core"]) fs.mkdirSync(path.join(output, folder), { recursive: true })

const matrix = name => ({ name, type: "matrix4x4", count: 16, values: [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1] })
const floats = (name, ...values) => ({ name, type: "float", count: values.length, values })

const fragment = (name, width, height, samplers) => `#version 330

//? if >= 26.3 {
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec4 lightMapColor;
layout(location = 4) in vec2 texCoord0;
layout(location = 5) in vec3 viewPosition;
layout(location = 6) in vec3 viewNormal;
layout(location = 7) in vec4 wearer;
layout(location = 8) in float seconds;

layout(location = 0) out vec4 fragColor;
//?} else {
/*//? if >= 1.21.8 {
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
//?} else {
/^#moj_import <fog.glsl>
uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform mat4 ProjMat;
^///?}

in float sphericalVertexDistance;
in float cylindricalVertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec2 texCoord0;
in vec3 viewPosition;
in vec3 viewNormal;
in vec4 wearer;
in float seconds;

out vec4 fragColor;
*///?}

uniform sampler2D Sampler0;
${samplers.length > 1 ? "uniform sampler2D Sampler1;\n" : ""}
vec2 uv;
vec3 worldPos;
vec3 normal;
vec4 capeColor;

${samplers.map((sampler, i) => `#define ${sampler} Sampler${i}\n`).join("")}#define SAMPLE texture
#define OUT_COLOR capeColor
#define PROJECTION_MAT ProjMat
#define OutSize vec2(${width}.0, ${height}.0)
#define TimeSeconds seconds
#define LunarPlusColor wearer.rgb
#define BiomeColor wearer.rgb
#define VelocitySmooth vec3(wearer.a * 8.0, 0.0, 0.0)

//? if >= 26.3 {
#include <veyra:cape_${name}.glsl>
//?} else {
/*#moj_import <veyra:cape_${name}.glsl>
*///?}

void main() {
    uv = (floor(texCoord0 * OutSize) + 0.5) / OutSize;
    worldPos = viewPosition;
    normal = normalize(viewNormal);
    lunarCape();
    vec4 color = capeColor;
    if (color.a < 0.1) {
        discard;
    }
    color.rgb = clamp(color.rgb, 0.0, 1.0);
    color *= vertexColor * ColorModulator * lightMapColor;
    //? if >= 1.21.8 {
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
    //?} else {
    /*fragColor = linear_fog(color, sphericalVertexDistance, FogStart, FogEnd, FogColor);
    *///?}
}
`

for (const [texture, shader] of Object.entries(JSON.parse(fs.readFileSync(index, "utf8")))) {
    const name = path.basename(shader.fragment.value, ".fsh")
    const body = fs.readFileSync(sources.get(name), "utf8").replace(/\r\n/g, "\n")
    if (body.split("void main()").length !== 2) throw new Error("Unexpected shader " + name)
    const marked = body.replace(/^(?:\/\/)?LUNAR-SHADER-DEFINITION-MARKER\n/, "// Lunar's shader, unchanged but for the name of its main function\n")
    fs.writeFileSync(path.join(output, "include", `cape_${name}.glsl`), marked.replace("void main()", "void lunarCape()").trimEnd() + "\n")
    const samplers = Object.keys(shader.samplers ?? {})
    fs.writeFileSync(path.join(output, "core", `cape_${name}.fsh`), fragment(name, shader.renderWidth, shader.renderHeight, samplers))
    fs.writeFileSync(path.join(output, "effect/core", `cape_${name}.json`), JSON.stringify({
        vertex: "veyra:cape",
        fragment: "veyra:cape_" + name,
        samplers: [{ name: "Sampler0" }, ...(samplers.length > 1 ? [{ name: "Sampler1" }] : []), { name: "Sampler2" }],
        uniforms: [
            matrix("ModelViewMat"), matrix("ProjMat"), floats("ColorModulator", 1, 1, 1, 1),
            floats("Light0_Direction", 0, 0, 0), floats("Light1_Direction", 0, 0, 0),
            floats("FogStart", 0), floats("FogEnd", 1), floats("FogColor", 0, 0, 0, 0),
            { name: "FogShape", type: "int", count: 1, values: [0] },
        ],
    }, null, 2) + "\n")
    console.log(name, shader.renderWidth, shader.renderHeight, samplers.join(" "), (shader.uniforms ?? []).join(" "), path.basename(texture))
}
