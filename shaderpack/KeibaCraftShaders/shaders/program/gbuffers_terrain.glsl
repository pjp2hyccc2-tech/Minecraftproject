// 地形 (ブロック)。gbuffers_terrain / gbuffers_block / gbuffers_damagedblock などで使う。
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 normal;
varying vec3 viewPos;
varying float blockId;

#ifdef VSH
#include "/lib/waving.glsl"

attribute vec4 mc_Entity;
attribute vec4 mc_midTexCoord;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;
    blockId = mc_Entity.x;
    normal = normalize(gl_NormalMatrix * gl_Normal);

    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    vec4 player = gbufferModelViewInverse * view;
    bool top = gl_MultiTexCoord0.t < mc_midTexCoord.t;
    float sky = clamp((lmcoord.y - 0.03125) * 1.06667, 0.0, 1.0);
    player.xyz += waveVertex(player.xyz + cameraPosition, blockId, top, sky);
    view = gbufferModelView * player;

    viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
#endif

#ifdef FSH
#define SHADOW_SAMPLING
#include "/lib/shadow.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;

bool isBlock(float target) {
    return abs(blockId - target) < 0.5;
}

void main() {
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
    if (tex.a < 0.1) discard;
    vec3 albedo = toLinear(tex.rgb);
    vec3 n = normalize(normal);
    vec2 lm = fixLightmap(lmcoord);
    vec3 viewDir = normalize(viewPos);
    vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
    vec3 worldPos = playerPos + cameraPosition;
    vec3 normalW = mat3(gbufferModelViewInverse) * n;

    float sheen = 0.0;
#ifdef TURF_DETAIL
    if (isBlock(ID_TURF)) {
        // 広い範囲のゆるやかな色むら (同じ模様の繰り返しを目立たなくする)
        float v = valueNoise(worldPos.xz * 0.11) * 0.6 + valueNoise(worldPos.xz * 0.37) * 0.4;
        albedo *= 0.90 + 0.20 * v;
        sheen = 0.10;
    } else if (isBlock(ID_DIRT_TRACK)) {
        albedo *= 0.93 + 0.14 * valueNoise(worldPos.xz * 0.23);
    }
#endif

    float wet = 0.0;
#ifdef WET_EFFECT
  #ifdef OVERWORLD
    // 雨でぬれた地面: 上を向いた屋外の面だけ
    wet = wetness * smoothstep(0.80, 0.95, lm.y) * smoothstep(0.5, 0.9, normalW.y);
    albedo *= 1.0 - 0.30 * wet;
  #endif
#endif

    vec3 color = albedo * getLight(n, lm, viewPos);

    if (isBlock(ID_EMISSIVE)) {
        // 照明ブロックそのものを光らせる (ブルームでにじむ)。昼はひかえめに。
        float glow = 2.4;
#ifdef OVERWORLD
        glow *= 1.0 - 0.72 * dayFactor();
#endif
        color += albedo * LAMP_TINT * glow * LAMP_BRIGHTNESS;
    }

#ifdef OVERWORLD
    if (sheen > 0.0) {
        // 芝のつや: 太陽の反対側から見ると少し光る
        float s = pow(max(dot(reflect(viewDir, n), normalize(shadowLightPosition)), 0.0), 10.0);
        color += gSunColor * gShadow * s * sheen * (0.3 + albedo);
    }
    if (wet > 0.001) {
        float puddle = smoothstep(0.35, 0.75, valueNoise(worldPos.xz * 0.35));
        float fresnel = 0.04 + 0.96 * pow(1.0 - max(dot(-viewDir, n), 0.0), 5.0);
        color = mix(color, getSky(reflect(viewDir, n)), fresnel * wet * (0.25 + 0.55 * puddle));
    }
#endif

    color = applyFog(color, viewPos);

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, tex.a);
}
#endif
