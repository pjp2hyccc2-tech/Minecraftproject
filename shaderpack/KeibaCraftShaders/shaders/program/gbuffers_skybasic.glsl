// 空 (グラデーションと星)
#include "/lib/settings.glsl"
#include "/lib/common.glsl"

varying vec4 glcolor;
varying vec3 viewPos;
varying float star;

#ifdef VSH
void main() {
    glcolor = gl_Color;
    // 星は白 (R = G = B) の頂点色で描かれる
    star = float(gl_Color.r == gl_Color.g && gl_Color.g == gl_Color.b && gl_Color.r > 0.0);
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    viewPos = view.xyz;
    gl_Position = gl_ProjectionMatrix * view;
}
#endif

#ifdef FSH
void main() {
    vec3 color;
    float alpha = 1.0;
    if (star > 0.5) {
        // 星は夜だけ、またたきながら光る
        float twinkle = 0.75 + 0.25 * sin(frameTimeCounter * 3.0 + dot(gl_FragCoord.xy, vec2(0.37, 0.61)));
        color = vec3(0.85, 0.90, 1.00) * glcolor.r * 1.6 * twinkle * (1.0 - rainStrength);
        alpha = glcolor.a;
    } else {
        color = getSky(normalize(viewPos));
    }
    if (isEyeInWater == 1) {
        color = toLinear(fogColor) * 0.8;
    }
    color = mix(color, vec3(0.0), blindness);

    /* DRAWBUFFERS:0 */
    gl_FragData[0] = vec4(color, alpha);
}
#endif
