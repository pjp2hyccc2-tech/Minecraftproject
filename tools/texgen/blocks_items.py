"""ブロックとアイテムのテクスチャ。"""
from .common import (c8, clamp, draw_text, hash2, lerp, mul, new_image, put, rect, rgba, save, sprite, text_width, vnoise)

DIRT = [(134, 96, 67), (121, 85, 58), (150, 108, 74), (96, 67, 45), (112, 78, 52)]
TURF_LIGHT = [(126, 200, 80), (116, 190, 72), (138, 210, 92), (104, 178, 66)]
TURF_DARK = [(84, 160, 62), (76, 150, 56), (94, 170, 70), (64, 136, 50)]
SAND = [(198, 170, 122), (188, 160, 114), (208, 180, 132), (174, 148, 104), (160, 134, 94)]


def pick(palette, r, weights):
    acc = 0.0
    for col, w in zip(palette, weights):
        acc += w
        if r < acc:
            return col
    return palette[0]


def turf_top(palette, seed):
    img = new_image(16, 16)
    for y in range(16):
        for x in range(16):
            # 向きのない細かいむら (ブロックごとに回転させても模様がつながって見える)
            r = hash2(x, y, seed)
            col = pick(palette, r, (0.44, 0.30, 0.18, 0.08))
            n = 0.97 + 0.06 * hash2(x, y, seed + 7)
            put(img, x, y, mul(col, n))
    return img


def dirt_pixel(x, y, seed):
    r = hash2(x, y, seed)
    col = pick(DIRT, r, (0.40, 0.25, 0.15, 0.08, 0.12))
    return mul(col, 0.96 + 0.08 * hash2(x, y, seed + 3))


def turf_side(palette, seed):
    img = new_image(16, 16)
    for x in range(16):
        depth = 2 + int(hash2(x, 0, seed + 11) * 3)  # 草のかぶさり 2..4px
        for y in range(16):
            if y < depth:
                col = pick(palette, hash2(x, y, seed), (0.44, 0.30, 0.18, 0.08))
                if y == depth - 1:
                    col = mul(col, 0.82)
                put(img, x, y, col)
            else:
                put(img, x, y, dirt_pixel(x, y, seed + 5))
    return img


def dirt_track_top(seed):
    img = new_image(16, 16)
    for y in range(16):
        for x in range(16):
            r = hash2(x, y, seed)
            col = pick(SAND, r, (0.38, 0.26, 0.16, 0.12, 0.08))
            n = 0.97 + 0.06 * hash2(x, y, seed + 2)
            put(img, x, y, mul(col, n))
    # 蹄の跡 (小さなくぼみ)
    for (cx, cy) in ((3, 4), (11, 10)):
        for (dx, dy, f) in ((0, 0, 0.80), (1, 0, 0.84), (0, 1, 0.88), (1, 1, 0.92), (2, 0, 1.06), (2, 1, 1.05)):
            x, y = (cx + dx) % 16, (cy + dy) % 16
            put(img, x, y, mul(img[y, x][:3], f))
    return img


def dirt_track_side(seed):
    img = new_image(16, 16)
    for y in range(16):
        layer = 0.90 - 0.012 * y + (0.05 if y % 5 == 0 else 0.0)
        for x in range(16):
            col = pick(SAND, hash2(x, y, seed), (0.34, 0.26, 0.14, 0.14, 0.12))
            put(img, x, y, mul(col, layer * (0.96 + 0.08 * hash2(x, y, seed + 1))))
    return img


def rail():
    img = new_image(16, 16)
    base = (244, 244, 240)
    for y in range(16):
        for x in range(16):
            f = 0.985 + 0.03 * hash2(x, y, 31)
            # 横木 (v 1..4): 上が明るく下が影
            if y == 1:
                f *= 1.04
            elif y == 3:
                f *= 0.86
            elif y == 2:
                f *= 0.97
            elif y >= 4:
                # 柱: 左右で丸みの陰影、下のほうは少し汚れ
                f *= 0.99 if x % 2 == 0 else 0.90
                f *= 1.0 - 0.012 * max(0, y - 9)
            else:
                f *= 0.95
            put(img, x, y, mul(base, f))
    return img


CYL5 = [0.80, 0.94, 1.02, 0.98, 0.84]
CYL6 = [0.78, 0.92, 1.02, 1.00, 0.94, 0.80]


def pole(bands, cyl, cap_color, fill):
    """柱のテクスチャ。左 (x=1..) に側面の縞、右上に上面。bands(y) → 色"""
    img = new_image(16, 16)
    rect(img, 0, 0, 16, 16, rgba(fill))
    n = len(cyl)
    for y in range(16):
        col = bands(y)
        for i in range(n):
            f = cyl[i] * (0.98 + 0.04 * hash2(i, y, 41))
            put(img, 1 + i, y, mul(col, f))
        # 縞の外側も同じ色でぼかしておく (ミップマップのにじみ対策)
        put(img, 0, y, mul(col, cyl[0]))
        put(img, 1 + n, y, mul(col, cyl[-1]))
    for y in range(n):
        for x in range(n):
            edge = x in (0, n - 1) or y in (0, n - 1)
            put(img, 9 + x, 1 + y, mul(cap_color, 0.82 if edge else 1.0))
    return img


