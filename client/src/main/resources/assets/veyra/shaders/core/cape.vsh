#version 330

//? if >= 26.3 {
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec4 lightMapColor;
layout(location = 4) out vec2 texCoord0;
layout(location = 5) out vec3 viewPosition;
layout(location = 6) out vec3 viewNormal;
layout(location = 7) out vec4 wearer;
layout(location = 8) out float seconds;
//?} else {
/*//? if >= 1.21.8 {
#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
//?} else {
/^#moj_import <light.glsl>
#moj_import <fog.glsl>
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
^///?}
//? if >= 26.1 {
/^#moj_import <minecraft:sample_lightmap.glsl>
^///?}

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;

out float sphericalVertexDistance;
out float cylindricalVertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec2 texCoord0;
out vec3 viewPosition;
out vec3 viewNormal;
out vec4 wearer;
out float seconds;
*///?}

void main() {
    vec4 eye = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * eye;
    viewPosition = eye.xyz;
    viewNormal = mat3(ModelViewMat) * Normal;
    //? if >= 1.21.8 {
    sphericalVertexDistance = fog_spherical_distance(Position);
    cylindricalVertexDistance = fog_cylindrical_distance(Position);
    //?} else {
    /*sphericalVertexDistance = fog_distance(Position, FogShape);
    cylindricalVertexDistance = 0.0;
    *///?}
    vertexColor = minecraft_mix_light(Light0_Direction, Light1_Direction, Normal, Color);
    //? if >= 26.1 {
    lightMapColor = sample_lightmap(Sampler2, UV2);
    //?} else {
    /*lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
    *///?}
    // the texture holds 22x17 of the 64x32 layout the cape model is mapped to
    texCoord0 = UV0 * vec2(64.0 / 22.0, 32.0 / 17.0);

    // CapeShaders sends the shader's inputs in place of the overlay
    ivec2 data = UV1 & 0xFFFF;
    wearer = vec4(data.x & 255, data.x >> 8, data.y & 255, data.y >> 8) / 255.0;
    seconds = float(data.y) * 65.536 + float(data.x) * 0.001;
}
