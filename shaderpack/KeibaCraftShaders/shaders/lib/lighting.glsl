// ライティング。太陽 (月) + 影、空からの環境光、光源ブロックの光を足し合わせる。

float gShadow = 1.0;          // 直前に計算した影 (水面のきらめきなどで使う)
vec3 gSunColor = vec3(0.0);   // 直前に計算した太陽 (月) の色

#ifdef SHADOW_SAMPLING
// lm: x = ブロックの明るさ, y = 空の明るさ (どちらも 0..1)
vec3 getLight(vec3 normalV, vec2 lm, vec3 viewPos) {
    vec3 sunCol;
    vec3 ambCol;
    getLightColors(sunCol, ambCol);
    vec3 light = vec3(0.0);
    float upDot = dot(normalV, normalize(upPosition));
#ifdef OVERWORLD
    float skyCurve = lm.y * lm.y;
    float NdotL = clamp(dot(normalV, normalize(shadowLightPosition)), 0.0, 1.0);
    float shadow = 0.0;
    if (NdotL > 0.001) {
    #ifdef SHADOWS
        vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
        vec3 normalW = mat3(gbufferModelViewInverse) * normalV;
        shadow = getShadow(playerPos, normalW, NdotL, lm.y);
    #else
        shadow = smoothstep(0.55, 0.92, lm.y);
    #endif
    }
    gShadow = shadow;
    gSunColor = sunCol;
    light += sunCol * NdotL * shadow;
    light += ambCol * (0.66 + 0.34 * upDot) * skyCurve;
    // 地面からの照り返し
    light += sunCol * 0.05 * skyCurve * (0.5 - 0.5 * upDot);
#else
    gShadow = 0.0;
    gSunColor = vec3(0.0);
    light += ambCol * (0.80 + 0.20 * upDot);
#endif
    // 光源ブロック: 近いほど急に明るくなる
    float b = lm.x;
    light += LAMP_TINT * LAMP_BRIGHTNESS * (b * b * b * 2.3 + b * sqrt(b) * 0.25);
    // まっ暗にはしない (ビデオ設定の「明るさ」と暗視のポーションに対応)
    light += vec3(0.012 + 0.035 * screenBrightness);
    light += vec3(0.55, 0.60, 0.55) * nightVision;
    return light;
}
#endif

// 法線がない描画 (パーティクルなど) 用
vec3 getLightSimple(vec2 lm) {
    vec3 sunCol;
    vec3 ambCol;
    getLightColors(sunCol, ambCol);
    vec3 light = vec3(0.0);
#ifdef OVERWORLD
    float skyCurve = lm.y * lm.y;
    light += (sunCol * 0.45 + ambCol) * skyCurve;
#else
    light += ambCol;
#endif
    float b = lm.x;
    light += LAMP_TINT * LAMP_BRIGHTNESS * (b * b * b * 2.3 + b * sqrt(b) * 0.25);
    light += vec3(0.010 + 0.035 * screenBrightness);
    light += vec3(0.55, 0.60, 0.55) * nightVision;
    return light;
}

vec2 fixLightmap(vec2 lmcoord) {
    return clamp((lmcoord - 0.03125) * 1.06667, 0.0, 1.0);
}
