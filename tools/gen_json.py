#!/usr/bin/env python3
"""
KeibaCraft のリソース JSON (blockstates / models / lang / sounds.json / loot tables / tags / recipes) を生成する。

    python3 tools/gen_json.py

src/main/resources の下に書き出す。生成済みのファイルは同梱してあるので、
名前や形を変えたいときだけ実行すればよい。
"""
import json
import os

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources")
MOD = "keibacraft"
ASSETS = os.path.join(ROOT, "assets", MOD)
DATA = os.path.join(ROOT, "data")


def write(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)
        f.write("\n")


def face(uv, texture="#texture", cull=None):
    d = {"uv": uv, "texture": texture}
    if cull:
        d["cullface"] = cull
    return d


# ------------------------------------------------------------------ blockstates

def blockstates():
    def rotations(model):
        return {"variants": {"": [{"model": model}, {"model": model, "y": 90}, {"model": model, "y": 180}, {"model": model, "y": 270}]}}

    def simple(model):
        return {"variants": {"": {"model": model}}}

    def facing(model):
        return {"variants": {
            "facing=north": {"model": model},
            "facing=east": {"model": model, "y": 90},
            "facing=south": {"model": model, "y": 180},
            "facing=west": {"model": model, "y": 270},
        }}

    b = lambda n: f"{MOD}:block/{n}"
    states = {
        "turf_light": rotations(b("turf_light")),
        "turf_dark": rotations(b("turf_dark")),
        "dirt_track": rotations(b("dirt_track")),
        "finish_post": simple(b("finish_post")),
        "furlong_pole": simple(b("furlong_pole")),
        "track_lamp": simple(b("track_lamp")),
        "goal_board": facing(b("goal_board")),
        "betting_terminal": facing(b("betting_terminal")),
        "rail": {"multipart": [
            {"apply": {"model": b("rail_post")}},
            {"when": {"north": "true"}, "apply": {"model": b("rail_side"), "uvlock": True}},
            {"when": {"east": "true"}, "apply": {"model": b("rail_side"), "y": 90, "uvlock": True}},
            {"when": {"south": "true"}, "apply": {"model": b("rail_side"), "y": 180, "uvlock": True}},
            {"when": {"west": "true"}, "apply": {"model": b("rail_side"), "y": 270, "uvlock": True}},
        ]},
    }
    for name, obj in states.items():
        write(os.path.join(ASSETS, "blockstates", name + ".json"), obj)


# ------------------------------------------------------------------ block models

def box(frm, to, uv_side, uv_top, cull_bottom=False, cull_top=False, texture="#texture"):
    """四角柱。側面は同じ UV、上下は uv_top。"""
    faces = {
        "north": face(uv_side, texture),
        "south": face(uv_side, texture),
        "west": face(uv_side, texture),
        "east": face(uv_side, texture),
        "up": face(uv_top, texture, "up" if cull_top else None),
        "down": face(uv_top, texture, "down" if cull_bottom else None),
    }
    return {"from": frm, "to": to, "faces": faces}


