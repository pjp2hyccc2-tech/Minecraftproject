// ブルーム その2: 縦方向にぼかす → colortex1
#include "/lib/settings.glsl"

varying vec2 texcoord;

#ifdef VSH
void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
}
#endif

#ifdef FSH
uniform sampler2D colortex1;
uniform float viewWidth;
uniform float viewHeight;

void main() {
    vec3 sum = vec3(0.0);
#ifdef BLOOM
    float total = 0.0;
    float stepY = 4.0 / viewHeight;
    for (int i = -6; i <= 6; i++) {
        float fi = float(i);
        float w = exp(-fi * fi / 14.0);
        sum += texture2D(colortex1, texcoord + vec2(0.0, fi * stepY)).rgb * w;
        total += w;
    }
    sum /= total;
#endif

    /* DRAWBUFFERS:1 */
    gl_FragData[0] = vec4(sum, 1.0);
}
#endif
