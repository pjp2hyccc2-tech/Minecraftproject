// 法線を使わない描画: パーティクル・線・雨・雲・発光するものなど。
// 使い方は次の定義で切り替える:
//   UNTEXTURED  テクスチャなし (線・リードなど)
//   LIT         ライトマップで明るさを決める (パーティクル)
//   CLOUDS      雲
//   WEATHER     雨・雪
//   EMISSIVE    自分で光る (ビーコンの光・クモの目)
//   GLINT       エンチャントの光
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 viewPos;

#ifdef VSH
void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    glcolor = gl_Color;
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
#endif

#ifdef FSH
#include "/lib/lighting.glsl"

uniform sampler2D gtexture;

void main() {
#ifdef UNTEXTURED
    vec4 tex = glcolor;
#else
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
#endif
    if (tex.a < 0.004) discard;
    vec3 color = toLinear(tex.rgb);
    float alpha = tex.a;

#ifdef LIT
    color *= getLightSimple(fixLightmap(lmcoord));
    color = applyFog(color, viewPos);
#endif

#ifdef UNTEXTURED
    color *= getLightSimple(fixLightmap(lmcoord));
#endif

#ifdef CLOUDS
    vec3 sunCol;
    vec3 ambCol;
    getLightColors(sunCol, ambCol);
    color *= ambCol * 1.35 + sunCol * 0.30;
    // 遠くの雲は空に溶かす
    float f = clamp(length(viewPos.xz) / (far * 2.4), 0.0, 1.0);
    color = mix(color, getSky(normalize(viewPos)), f * f);
    alpha *= 0.92;
#endif

#ifdef WEATHER
    vec3 sunCol;
    vec3 ambCol;
    getLightColors(sunCol, ambCol);
    vec2 lm = fixLightmap(lmcoord);
    color *= (ambCol * 2.2 + sunCol * 0.2) * lm.y * lm.y + LAMP_TINT * lm.x * lm.x * 1.2 + vec3(0.03);
    alpha *= 0.75;
#endif

#ifdef EMISSIVE
    color *= 2.4;
#endif

#ifdef GLINT
    color *= 1.3;
#endif

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, alpha);
}
#endif
