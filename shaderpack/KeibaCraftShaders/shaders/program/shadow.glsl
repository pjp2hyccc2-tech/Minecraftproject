// 影の描画 (太陽から見た深度)
#include "/lib/settings.glsl"
#include "/lib/common.glsl"
#include "/lib/shadow.glsl"

varying vec2 texcoord;
varying vec4 glcolor;

#ifdef VSH
#include "/lib/waving.glsl"

attribute vec4 mc_Entity;
attribute vec4 mc_midTexCoord;

void main() {
    texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    glcolor = gl_Color;
    vec4 view = gl_ModelViewMatrix * gl_Vertex;
    // 草や葉は、画面と同じようにゆらす
    vec4 player = shadowModelViewInverse * view;
    bool top = gl_MultiTexCoord0.t < mc_midTexCoord.t;
    float sky = clamp(((gl_TextureMatrix[1] * gl_MultiTexCoord1).y - 0.03125) * 1.06667, 0.0, 1.0);
    player.xyz += waveVertex(player.xyz + cameraPosition, mc_Entity.x, top, sky);
    view = shadowModelView * player;
    vec4 clip = gl_ProjectionMatrix * view;
    clip.xyz = shadowDistort(clip.xyz);
    gl_Position = clip;
}
#endif

#ifdef FSH
uniform sampler2D gtexture;

void main() {
    vec4 tex = texture2D(gtexture, texcoord) * glcolor;
    if (tex.a < 0.1) discard;
    gl_FragData[0] = tex;
}
#endif