def block_models():
    t = lambda n: f"{MOD}:block/{n}"
    models = {}
    # 芝・ダート: 上面 / 側面 / 底面
    for name in ("turf_light", "turf_dark"):
        models[name] = {"parent": "minecraft:block/cube_bottom_top",
                        "textures": {"top": t(name + "_top"), "side": t(name + "_side"), "bottom": "minecraft:block/dirt"}}
    models["dirt_track"] = {"parent": "minecraft:block/cube_bottom_top",
                            "textures": {"top": t("dirt_track_top"), "side": t("dirt_track_side"), "bottom": t("dirt_track_side")}}
    models["track_lamp"] = {"parent": "minecraft:block/cube_all", "textures": {"all": t("track_lamp")}}
    models["betting_terminal"] = {"parent": "minecraft:block/orientable_with_bottom",
                                  "textures": {"top": t("betting_terminal_top"), "bottom": t("betting_terminal_top"),
                                               "side": t("betting_terminal_side"), "front": t("betting_terminal_front")}}
    # 柱 (テクスチャ: 左半分 = 側面の縞, 右上 = 上面)
    models["finish_post"] = {"parent": "minecraft:block/block",
                             "textures": {"texture": t("finish_post"), "particle": t("finish_post")},
                             "elements": [box([5.5, 0, 5.5], [10.5, 16, 10.5], [1, 0, 6, 16], [9, 1, 14, 6], True, True)]}
    models["furlong_pole"] = {"parent": "minecraft:block/block",
                              "textures": {"texture": t("furlong_pole"), "particle": t("furlong_pole")},
                              "elements": [box([5, 0, 5], [11, 16, 11], [1, 0, 7, 16], [9, 1, 15, 7], True, True)]}
    # ゴール板 (北向き: 表が北)
    models["goal_board"] = {"parent": "minecraft:block/block",
                            "textures": {"front": t("goal_board"), "edge": t("goal_board_edge"), "particle": t("goal_board")},
                            "elements": [{"from": [0, 0, 6], "to": [16, 16, 10], "faces": {
                                "north": face([0, 0, 16, 16], "#front"),
                                "south": face([0, 0, 16, 16], "#front"),
                                "west": face([6, 0, 10, 16], "#edge", "west"),
                                "east": face([6, 0, 10, 16], "#edge", "east"),
                                "up": face([0, 6, 16, 10], "#edge", "up"),
                                "down": face([0, 6, 16, 10], "#edge", "down"),
                            }}]}
    # ラチ (白い柵): 細い柱 + 上の横木
    rail_tex = {"texture": t("rail"), "particle": t("rail")}
    post = {"from": [7, 0, 7], "to": [9, 12, 9], "faces": {
        "north": face([7, 4, 9, 16]), "south": face([7, 4, 9, 16]), "west": face([7, 4, 9, 16]), "east": face([7, 4, 9, 16]),
        "down": face([7, 7, 9, 9], cull="down")}}
    cap = {"from": [6, 12, 6], "to": [10, 15, 10], "faces": {
        "north": face([6, 1, 10, 4]), "south": face([6, 1, 10, 4]), "west": face([6, 1, 10, 4]), "east": face([6, 1, 10, 4]),
        "up": face([6, 6, 10, 10]), "down": face([6, 6, 10, 10])}}
    models["rail_post"] = {"textures": rail_tex, "elements": [post, cap]}
    models["rail_side"] = {"textures": rail_tex, "elements": [{"from": [6, 12, 0], "to": [10, 15, 6], "faces": {
        "north": face([6, 1, 10, 4], cull="north"),
        "west": face([0, 1, 6, 4]), "east": face([10, 1, 16, 4]),
        "up": face([6, 0, 10, 6]), "down": face([6, 0, 10, 6])}}]}
    models["rail_inventory"] = {"parent": "minecraft:block/block", "textures": rail_tex, "elements": [
        {"from": [7, 0, 3], "to": [9, 12, 5], "faces": {
            "north": face([7, 4, 9, 16]), "south": face([7, 4, 9, 16]), "west": face([7, 4, 9, 16]), "east": face([7, 4, 9, 16]),
            "down": face([7, 7, 9, 9])}},
        {"from": [7, 0, 11], "to": [9, 12, 13], "faces": {
            "north": face([7, 4, 9, 16]), "south": face([7, 4, 9, 16]), "west": face([7, 4, 9, 16]), "east": face([7, 4, 9, 16]),
            "down": face([7, 7, 9, 9])}},
        {"from": [6, 12, 0], "to": [10, 15, 16], "faces": {
            "north": face([6, 1, 10, 4]), "south": face([6, 1, 10, 4]),
            "west": face([0, 1, 16, 4]), "east": face([0, 1, 16, 4]),
            "up": face([6, 0, 10, 16]), "down": face([6, 0, 10, 16])}},
    ]}
    for name, obj in models.items():
        write(os.path.join(ASSETS, "models", "block", name + ".json"), obj)


# ------------------------------------------------------------------ item models

def item_models():
    block_items = {
        "turf_light": "turf_light", "turf_dark": "turf_dark", "dirt_track": "dirt_track",
        "rail": "rail_inventory", "finish_post": "finish_post", "goal_board": "goal_board",
        "furlong_pole": "furlong_pole", "track_lamp": "track_lamp", "betting_terminal": "betting_terminal",
    }
    for item, model in block_items.items():
        write(os.path.join(ASSETS, "models", "item", item + ".json"), {"parent": f"{MOD}:block/{model}"})
    for item, parent in (("whip", "handheld"), ("starter_flag", "handheld"), ("betting_ticket", "generated"), ("race_program", "generated")):
        write(os.path.join(ASSETS, "models", "item", item + ".json"),
              {"parent": f"minecraft:item/{parent}", "textures": {"layer0": f"{MOD}:item/{item}"}})
    write(os.path.join(ASSETS, "models", "item", "racehorse_spawn_egg.json"), {"parent": "minecraft:item/template_spawn_egg"})


# ------------------------------------------------------------------ lang

