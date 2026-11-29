// 風にゆれる草・花・葉。gbuffers_terrain と shadow の両方で同じ動きにする。

bool isId(float id, float target) {
    return abs(id - target) < 0.5;
}

vec3 windOffset(vec3 worldPos, float amount) {
    float t = frameTimeCounter;
    float a = sin(worldPos.x * 1.7 + worldPos.z * 0.9 + t * 2.3) + 0.6 * sin(worldPos.x * 0.6 - worldPos.z * 1.4 + t * 1.7);
    float b = sin(worldPos.z * 1.9 + worldPos.y * 0.7 + t * 2.0) + 0.6 * sin(worldPos.x * 1.1 + worldPos.z * 0.5 + t * 1.3);
    return vec3(a, 0.0, b) * amount;
}

// id: block.properties の番号 / top: 頂点がブロックの上側か / skyLight: 空の明るさ (屋内ではゆれない)
vec3 waveVertex(vec3 worldPos, float id, bool top, float skyLight) {
#ifdef WAVING_PLANTS
    float amount = 0.0;
    if (isId(id, ID_PLANT)) {
        amount = top ? 0.060 : 0.0;
    } else if (isId(id, ID_TALL_LOWER)) {
        amount = top ? 0.050 : 0.0;
    } else if (isId(id, ID_TALL_UPPER)) {
        amount = top ? 0.100 : 0.050;
    } else if (isId(id, ID_LEAVES)) {
        amount = 0.025;
    } else if (isId(id, ID_CROP)) {
        amount = top ? 0.045 : 0.0;
    }
    if (amount > 0.0) {
        float windy = WAVING_STRENGTH * (1.0 + rainStrength) * smoothstep(0.2, 0.9, skyLight);
        return windOffset(worldPos, amount * windy);
    }
#endif
    return vec3(0.0);
}
