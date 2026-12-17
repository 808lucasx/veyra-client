// Lunar's shader, unchanged but for the name of its main function

void lunarCape() {
    vec4 clip = PROJECTION_MAT * vec4(worldPos, 1.0);
    vec2 ndc = clip.xy / clip.w;
    vec2 screenUV = ndc * 0.5 + 0.5;

    OUT_COLOR = vec4(screenUV, 1.0, 1.0);
}
