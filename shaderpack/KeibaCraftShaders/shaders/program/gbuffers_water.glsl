// 半透明のブロック (水・ガラス・氷など)
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 normal;
varying vec3 viewPos;
varying float blockId;

#ifdef VSH
attribute vec4 mc_Entity;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;
    blockId = mc_Entity.x;
    normal = normalize(gl_NormalMatrix * gl_Normal);
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
#endif

#ifdef FSH
#define SHADOW_SAMPLING
#include "/lib/shadow.glsl"
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;

float waveHeight(vec2 p) {
    float t = frameTimeCounter;
    float h = sin(p.x * 1.3 + p.y * 0.7 + t * 1.6) * 0.5;
    h += sin(p.x * -0.8 + p.y * 1.9 + t * 2.1) * 0.3;
    h += valueNoise(p * 1.7 + vec2(t * 0.6, -t * 0.4)) * 0.6;
    return h;
}

void main() {
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
    if (tex.a < 0.004) discard;
    vec3 albedo = toLinear(tex.rgb);
    vec3 n = normalize(normal);
    vec2 lm = fixLightmap(lmcoord);
    vec3 viewDir = normalize(viewPos);
    bool water = abs(blockId - ID_WATER) < 0.5;
    float alpha = tex.a;

    if (water) {
#ifdef WATER_WAVES
        vec3 playerPos = (gbufferModelViewInverse * vec4(viewPos, 1.0)).xyz;
        vec3 normalW = mat3(gbufferModelViewInverse) * n;
        if (normalW.y > 0.5) {
            // さざ波: 高さの差から法線を傾ける
            vec2 p = (playerPos + cameraPosition).xz;
            float e = 0.12;
            float h0 = waveHeight(p);
            float hx = waveHeight(p + vec2(e, 0.0));
            float hz = waveHeight(p + vec2(0.0, e));
            vec3 bent = normalize(vec3(-(hx - h0) * 0.22, 1.0, -(hz - h0) * 0.22));
            n = normalize(mat3(gbufferModelView) * bent);
        }
#endif
        // 水の色を少し深くする
        albedo = mix(albedo, vec3(0.015, 0.10, 0.17), 0.55);
    }

    vec3 color = albedo * getLight(n, lm, viewPos);

#ifdef OVERWORLD
    if (water) {
        float fresnel = 0.03 + 0.97 * pow(1.0 - max(dot(-viewDir, n), 0.0), 5.0);
        float skyVisible = smoothstep(0.2, 0.9, lm.y);
        vec3 reflected = getSky(reflect(viewDir, n)) * skyVisible;
        color = mix(color, reflected, fresnel);
        // 太陽 (月) のきらめき
        vec3 halfDir = normalize(normalize(shadowLightPosition) - viewDir);
        float spec = pow(max(dot(n, halfDir), 0.0), 220.0);
        color += gSunColor * gShadow * spec * 4.0;
        alpha = mix(max(alpha, 0.55), 1.0, fresnel);
    }
#endif

    color = applyFog(color, viewPos);

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, alpha);
}
#endif
