#!/usr/bin/env python3
"""
シェーダーパックの「入口」ファイル (gbuffers_*.vsh / .fsh など) と言語ファイルを作る。

    python3 tools/gen_shaderpack.py

シェーダーの本体は shaderpack/KeibaCraftShaders/shaders/program/*.glsl と lib/*.glsl にあり、
入口ファイルは「どの本体を、どの設定で読み込むか」を書いただけの数行のファイル。
オーバーワールド用 (shaders/)、ネザー用 (shaders/world-1/)、エンド用 (shaders/world1/) を同じ本体から作る。
"""
import os

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "shaderpack", "KeibaCraftShaders", "shaders"))

# 入口ファイル名 → (本体, 追加の定義)
PROGRAMS = {
    "gbuffers_basic": ("gbuffers_textured", ["UNTEXTURED"]),
    "gbuffers_textured": ("gbuffers_textured", ["LIT"]),
    "gbuffers_textured_lit": ("gbuffers_textured", ["LIT"]),
    "gbuffers_terrain": ("gbuffers_terrain", []),
    "gbuffers_water": ("gbuffers_water", []),
    "gbuffers_entities": ("gbuffers_entities", ["ENTITY_COLOR"]),
    "gbuffers_hand": ("gbuffers_entities", []),
    "gbuffers_skybasic": ("gbuffers_skybasic", []),
    "gbuffers_skytextured": ("gbuffers_skytextured", []),
    "gbuffers_clouds": ("gbuffers_textured", ["CLOUDS"]),
    "gbuffers_weather": ("gbuffers_textured", ["WEATHER"]),
    "gbuffers_beaconbeam": ("gbuffers_textured", ["EMISSIVE"]),
    "gbuffers_spidereyes": ("gbuffers_textured", ["EMISSIVE"]),
    "gbuffers_armor_glint": ("gbuffers_textured", ["GLINT"]),
    "shadow": ("shadow", []),
    "composite": ("composite", []),
    "composite1": ("composite1", []),
    "final": ("final", []),
}

DIMENSIONS = {"": "OVERWORLD", "world-1": "NETHER", "world1": "END"}

LANG_JA = {
    "screen.LIGHTING": "影と照明",
    "screen.EFFECTS": "効果",
    "screen.COLOR": "色あい",
    "profile.LOW": "低 (軽い)",
    "profile.MEDIUM": "中",
    "profile.HIGH": "高",
    "profile.ULTRA": "最高",
    "option.SHADOWS": "影",
    "option.SHADOWS.comment": "太陽や月の光でできる影を描きます。オフにすると軽くなります。",
    "option.SHADOW_FILTER": "影のやわらかさ",
    "value.SHADOW_FILTER.0": "くっきり (軽い)",
    "value.SHADOW_FILTER.1": "ふつう",
    "value.SHADOW_FILTER.2": "やわらか",
    "option.shadowMapResolution": "影の細かさ",
    "option.shadowMapResolution.comment": "大きいほど影がきれいになりますが、重くなります。",
    "option.shadowDistance": "影の届く距離",
    "option.shadowDistance.comment": "この距離 (ブロック) より遠くには影を描きません。大きな競馬場では 160 以上がおすすめ。",
    "option.sunPathRotation": "太陽の通り道の傾き",
    "option.sunPathRotation.comment": "0 だと太陽が真上を通ります。傾けると影が長く伸びます。",
    "option.LAMP_COLOR": "照明の色",
    "option.LAMP_COLOR.comment": "たいまつやコース照明など、光るブロックの光の色。",
    "value.LAMP_COLOR.0": "たいまつ色 (暖かい)",
    "value.LAMP_COLOR.1": "スタジアムの白",
    "value.LAMP_COLOR.2": "青白い LED",
    "option.LAMP_BRIGHTNESS": "照明の明るさ",
    "option.WAVING_PLANTS": "草や葉がゆれる",
    "option.WAVING_STRENGTH": "風の強さ",
    "option.WATER_WAVES": "水面のさざ波",
    "option.WET_EFFECT": "雨でぬれた地面",
    "option.WET_EFFECT.comment": "雨の日は地面が暗くなり、空がうつり込みます (重馬場の雰囲気)。",
    "option.TURF_DETAIL": "芝コースの質感",
    "option.TURF_DETAIL.comment": "KeibaCraft の芝・ダートに、広い範囲の色むらと芝のつやを加えます。",
    "option.FOG_STRENGTH": "霧の濃さ",
    "option.BLOOM": "光のにじみ (ブルーム)",
    "option.BLOOM_STRENGTH": "にじみの強さ",
    "option.EXPOSURE": "明るさ (露出)",
    "option.SATURATION": "あざやかさ",
    "option.CONTRAST": "コントラスト",
    "option.VIGNETTE": "画面のふちを暗くする",
    "option.VIGNETTE_STRENGTH": "ふちの暗さ",
}

