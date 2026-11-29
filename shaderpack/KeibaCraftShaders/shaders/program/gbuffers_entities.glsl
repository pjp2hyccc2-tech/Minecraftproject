// エンティティ (馬・騎手・プレイヤーなど) と、手に持ったアイテム。
// ENTITY_COLOR を定義すると、ダメージを受けたときの赤い点滅などに対応する。
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 normal;
varying vec3 viewPos;

#ifdef VSH
void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;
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
#ifdef ENTITY_COLOR
uniform vec4 entityColor;
#endif

void main() {
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
    if (tex.a < 0.1) discard;
#ifdef ENTITY_COLOR
    tex.rgb = mix(tex.rgb, entityColor.rgb, entityColor.a);
#endif
    vec3 albedo = toLinear(tex.rgb);
    vec3 n = normalize(normal);
    vec2 lm = fixLightmap(lmcoord);
    vec3 color = albedo * getLight(n, lm, viewPos);
#ifdef OVERWORLD
    // 毛並みのつや (ごく弱いハイライト)
    vec3 viewDir = normalize(viewPos);
    float s = pow(max(dot(reflect(viewDir, n), normalize(shadowLightPosition)), 0.0), 16.0);
    color += gSunColor * gShadow * s * 0.05 * (0.2 + albedo);
#endif
    color = applyFog(color, viewPos);

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, tex.a);
}
#endif
