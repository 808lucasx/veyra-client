// Lunar's shader, unchanged but for the name of its main function

void lunarCape() {
    vec4 l = SAMPLE(Leaves, uv);
    OUT_COLOR = vec4(l.xyz * BiomeColor, l.a);
}
