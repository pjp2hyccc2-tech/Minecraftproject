// =====================================================================
//  KeibaCraft Shaders - 設定
//  ここの値は「シェーダーの詳細設定」画面から変えられます。
// =====================================================================

// ---- 影
#define SHADOWS
#define SHADOW_FILTER 2 // [0 1 2]
const int shadowMapResolution = 2048; // [1024 1536 2048 3072 4096]
const float shadowDistance = 128.0; // [64.0 96.0 128.0 160.0 192.0 256.0]
const float sunPathRotation = -25.0; // [-40.0 -30.0 -25.0 -15.0 0.0 15.0 25.0 30.0 40.0]
const float shadowDistanceRenderMul = 1.0;
const float ambientOcclusionLevel = 1.0;

// ---- 照明 (ナイター)
#define LAMP_COLOR 1 // [0 1 2]
#define LAMP_BRIGHTNESS 1.0 // [0.6 0.8 1.0 1.2 1.5 2.0]

// ---- 効果
#define WAVING_PLANTS
#define WAVING_STRENGTH 1.0 // [0.5 0.75 1.0 1.5 2.0]
#define WATER_WAVES
#define WET_EFFECT
#define TURF_DETAIL
#define FOG_STRENGTH 1.0 // [0.0 0.5 1.0 1.5 2.0]
#define BLOOM
#define BLOOM_STRENGTH 0.6 // [0.2 0.4 0.6 0.8 1.0 1.4]

// ---- 色
#define EXPOSURE 1.0 // [0.7 0.85 1.0 1.15 1.3 1.5]
#define SATURATION 1.05 // [0.8 0.9 1.0 1.05 1.1 1.2 1.3]
#define CONTRAST 1.04 // [0.9 0.95 1.0 1.04 1.1 1.2]
#define VIGNETTE
#define VIGNETTE_STRENGTH 0.6 // [0.3 0.6 0.9 1.2]

// ---- 内部の定数 (設定画面には出ない)
const float wetnessHalflife = 200.0;
const float drynessHalflife = 60.0;
const float eyeBrightnessHalflife = 10.0;

#define SHADOW_MAP_BIAS 0.85
#define SHADOW_DEPTH_SCALE 0.2

// block.properties の番号
#define ID_PLANT 10001.0
#define ID_TALL_LOWER 10002.0
#define ID_TALL_UPPER 10003.0
#define ID_LEAVES 10004.0
#define ID_CROP 10005.0
#define ID_WATER 10008.0
#define ID_EMISSIVE 10010.0
#define ID_TURF 10020.0
#define ID_DIRT_TRACK 10021.0
