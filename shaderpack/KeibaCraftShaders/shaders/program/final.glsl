// 仕上げ: ブルームを足し、トーンマップして画面の色 (sRGB) にする
#include "/lib/settings.glsl"

varying vec2 texcoord;

#ifdef VSH
void main() {
    gl_Position = ftransform();
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
}
#endif

#ifdef FSH
uniform sampler2D colortex0;
uniform sampler2D colortex1;

// トーンマップ: 暗い部分はそのまま、明るい部分だけをなめらかに丸める (暗部がつぶれにくい)
vec3 tonemap(vec3 x) {
    return vec3(1.0) - exp(-x);
}

void main() {
    vec3 color = texture2D(colortex0, texcoord).rgb;
#ifdef BLOOM
    color += texture2D(colortex1, texcoord).rgb * (BLOOM_STRENGTH * 0.45);
#endif
    color = tonemap(max(color, vec3(0.0)) * (0.55 * EXPOSURE));
    color = pow(color, vec3(1.0 / 2.2));

    float l = dot(color, vec3(0.2126, 0.7152, 0.0722));
    color = mix(vec3(l), color, SATURATION);
    color = (color - 0.5) * CONTRAST + 0.5;

#ifdef VIGNETTE
    vec2 d = texcoord - 0.5;
    color *= 1.0 - dot(d, d) * VIGNETTE_STRENGTH * 0.85;
#endif

    gl_FragData[0] = vec4(clamp(color, 0.0, 1.0), 1.0);
}
#endif