def finish_post():
    white = (238, 238, 232)
    gold = (224, 180, 62)
    return pole(lambda y: gold if y % 8 < 2 else white, CYL5, gold, white)


def furlong_pole():
    white = (240, 240, 236)
    red = (208, 46, 42)
    return pole(lambda y: red if (y // 4) % 2 == 0 else white, CYL6, white, white)


def goal_board():
    s = 32
    img = new_image(s, s)
    gold = (226, 184, 66)
    crimson = (150, 24, 38)
    for y in range(s):
        for x in range(s):
            d = min(x, y, s - 1 - x, s - 1 - y)
            if d == 0:
                col = mul(gold, 1.12 if (x == 0 or y == 0) else 0.70)
            elif d == 1:
                col = mul(gold, 0.95)
            elif d == 2:
                col = mul(gold, 0.72)
            else:
                col = mul(crimson, 0.92 + 0.14 * (1.0 - y / s) + 0.04 * hash2(x, y, 51))
            put(img, x, y, col)
    # 冠 (小さな王冠)
    crown = ["1.1.1.1", "1111111", "1111111"]
    for j, row in enumerate(crown):
        for i, ch in enumerate(row):
            if ch == "1":
                put(img, 12 + i, 4 + j, mul(gold, 1.08))
    w = text_width("GOAL", "5x7")
    x0 = (s - w) // 2
    draw_text(img, x0 + 1, 11, "GOAL", (70, 8, 16), "5x7")
    draw_text(img, x0, 10, "GOAL", (250, 248, 240), "5x7")
    # 市松 (チェッカーフラッグ)
    for y in range(20, 28):
        for x in range(4, 28):
            c = ((x - 4) // 2 + (y - 20) // 2) % 2
            put(img, x, y, (244, 244, 240) if c == 0 else (26, 26, 30))
    return img


def goal_board_edge():
    img = new_image(16, 16)
    gold = (226, 184, 66)
    for y in range(16):
        for x in range(16):
            f = 0.86 + 0.18 * hash2(x // 2, y // 2, 61) * 0.5 + (0.10 if x in (6, 7) else 0.0)
            put(img, x, y, mul(gold, f))
    return img


def track_lamp():
    img = new_image(16, 16)
    frame = (58, 62, 70)
    for y in range(16):
        for x in range(16):
            if x % 5 == 0 or y % 5 == 0:
                put(img, x, y, mul(frame, 0.9 + 0.2 * hash2(x, y, 71)))
            else:
                cx = (x % 5) - 2.5
                cy = (y % 5) - 2.5
                d = (cx * cx + cy * cy) ** 0.5
                col = lerp((255, 255, 240), (255, 238, 170), clamp(d / 2.6))
                put(img, x, y, col)
    return img


FRAME = [(255, 255, 255), (43, 43, 43), (226, 58, 46), (47, 111, 222), (242, 208, 36), (47, 168, 79), (242, 138, 30), (245, 140, 182)]


def terminal_front():
    s = 32
    img = new_image(s, s)
    body = (62, 70, 88)
    for y in range(s):
        for x in range(s):
            f = 0.94 + 0.08 * hash2(x // 2, y // 2, 81) + (0.10 if (x == 0 or y == 0) else 0.0) - (0.16 if (x == s - 1 or y == s - 1) else 0.0)
            if y >= 29:
                f *= 0.72
            put(img, x, y, mul(body, f))
    # 画面
    rect(img, 3, 2, 29, 17, rgba((30, 34, 44)))
    rect(img, 4, 3, 28, 16, rgba((10, 26, 20)))
    rows = [(1, "3.4"), (5, "12.8")]
    for k, (frame, odds) in enumerate(rows):
        y = 4 + k * 6
        rect(img, 5, y, 8, y + 5, rgba(FRAME[frame - 1]))
        draw_text(img, 10, y, str(frame), (120, 255, 150), "3x5")
        w = text_width(odds, "3x5")
        draw_text(img, 27 - w, y, odds, (255, 214, 90), "3x5")
    # 画面の反射
    for i in range(5):
        put(img, 23 + i, 3, (40, 70, 60))
    # 馬券の出口
    rect(img, 5, 20, 18, 22, rgba((14, 14, 18)))
    rect(img, 7, 21, 16, 25, rgba((246, 242, 226)))
    rect(img, 7, 22, 16, 23, rgba((214, 60, 54)))
    for i in (8, 10, 11, 13):
        put(img, i, 24, (60, 60, 66))
    # テンキー
    for by in range(3):
        for bx in range(3):
            x0 = 20 + bx * 3
            y0 = 19 + by * 3
            col = (196, 200, 208)
            if (bx, by) == (2, 2):
                col = (64, 190, 96)
            elif (bx, by) == (0, 2):
                col = (214, 70, 62)
            rect(img, x0, y0, x0 + 2, y0 + 2, rgba(col))
            put(img, x0 + 1, y0 + 1, mul(col, 0.75))
    # コイン投入口
    rect(img, 5, 26, 9, 27, rgba((14, 14, 18)))
    put(img, 11, 26, (236, 196, 70))
    put(img, 12, 26, (200, 160, 50))
    return img


def terminal_side(top=False):
    img = new_image(16, 16)
    body = (62, 70, 88)
    for y in range(16):
        for x in range(16):
            f = 0.94 + 0.08 * hash2(x, y, 91 if top else 92)
            if x == 0 or y == 0:
                f += 0.10
            if x == 15 or y == 15:
                f -= 0.16
            if top:
                if 3 <= x <= 12 and 3 <= y <= 12:
                    f += 0.07
                    if x in (3, 12) or y in (3, 12):
                        f -= 0.16
            else:
                if 3 <= x <= 12 and y in (4, 6, 8):
                    f -= 0.30
                if y >= 14:
                    f *= 0.78
            put(img, x, y, mul(body, f))
    if not top:
        for (x, y) in ((1, 1), (14, 1), (1, 12), (14, 12)):
            put(img, x, y, (150, 156, 170))
    return img


# ------------------------------------------------------------------ アイテム

def items():
    out = {}
    out["whip"] = sprite([
        "..............ll",
        ".............lLl",
        "............kll.",
        "...........kK...",
        "..........kK....",
        ".........kK.....",
        "........kK......",
        ".......kK.......",
        "......kK........",
        ".....kK.........",
        "....kK..........",
        "...bB...........",
        "..bB............",
        ".bB.............",
        "gB..............",
        "g...............",
    ], {"k": (34, 34, 40), "K": (78, 78, 88), "b": (126, 76, 42), "B": (88, 52, 30), "g": (214, 176, 84),
        "l": (160, 62, 42), "L": (200, 96, 66)})
    out["betting_ticket"] = sprite([
        "................",
        "................",
        ".oooooooooooooo.",
        ".owwwwwwwwwwwwo.",
        ".orrrrrrrrrrrro.",
        ".owwwwwwwwwwwwo.",
        ".owkkwkkkwwkkwo.",
        ".owwwwwwwwwwwwo.",
        ".owkkkkwwkkwkwo.",
        ".owwwwwwwwwwwwo.",
        ".owggggggwyyywo.",
        ".owwwwwwwwwwwwo.",
        ".oooooooooooooo.",
        "..ssssssssssssss",
        "................",
        "................",
    ], {"w": (248, 244, 228), "o": (196, 186, 150), "r": (212, 58, 52), "k": (56, 56, 64), "g": (62, 160, 92),
        "y": (240, 200, 60), "s": (0, 0, 0, 60)})
    out["race_program"] = sprite([
        "................",
        "..ooooooooooo...",
        "..oGGGGGGGGGod..",
        "..oGwGwwGwGGod..",
        "..oGGGGGGGGGod..",
        "..owwwwwwwwwod..",
        "..owkkkwkkkwod..",
        "..owwwwwwwwwod..",
        "..owrkkkkwkwod..",
        "..owwwwwwwwwod..",
        "..owkkwkkkkwod..",
        "..owwwwwwwwwod..",
        "..owbkkkwkkwod..",
        "..owwwwwwwwwod..",
        "..oooooooooood..",
        "...ddddddddddd..",
    ], {"w": (246, 240, 220), "o": (188, 178, 144), "d": (150, 142, 112), "G": (38, 124, 74), "k": (70, 70, 78),
        "r": (212, 58, 52), "b": (47, 111, 222)})
    out["starter_flag"] = sprite([
        "................",
        "...grrrrrrrr....",
        "...sRrrrrrrrr...",
        "...srrrrrrrrrr..",
        "...sRrrrrrrrrr..",
        "...srrrrrrrrr...",
        "...sRrrrrrrr....",
        "...srrrrrr......",
        "...s............",
        "...s............",
        "...s............",
        "...s............",
        "...s............",
        "...s............",
        "...S............",
        "................",
    ], {"r": (214, 44, 40), "R": (168, 30, 30), "s": (150, 108, 66), "S": (104, 72, 44), "g": (226, 184, 66)})
    return out


def generate():
    save(turf_top(TURF_LIGHT, 1), "block", "turf_light_top.png")
    save(turf_top(TURF_DARK, 2), "block", "turf_dark_top.png")
    save(turf_side(TURF_LIGHT, 3), "block", "turf_light_side.png")
    save(turf_side(TURF_DARK, 4), "block", "turf_dark_side.png")
    save(dirt_track_top(5), "block", "dirt_track_top.png")
    save(dirt_track_side(6), "block", "dirt_track_side.png")
    save(rail(), "block", "rail.png")
    save(finish_post(), "block", "finish_post.png")
    save(furlong_pole(), "block", "furlong_pole.png")
    save(goal_board(), "block", "goal_board.png")
    save(goal_board_edge(), "block", "goal_board_edge.png")
    save(track_lamp(), "block", "track_lamp.png")
    save(terminal_front(), "block", "betting_terminal_front.png")
    save(terminal_side(False), "block", "betting_terminal_side.png")
    save(terminal_side(True), "block", "betting_terminal_top.png")
    for name, img in items().items():
        save(img, "item", name + ".png")
