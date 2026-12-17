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

void lunarCape() {
    vec3 N = normalize(normal);
    vec3 V = vec3(0.0, 0.0, 1.0);

    vec4 lunar = getImage(LunarLogo, cloakPosToUv(2.0, 5.0), cloakPosToUv(8.0, 1.0).x);
    float ndv = max(dot(N, V), 0.0);

    float viewTerm = pow(1.0 - ndv, 2.0) * 0.7 + pow(ndv, 1.2) * 0.6;

    vec2 diagDir = normalize(vec2(1.0, 0.7));
    float diagCoord = dot(uv, diagDir);

    float shimmer = TimeSeconds * 0.5;
    float film = diagCoord * 6.0
    + (ndv * 8.0)
    + shimmer;
    float t = 0.5 + 0.5 * cos(film);

    vec3 spectrum = 0.5 + 0.5 * cos(vec3(0.0, 2.094, 4.188) + film + lunar.a * 2.0);
    spectrum = pow(spectrum, vec3(0.85));

    vec3 holo = spectrum * viewTerm;

    vec3 baseColor = vec3(0.1);
    vec3 holoColor = 1.0 - holo;

    vec3 finalColor = holoColor;

    OUT_COLOR = vec4(finalColor, 1.0);
}
