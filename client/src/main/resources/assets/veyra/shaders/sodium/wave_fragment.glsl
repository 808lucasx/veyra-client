const float VEYRA_RING_GAIN = 0.6;
const float VEYRA_RING_WIDTH = 7.0;
const float VEYRA_RING_RAMP = 28.0;
const float VEYRA_WAVE_SPEED = 28.0;

vec4 veyra_lobbyReveal(vec4 color) {
    if (veyra_waveFront <= 0.0) {
        discard;
    }
    if (veyra_waveFront < VEYRA_RING_WIDTH) {
        float ring = 1.0 - clamp(veyra_waveFront / VEYRA_RING_WIDTH, 0.0, 1.0);
        ring *= smoothstep(VEYRA_RING_WIDTH, VEYRA_RING_WIDTH + VEYRA_RING_RAMP, u_PolyLobbyWave.x * VEYRA_WAVE_SPEED);
        vec3 tint = u_FogColor.rgb / max(max(u_FogColor.r, max(u_FogColor.g, u_FogColor.b)), 0.05);
        color.rgb += mix(tint, vec3(1.0), ring) * VEYRA_RING_GAIN * ring * ring;
    }
    return color;
}
