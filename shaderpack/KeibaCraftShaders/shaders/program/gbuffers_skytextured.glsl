// 太陽と月 (バニラのテクスチャを明るく描いて、ブルームでにじませる)
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec2 texcoord;
varying vec4 glcolor;

#ifdef VSH
void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    glcolor = gl_Color;
    gl_Position = ftransform();
}
#endif

#ifdef FSH
uniform sampler2D gtexture;

void main() {
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
    vec3 color = toLinear(tex.rgb);
    // 昼は太陽を強く、夜は月をやわらかく
    float boost = mix(1.6, 3.4, dayFactor());
    color *= boost * (1.0 - 0.8 * rainStrength);

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, tex.a);
}
#endif
