// ブルーム その1: 明るい部分を取り出して横方向にぼかす → colortex1
#include "/lib/settings.glsl"

varying vec2 texcoord;

#ifdef VSH
void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
}
#endif

#ifdef FSH
/*
const int colortex0Format = RGBA16F;
const int colortex1Format = RGB16F;
*/
const bool colortex0MipmapEnabled = true;

uniform sampler2D colortex0;
uniform float viewWidth;
uniform float viewHeight;

void main() {
    vec3 sum = vec3(0.0);
#ifdef BLOOM
    float total = 0.0;
    float stepX = 4.0 / viewWidth;
    for (int i = -6; i <= 6; i++) {
        float fi = float(i);
        float w = exp(-fi * fi / 14.0);
        vec3 c = texture2DLod(colortex0, texcoord + vec2(fi * stepX, 0.0), 2.0).rgb;
        // しきい値より明るい部分だけを残す
        c = max(c - vec3(2.6), vec3(0.0));
        sum += c * w;
        total += w;
    }
    sum /= total;
#endif

    /* DRAWBUFFERS:1 */
    gl_FragData[0] = vec4(sum, 1.0);
}
#endif