def lang():
    ja = {
        "itemGroup.keibacraft": "競馬クラフト",
        "block.keibacraft.turf_light": "芝コース (明るい帯)",
        "block.keibacraft.turf_dark": "芝コース (濃い帯)",
        "block.keibacraft.dirt_track": "ダートコース",
        "block.keibacraft.rail": "ラチ",
        "block.keibacraft.finish_post": "ゴールの柱",
        "block.keibacraft.goal_board": "ゴール板",
        "block.keibacraft.furlong_pole": "ハロン棒",
        "block.keibacraft.track_lamp": "コース照明",
        "block.keibacraft.betting_terminal": "馬券発売機",
        "item.keibacraft.whip": "ムチ",
        "item.keibacraft.betting_ticket": "馬券",
        "item.keibacraft.race_program": "出馬表",
        "item.keibacraft.starter_flag": "スターター旗",
        "item.keibacraft.racehorse_spawn_egg": "競走馬のスポーンエッグ",
        "entity.keibacraft.racehorse": "競走馬",
        "entity.keibacraft.jockey": "騎手",
        "entity.keibacraft.starting_gate": "発馬機",
        "key.categories.keibacraft": "競馬クラフト",
        "key.keibacraft.hold": "抑える (騎乗中に押し続ける)",
        "key.keibacraft.whip": "ムチを入れる (騎乗中)",
        "key.keibacraft.program": "出馬表・馬券の画面を開く",
        "subtitles.keibacraft.fanfare": "ファンファーレ",
        "subtitles.keibacraft.fanfare_graded": "重賞ファンファーレ",
        "subtitles.keibacraft.gate_open": "ゲートが開く",
        "subtitles.keibacraft.crowd_cheer": "歓声",
        "subtitles.keibacraft.whip": "ムチの音",
    }
    en = {
        "itemGroup.keibacraft": "KeibaCraft",
        "block.keibacraft.turf_light": "Turf Course (Light Stripe)",
        "block.keibacraft.turf_dark": "Turf Course (Dark Stripe)",
        "block.keibacraft.dirt_track": "Dirt Course",
        "block.keibacraft.rail": "Running Rail",
        "block.keibacraft.finish_post": "Winning Post",
        "block.keibacraft.goal_board": "Goal Board",
        "block.keibacraft.furlong_pole": "Furlong Pole",
        "block.keibacraft.track_lamp": "Track Floodlight",
        "block.keibacraft.betting_terminal": "Betting Terminal",
        "item.keibacraft.whip": "Whip",
        "item.keibacraft.betting_ticket": "Betting Ticket",
        "item.keibacraft.race_program": "Race Program",
        "item.keibacraft.starter_flag": "Starter's Flag",
        "item.keibacraft.racehorse_spawn_egg": "Racehorse Spawn Egg",
        "entity.keibacraft.racehorse": "Racehorse",
        "entity.keibacraft.jockey": "Jockey",
        "entity.keibacraft.starting_gate": "Starting Gate",
        "key.categories.keibacraft": "KeibaCraft",
        "key.keibacraft.hold": "Hold Back (while riding)",
        "key.keibacraft.whip": "Use Whip (while riding)",
        "key.keibacraft.program": "Open Race Program / Betting",
        "subtitles.keibacraft.fanfare": "Fanfare plays",
        "subtitles.keibacraft.fanfare_graded": "Graded-race fanfare plays",
        "subtitles.keibacraft.gate_open": "Starting gate opens",
        "subtitles.keibacraft.crowd_cheer": "Crowd cheers",
        "subtitles.keibacraft.whip": "Whip cracks",
    }
    assert ja.keys() == en.keys()
    write(os.path.join(ASSETS, "lang", "ja_jp.json"), ja)
    write(os.path.join(ASSETS, "lang", "en_us.json"), en)


# ------------------------------------------------------------------ sounds

def sounds():
    obj = {}
    for name in ("fanfare", "fanfare_graded", "gate_open", "crowd_cheer", "whip"):
        obj[name] = {"subtitle": f"subtitles.{MOD}.{name}", "sounds": [{"name": f"{MOD}:{name}"}]}
    write(os.path.join(ASSETS, "sounds.json"), obj)


# ------------------------------------------------------------------ data

BLOCKS = ["turf_light", "turf_dark", "dirt_track", "rail", "finish_post", "goal_board", "furlong_pole", "track_lamp", "betting_terminal"]


