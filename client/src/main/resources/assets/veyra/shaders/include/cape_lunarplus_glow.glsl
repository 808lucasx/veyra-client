// Lunar's shader, unchanged but for the name of its main function

void lunarCape()
{
    vec2 pixel = OutSize * uv;

    const float logoSize = 200.0;
    const float invLogoSize = 1.0 / 200.0;
    const float falloff = 1.0 / 30000.0;

    vec2 logoPos = vec2(80.0, 150.0);
    vec2 logoCenter = logoPos + vec2(100.0, 120.0);

    vec2 uvLogo = (pixel - logoPos) * invLogoSize;

    vec2 diff = pixel - logoCenter;
    float r = dot(diff * vec2(1.0, 0.70710678), diff * vec2(1.0, 0.70710678));

    float veloMul = clamp(dot(abs(VelocitySmooth), vec3(1.0)) * 0.125, 0.0, 1.0);

    vec3 glowColor = LunarPlusColor;

    float grey = dot(glowColor, vec3(0.21, 0.71, 0.07));

    float bgFalloff = 1.0 - clamp(r * falloff, 0.0, 1.0);
    float glowStrength = (0.1 + veloMul * (0.1 + (1.0 - grey) * 0.2));

    vec3 bgColor = glowColor * glowStrength * bgFalloff;

    vec2 logoMask = step(vec2(0.0), uvLogo) * step(uvLogo, vec2(1.0));
    float inside = logoMask.x * logoMask.y;

    vec4 lunarPixel = SAMPLE(LunarLogo, uvLogo) * inside;

    lunarPixel.rgb *= mix(lunarPixel.rgb, glowColor, veloMul);

    vec3 finalColor = mix(bgColor, lunarPixel.rgb, lunarPixel.a);

    OUT_COLOR = vec4(finalColor, 1.0);
}