LANG_EN = {
    "screen.LIGHTING": "Shadows & Lighting",
    "screen.EFFECTS": "Effects",
    "screen.COLOR": "Color",
    "profile.LOW": "Low",
    "profile.MEDIUM": "Medium",
    "profile.HIGH": "High",
    "profile.ULTRA": "Ultra",
    "option.SHADOWS": "Shadows",
    "option.SHADOWS.comment": "Sun and moon shadows. Turn off for better performance.",
    "option.SHADOW_FILTER": "Shadow Softness",
    "value.SHADOW_FILTER.0": "Hard (fast)",
    "value.SHADOW_FILTER.1": "Normal",
    "value.SHADOW_FILTER.2": "Soft",
    "option.shadowMapResolution": "Shadow Resolution",
    "option.shadowMapResolution.comment": "Higher values give sharper shadows but cost performance.",
    "option.shadowDistance": "Shadow Distance",
    "option.shadowDistance.comment": "Shadows are not drawn beyond this distance (blocks). 160 or more suits large racecourses.",
    "option.sunPathRotation": "Sun Path Tilt",
    "option.sunPathRotation.comment": "0 puts the sun directly overhead at noon. Tilting gives longer shadows.",
    "option.LAMP_COLOR": "Lamp Color",
    "option.LAMP_COLOR.comment": "Color of light from torches, track floodlights and other light blocks.",
    "value.LAMP_COLOR.0": "Torch (warm)",
    "value.LAMP_COLOR.1": "Stadium white",
    "value.LAMP_COLOR.2": "Cool LED",
    "option.LAMP_BRIGHTNESS": "Lamp Brightness",
    "option.WAVING_PLANTS": "Waving Plants",
    "option.WAVING_STRENGTH": "Wind Strength",
    "option.WATER_WAVES": "Water Ripples",
    "option.WET_EFFECT": "Wet Ground in Rain",
    "option.WET_EFFECT.comment": "Rain darkens the ground and makes it reflect the sky.",
    "option.TURF_DETAIL": "Turf Course Detail",
    "option.TURF_DETAIL.comment": "Adds large-scale color variation and a soft sheen to KeibaCraft turf and dirt.",
    "option.FOG_STRENGTH": "Fog Density",
    "option.BLOOM": "Bloom",
    "option.BLOOM_STRENGTH": "Bloom Strength",
    "option.EXPOSURE": "Exposure",
    "option.SATURATION": "Saturation",
    "option.CONTRAST": "Contrast",
    "option.VIGNETTE": "Vignette",
    "option.VIGNETTE_STRENGTH": "Vignette Strength",
}


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        f.write(text)


def check_properties():
    """.properties に ASCII 以外の文字 (日本語のコメントなど) が無いことを確かめる。

    Iris / Oculus は .properties を Latin-1 として読み、C のプリプロセッサにかける。
    日本語があると文字の途中で行が切れたと見なされ、そこから下の設定が無視されることがある
    (実際に block.properties の後半のブロック番号が効かなくなった)。
    """
    bad = []
    for name in sorted(os.listdir(ROOT)):
        if not name.endswith(".properties"):
            continue
        with open(os.path.join(ROOT, name), "rb") as f:
            for number, line in enumerate(f.read().split(b"\n"), 1):
                if any(byte > 126 for byte in line):
                    bad.append("%s:%d" % (name, number))
    if bad:
        raise SystemExit(".properties は ASCII だけで書いてください: " + ", ".join(bad))


def main():
    check_properties()
    count = 0
    for folder, dim in DIMENSIONS.items():
        for name, (source, defines) in PROGRAMS.items():
            for ext, stage in (("vsh", "VSH"), ("fsh", "FSH")):
                lines = ["#version 120"]
                if stage == "FSH":
                    lines.append("#extension GL_ARB_shader_texture_lod : enable")
                lines.append("#define " + stage)
                lines.append("#define " + dim)
                for d in defines:
                    lines.append("#define " + d)
                lines.append('#include "/program/%s.glsl"' % source)
                write(os.path.join(ROOT, folder, name + "." + ext), "\n".join(lines) + "\n")
                count += 1
    assert LANG_JA.keys() == LANG_EN.keys()
    for names, table in ((("ja_JP", "ja_jp"), LANG_JA), (("en_US", "en_us"), LANG_EN)):
        text = "".join("%s=%s\n" % (k, v) for k, v in table.items())
        for n in names:
            write(os.path.join(ROOT, "lang", n + ".lang"), text)
    print("ok: %d program files in %s" % (count, ROOT))


if __name__ == "__main__":
    main()
