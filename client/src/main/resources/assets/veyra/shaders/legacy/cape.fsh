#version 120

uniform sampler2D Sampler2;
uniform vec2 OutSize;
uniform float TimeSeconds;
uniform vec3 VelocitySmooth;
uniform vec3 LunarPlusColor;
uniform vec3 BiomeColor;
uniform float Lightmap;
uniform int FogMode;

varying vec4 vertexColor;
varying vec2 lightCoord;
varying vec2 texCoord0;
varying vec3 viewPosition;
varying vec3 viewNormal;

vec2 uv;
vec3 worldPos;
vec3 normal;
vec4 capeColor;

#define SAMPLE texture2D
#define OUT_COLOR capeColor
#define PROJECTION_MAT gl_ProjectionMatrix

void lunarCape();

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
    color *= vertexColor;
    color.rgb *= mix(vec3(1.0), texture2D(Sampler2, lightCoord).rgb, Lightmap);
    if (FogMode != 0) {
        float distance = length(viewPosition);
        float clear = FogMode == 1 ? (gl_Fog.end - distance) * gl_Fog.scale : exp(-gl_Fog.density * distance);
        color.rgb = mix(gl_Fog.color.rgb, color.rgb, clamp(clear, 0.0, 1.0));
    }
    gl_FragColor = color;
}

