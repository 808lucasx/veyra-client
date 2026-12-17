// Lunar's shader, unchanged but for the name of its main function

const vec2 FACE_MIN = vec2( 1.0 / 22.0,  1.0 / 16.0);
const vec2 FACE_MAX = vec2(11.0 / 22.0, 16.0 / 16.0);

const float SPACING = 0.20;
const float BAR_GAP = 0.80;
const float DEPTH_FADE = 0.98;

vec3 hsv2rgb(vec3 c)
{
    vec4 K = vec4(1.0, 2.0 / 3.0, 1.0 / 3.0, 3.0);
    vec3 p = abs(fract(c.xxx + K.xyz) * 6.0 - K.www);
    return c.z * mix(K.xxx, clamp(p - K.xxx, 0.0, 1.0), c.y);
}


vec3 tunnelColor(float depthNorm) {
    return hsv2rgb(vec3(depthNorm - TimeSeconds * 0.05, 1.0, 1.0));
}

void lunarCape() {
    vec3 dPdx = dFdx(worldPos);
    vec3 dPdy = dFdy(worldPos);
    vec2 dUx  = dFdx(uv);
    vec2 dUy  = dFdy(uv);

    if (uv.x < FACE_MIN.x || uv.x > FACE_MAX.x ||
    uv.y < FACE_MIN.y || uv.y > FACE_MAX.y) {
        OUT_COLOR = vec4(0.0, 0.0, 0.0, 1.0);
        return;
    }

    vec2 fp = (uv - FACE_MIN) / (FACE_MAX - FACE_MIN);
    vec2 f  = fp * 2.0 - 1.0;

    vec3 N = normalize(normal);
    vec3 V = normalize(-worldPos);
    if (dot(N, V) < 0.0) N = -N;

    float det = dUx.x * dUy.y - dUx.y * dUy.x;
    vec3 T = (dUy.y * dPdx - dUx.y * dPdy) / det;
    vec3 B = (dUx.x * dPdy - dUy.x * dPdx) / det;
    T = normalize(T - N * dot(N, T));
    B = B - N * dot(N, B) - T * dot(T, B);
    B = normalize(B);

    vec3 rdView = -V;
    vec3 rd = normalize(vec3(dot(rdView, T), dot(rdView, B), dot(rdView, -N)));
    vec3 ro = vec3(f, 0.0);
    if (rd.z < 1e-4) rd.z = 1e-4;

    float tx = 1e9, ty = 1e9;
    if (abs(rd.x) > 1e-5) tx = ((rd.x > 0.0 ? 1.0 : -1.0) - ro.x) / rd.x;
    if (abs(rd.y) > 1e-5) ty = ((rd.y > 0.0 ? 1.0 : -1.0) - ro.y) / rd.y;
    float t = min(tx, ty);
    bool wallX = tx < ty;
    float z = min(rd.z * t, 40.0);

    float ph  = z / SPACING;
    float fr  = fract(ph);
    float bar = smoothstep(0.0, BAR_GAP, fr) * smoothstep(0.0, BAR_GAP, 1.0 - fr);
    bar = 1.0 - bar;

    float fade  = exp(-z * DEPTH_FADE);
    float shade = wallX ? (rd.x > 0.0 ? 1.00 : 0.85)
    : (rd.y > 0.0 ? 0.92 : 0.78);

    vec3 col = tunnelColor(clamp(z * 0.12, 0.0, 1.0));

    vec3 c  = col * bar * shade * fade;
    c += col * pow(bar, 4.0) * fade * 0.5;
    c += col * fade * 0.06;
    c += vec3(1.0) * pow(bar, 10.0) * fade * 0.15;

    c = clamp(c, 0.0, 1.0);
    OUT_COLOR = vec4(c, 1.0);
}
