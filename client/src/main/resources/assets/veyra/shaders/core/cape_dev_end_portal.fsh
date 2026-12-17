#version 330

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
uniform sampler2D Sampler1;

vec2 uv;
vec3 worldPos;
vec3 normal;
vec4 capeColor;

#define EndPortal Sampler0
#define LunarLogo Sampler1
#define SAMPLE texture
#define OUT_COLOR capeColor
#define PROJECTION_MAT ProjMat
#define OutSize vec2(1716.0, 1326.0)
#define TimeSeconds seconds
#define LunarPlusColor wearer.rgb
#define BiomeColor wearer.rgb
#define VelocitySmooth vec3(wearer.a * 8.0, 0.0, 0.0)

//? if >= 26.3 {
#include <veyra:cape_dev_end_portal.glsl>
//?} else {
/*#moj_import <veyra:cape_dev_end_portal.glsl>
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