def loot_tables():
    for name in BLOCKS:
        write(os.path.join(DATA, MOD, "loot_tables", "blocks", name + ".json"), {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "bonus_rolls": 0,
                "entries": [{"type": "minecraft:item", "name": f"{MOD}:{name}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
        })


def tags():
    def tag(path, values):
        write(os.path.join(DATA, "minecraft", "tags", path + ".json"), {"replace": False, "values": [f"{MOD}:{v}" for v in values]})

    # ラチどうしがつながるために必要
    tag("blocks/fences", ["rail"])
    tag("items/fences", ["rail"])
    tag("blocks/mineable/pickaxe", ["rail", "finish_post", "goal_board", "furlong_pole", "track_lamp", "betting_terminal"])
    tag("blocks/mineable/shovel", ["turf_light", "turf_dark", "dirt_track"])


def recipes():
    def item(name):
        return {"item": name}

    def shaped(name, pattern, key, result, count=1, category="misc"):
        write(os.path.join(DATA, MOD, "recipes", name + ".json"), {
            "type": "minecraft:crafting_shaped",
            "category": category,
            "pattern": pattern,
            "key": {k: item(v) for k, v in key.items()},
            "result": {"item": f"{MOD}:{result}", "count": count},
        })

    def shapeless(name, ingredients, result, count=1, category="misc"):
        write(os.path.join(DATA, MOD, "recipes", name + ".json"), {
            "type": "minecraft:crafting_shapeless",
            "category": category,
            "ingredients": [item(i) for i in ingredients],
            "result": {"item": f"{MOD}:{result}", "count": count},
        })

    shaped("whip", ["  L", " S ", "S  "], {"L": "minecraft:leather", "S": "minecraft:stick"}, "whip", category="equipment")
    shaped("starter_flag", ["SWR", "SRW", "S  "], {"S": "minecraft:stick", "W": "minecraft:white_wool", "R": "minecraft:red_wool"}, "starter_flag", category="equipment")
    shapeless("race_program", ["minecraft:paper", "minecraft:paper", "minecraft:ink_sac"], "race_program")
    shaped("betting_terminal", ["IGI", "IRI", "IEI"],
           {"I": "minecraft:iron_ingot", "G": "minecraft:glass_pane", "R": "minecraft:redstone", "E": "minecraft:emerald"}, "betting_terminal")
    shaped("rail", ["QQQ", " I "], {"Q": "minecraft:quartz", "I": "minecraft:iron_nugget"}, "rail", count=6, category="building")
    shapeless("turf_light", ["minecraft:grass_block", "minecraft:bone_meal"], "turf_light", count=1, category="building")
    shapeless("turf_dark", ["minecraft:grass_block", "minecraft:green_dye"], "turf_dark", count=1, category="building")
    shaped("dirt_track", ["SD", "DS"], {"S": "minecraft:sand", "D": "minecraft:dirt"}, "dirt_track", count=4, category="building")
    shaped("finish_post", ["Q", "R", "Q"], {"Q": "minecraft:quartz_block", "R": "minecraft:red_dye"}, "finish_post", count=4, category="building")
    shaped("furlong_pole", ["R", "Q", "R"], {"Q": "minecraft:quartz_block", "R": "minecraft:red_dye"}, "furlong_pole", count=4, category="building")
    shaped("goal_board", ["GGG", "GQG", "GGG"], {"G": "minecraft:gold_nugget", "Q": "minecraft:quartz_block"}, "goal_board", category="building")
    shaped("track_lamp", ["IGI", "GLG", "IGI"], {"I": "minecraft:iron_nugget", "G": "minecraft:glass_pane", "L": "minecraft:glowstone"}, "track_lamp", count=2, category="building")


def structures():
    """GameTest 用の空の構造物 (3x3x3 の空気) を NBT で書き出す。"""
    import gzip
    import io
    import struct

    def name(out, text):
        raw = text.encode("utf-8")
        out.write(struct.pack(">H", len(raw)))
        out.write(raw)

    def int_tag(out, key, value):
        out.write(b"\x03")
        name(out, key)
        out.write(struct.pack(">i", value))

    def int_list(out, key, values):
        out.write(b"\x09")
        name(out, key)
        out.write(struct.pack(">bi", 3, len(values)))
        for v in values:
            out.write(struct.pack(">i", v))

    out = io.BytesIO()
    out.write(b"\x0a")
    name(out, "")
    int_tag(out, "DataVersion", 3465)  # Minecraft 1.20.1
    int_list(out, "size", [3, 3, 3])
    # palette: [{Name: "minecraft:air"}]
    out.write(b"\x09")
    name(out, "palette")
    out.write(struct.pack(">bi", 10, 1))
    out.write(b"\x08")
    name(out, "Name")
    name(out, "minecraft:air")
    out.write(b"\x00")
    # blocks: 27 x {pos: [x, y, z], state: 0}
    out.write(b"\x09")
    name(out, "blocks")
    out.write(struct.pack(">bi", 10, 27))
    for x in range(3):
        for y in range(3):
            for z in range(3):
                int_list(out, "pos", [x, y, z])
                int_tag(out, "state", 0)
                out.write(b"\x00")
    # entities: []
    out.write(b"\x09")
    name(out, "entities")
    out.write(struct.pack(">bi", 10, 0))
    out.write(b"\x00")
    path = os.path.join(DATA, MOD, "structures", "empty.nbt")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "wb") as raw, gzip.GzipFile(fileobj=raw, mode="wb", mtime=0) as f:
        f.write(out.getvalue())


def main():
    structures()
    blockstates()
    block_models()
    item_models()
    lang()
    sounds()
    loot_tables()
    tags()
    recipes()
    print("ok:", os.path.normpath(ROOT))


if __name__ == "__main__":
    main()
