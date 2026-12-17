// Lunar's shader, unchanged but for the name of its main function

vec2 remapToOne(vec2 v, vec2 currentPos, vec2 currentSize) {
    return (v - currentPos) * (1.0 / currentSize);
}

vec4 getImage(sampler2D img, vec2 imagePos, float imageSize) {
    vec2 size = vec2(imageSize, imageSize * OutSize.x / OutSize.y);
    vec2 otherCorner = imagePos + size;
    if (uv.x < imagePos.x || uv.y < imagePos.y || uv.x > otherCorner.x || uv.y > otherCorner.y) {
        return vec4(0);
    }

    return SAMPLE(img, remapToOne(uv, imagePos, size));
}

vec2 cloakPosToUv(float x, float y) {
    return vec2(x / 22.0, y / 17.0);
}

vec2 rotate(vec2 uv, float a) {
    float s = sin(a);
    float c = cos(a);
    // Create rotation matrix and multiply by vec2
    return mat2(c, -s, s, c) * uv;
}

vec3 hash(vec2 p) {
    return fract(sin(vec3(
        dot(p, vec2(127.1, 311.7)),
        dot(p, vec2(269.5, 183.3)),
        dot(p, vec2(419.2, 371.9))
    )) * 43758.5453);
}

const vec3 clrs[3] = vec3[](
    vec3(0.10196, 0.54117, 0.60000),
    vec3(0.48235, 0.44705, 0.69803),
    vec3(0.29411, 0.56862, 0.51372)
);

void lunarCape() {
    vec4 clip = PROJECTION_MAT * vec4(worldPos, 1.0);
    vec2 ndc = clip.xy / clip.w;
    vec2 screenUV = ndc * 0.5 + 0.5;

    vec4 lunar = getImage(LunarLogo, cloakPosToUv(2.0, 4.5), cloakPosToUv(8.0, 1.0).x);
    vec3 col = vec3(0.0156863, 0.0470588, 0.0823529) * (1.0 + 1.5 * lunar.a);

    for (int i = 1; i < 16; i++) {
        int fi = 16 - i;
        vec2 move = vec2(0.0, TimeSeconds * 0.01);
        vec2 uuv = rotate(screenUV, float(fi) * hash(vec2(i, 0.19343493)).x);

        uuv = mod(uuv * float(i) * 0.8 + move, 1.0);

        vec4 tex = SAMPLE(EndPortal, uuv);
        col += tex.xyz * clrs[int(mod(float(i), 3.0))] * (1.0 - float(i) / 16.0);
    }

    OUT_COLOR = vec4(col, 1.0);
}
