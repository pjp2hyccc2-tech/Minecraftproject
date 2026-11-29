// 共通のユニフォームと関数。色はすべてリニア空間で計算し、final で sRGB に戻す。

uniform float sunAngle;
uniform float rainStrength;
uniform float wetness;
uniform float frameTimeCounter;
uniform float nightVision;
uniform float blindness;
uniform float screenBrightness;
uniform float far;
uniform float near;
uniform float viewWidth;
uniform float viewHeight;
uniform int isEyeInWater;
uniform ivec2 eyeBrightnessSmooth;
uniform vec3 fogColor;
uniform vec3 skyColor;
uniform vec3 sunPosition;
uniform vec3 moonPosition;
uniform vec3 shadowLightPosition;
uniform vec3 upPosition;
uniform vec3 cameraPosition;
uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform mat4 gbufferProjection;
uniform mat4 gbufferProjectionInverse;
uniform mat4 shadowModelView;
uniform mat4 shadowModelViewInverse;
uniform mat4 shadowProjection;

const float PI = 3.14159265359;
const float TAU = 6.28318530718;

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec3 toLinear(vec3 c) {
    return pow(max(c, vec3(0.0)), vec3(2.2));
}

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float valueNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash12(i);
    float b = hash12(i + vec2(1.0, 0.0));
    float c = hash12(i + vec2(0.0, 1.0));
    float d = hash12(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

// 光源ブロック (たいまつ・コース照明など) の色
#if LAMP_COLOR == 0
const vec3 LAMP_TINT = vec3(1.00, 0.60, 0.30);
#elif LAMP_COLOR == 1
const vec3 LAMP_TINT = vec3(1.00, 0.87, 0.70);
#else
const vec3 LAMP_TINT = vec3(0.80, 0.91, 1.00);
#endif

// ------------------------------------------------------------------ 時刻

// 太陽の高さ (-1 = 真夜中, 0 = 日の出・日の入り, 1 = 正午)
float sunHeight() {
    return sin(sunAngle * TAU);
}

// 昼 = 1, 夜 = 0
float dayFactor() {
    return smoothstep(-0.12, 0.22, sunHeight());
}

// 朝焼け・夕焼けの強さ
float duskFactor() {
    return 1.0 - smoothstep(0.0, 0.42, abs(sunHeight()));
}

// 太陽 (夜は月) の直射光の色と、空からの環境光の色
void getLightColors(out vec3 sunCol, out vec3 ambCol) {
#ifdef OVERWORLD
    float h = sunHeight();
    float dusk = duskFactor();
    vec3 sunDay = mix(vec3(1.00, 0.95, 0.86) * 2.4, vec3(1.00, 0.50, 0.20) * 1.85, dusk * dusk);
    vec3 moon = vec3(0.30, 0.42, 0.72) * 0.30;
    sunCol = sunDay * smoothstep(0.0, 0.10, h) + moon * smoothstep(0.0, 0.10, -h);
    vec3 ambDay = mix(vec3(0.50, 0.64, 0.86) * 1.25, vec3(0.62, 0.50, 0.52) * 0.79, dusk);
    vec3 ambNight = vec3(0.10, 0.15, 0.28) * 0.60;
    ambCol = mix(ambNight, ambDay, dayFactor());
    // 雨の日は光が弱く、色が抜ける
    sunCol = mix(sunCol, vec3(luma(sunCol)) * 0.22, rainStrength * 0.88);
    ambCol = mix(ambCol, vec3(luma(ambCol)) * 0.92, rainStrength * 0.70);
#endif
#ifdef NETHER
    sunCol = vec3(0.0);
    ambCol = toLinear(fogColor) * 1.6 + vec3(0.17, 0.12, 0.10);
#endif
#ifdef END
    sunCol = vec3(0.0);
    ambCol = vec3(0.30, 0.25, 0.38);
#endif
}

// ------------------------------------------------------------------ 空

// viewDir: 視点から見た向き (ビュー空間・長さ 1)
vec3 getSky(vec3 viewDir) {
#ifdef OVERWORLD
    float cosUp = dot(viewDir, normalize(upPosition));
    float h = sunHeight();
    float day = dayFactor();
    float dusk = duskFactor();
    vec3 zenith = mix(vec3(0.010, 0.016, 0.045), vec3(0.15, 0.36, 0.84), day);
    vec3 horizon = mix(vec3(0.030, 0.045, 0.090), vec3(0.58, 0.76, 0.98), day);
    float toSun = max(dot(viewDir, normalize(sunPosition)), 0.0);
    // 夕焼け: 太陽のある側の地平線が赤く染まる
    horizon = mix(horizon, vec3(1.00, 0.48, 0.18), dusk * (0.30 + 0.70 * toSun * toSun * toSun) * 0.9);
    zenith = mix(zenith, vec3(0.20, 0.22, 0.48), dusk * 0.6);
    float t = 1.0 - max(cosUp, 0.0);
    vec3 sky = mix(zenith, horizon, t * t * t);
    sky = mix(sky, horizon * 0.85, 1.0 - smoothstep(-0.3, 0.0, cosUp));
    // 太陽のまわりのにじみ
    sky += vec3(1.00, 0.85, 0.60) * pow(toSun, 32.0) * 0.35 * smoothstep(-0.10, 0.10, h);
    // 雨雲
    vec3 overcast = vec3(0.40, 0.44, 0.50) * (0.07 + 0.93 * day);
    return mix(sky, overcast, rainStrength * 0.92);
#else
    return toLinear(fogColor);
#endif
}

// ------------------------------------------------------------------ 霧

vec3 applyFog(vec3 color, vec3 viewPos) {
    float dist = length(viewPos);
    vec3 dir = viewPos / max(dist, 0.0001);
    if (isEyeInWater == 1) {
        float f = 1.0 - exp(-dist * 0.07);
        return mix(color, toLinear(fogColor) * 0.8, f);
    }
    if (isEyeInWater == 2) {
        float f = 1.0 - exp(-dist * 0.9);
        return mix(color, vec3(2.4, 0.42, 0.06), f);
    }
    float f = dist / far;
#ifdef OVERWORLD
    float density = FOG_STRENGTH * (0.55 + 1.6 * rainStrength + 0.35 * duskFactor());
    float fog = 1.0 - exp(-pow(f * 1.08, 2.6) * density);
#else
    float fog = 1.0 - exp(-pow(f * 1.5, 1.6) * 1.6);
#endif
    // 描画距離の端はかならず空の色に溶かす
    fog = max(fog, smoothstep(0.86, 1.0, f));
    fog = clamp(fog + blindness, 0.0, 1.0);
    return mix(color, mix(getSky(dir), vec3(0.0), blindness), fog);
}
