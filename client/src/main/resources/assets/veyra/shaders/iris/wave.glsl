const float VEYRA_WAVE_WIDTH = 10.0;
const float VEYRA_WAVE_DEPTH = 4.0;
const float VEYRA_WAVE_CREST = 0.5;

float veyra_front(vec3 veyra_position) {
    if (veyra_LobbyWave == vec4(0.0)) {
        return 1.0;
    }
    float fromAim = max(dot(veyra_position.xz, veyra_LobbyWave.xy) - veyra_LobbyWave.z, 0.0);
    return veyra_LobbyWave.w - fromAim;
}

float veyra_lift(vec3 veyra_position) {
    if (veyra_LobbyWave == vec4(0.0)) {
        return 0.0;
    }
    float risen = clamp(veyra_front(veyra_position) / VEYRA_WAVE_WIDTH, 0.0, 1.0);
    float eased = risen * risen * (3.0 - 2.0 * risen);
    float crest = sin(risen * 3.14159) * VEYRA_WAVE_CREST;
    return (eased - 1.0) * VEYRA_WAVE_DEPTH + crest;
}
