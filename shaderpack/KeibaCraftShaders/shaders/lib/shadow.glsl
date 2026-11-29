// 影 (シャドウマップ)。プレイヤーの近くほど細かくなるように歪ませてある。

float shadowDistortFactor(vec2 p) {
    return (1.0 - SHADOW_MAP_BIAS) + length(p) * SHADOW_MAP_BIAS;
}

vec3 shadowDistort(vec3 clipPos) {
    return vec3(clipPos.xy / shadowDistortFactor(clipPos.xy), clipPos.z * SHADOW_DEPTH_SCALE);
}

#ifdef SHADOW_SAMPLING
uniform sampler2D shadowtex1;

const vec2 SHADOW_TAPS[8] = vec2[8](
    vec2(-0.613, 0.617), vec2(0.170, -0.040), vec2(-0.299, 0.791), vec2(0.645, 0.493),
    vec2(-0.651, -0.717), vec2(0.421, -0.027), vec2(-0.817, 0.352), vec2(0.185, -0.893));

// playerPos: カメラを中心としたワールド座標 / normalW: ワールド空間の法線
// 戻り値: 1 = 日なた, 0 = 影
float getShadow(vec3 playerPos, vec3 normalW, float NdotL, float skyLight) {
    float dist = length(playerPos);
    // 影の届かない遠くは、空の明るさ (天空光) で代用する
    float fallback = smoothstep(0.55, 0.92, skyLight);
    float fade = smoothstep(shadowDistance * 0.80, shadowDistance * 0.97, dist);
    if (fade >= 1.0) return fallback;

    float texelWorld = 2.0 * shadowDistance / float(shadowMapResolution);
    float approx = (1.0 - SHADOW_MAP_BIAS) + (dist / shadowDistance) * SHADOW_MAP_BIAS;
    // 面から少し浮かせて、影のちらつきを防ぐ
    vec3 pos = playerPos + normalW * (0.025 + texelWorld * approx * (1.2 + 1.6 * (1.0 - NdotL)));
    vec4 clip = shadowProjection * (shadowModelView * vec4(pos, 1.0));
    float df = shadowDistortFactor(clip.xy);
    vec3 s = vec3(clip.xy / df, clip.z * SHADOW_DEPTH_SCALE) * 0.5 + 0.5;
    if (s.x <= 0.0 || s.x >= 1.0 || s.y <= 0.0 || s.y >= 1.0 || s.z >= 1.0) return fallback;
#if SHADOW_FILTER == 0
    float soft = 0.0;
#elif SHADOW_FILTER == 1
    float soft = 0.045;
#else
    float soft = 0.085;
#endif
    // 光が斜めに当たる面ほど、深度のずれを大きく見込む
    float slope = sqrt(max(1.0 - NdotL * NdotL, 0.0)) / max(NdotL, 0.08);
    float depthPerBlock = abs(shadowProjection[2][2]) * SHADOW_DEPTH_SCALE * 0.5;
    float bias = 0.00006 + (texelWorld * approx * 0.8 + soft) * min(slope, 10.0) * depthPerBlock;
    float lit;
#if SHADOW_FILTER == 0
    lit = step(s.z - bias, texture2D(shadowtex1, s.xy).r);
#else
    float texel = 1.0 / float(shadowMapResolution);
    float radius = max(texel, soft / (2.0 * shadowDistance) / df);
    float ang = hash12(gl_FragCoord.xy) * TAU;
    vec2 rx = vec2(cos(ang), sin(ang)) * radius;
    vec2 ry = vec2(-rx.y, rx.x);
    lit = 0.0;
    for (int i = 0; i < 8; i++) {
        vec2 o = rx * SHADOW_TAPS[i].x + ry * SHADOW_TAPS[i].y;
        lit += step(s.z - bias, texture2D(shadowtex1, s.xy + o).r);
    }
    lit *= 0.125;
#endif
    return mix(lit, fallback, fade);
}
#endif
