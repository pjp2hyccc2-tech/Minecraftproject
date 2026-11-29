"""馬・騎手・発馬機のテクスチャ。
モデルの UV は 64x64 (発馬機は 128x128) の単位で決まっているが、画像はその 2 倍の解像度で描く
(Minecraft は UV を割合で扱うので、高解像度の画像をそのまま使える)。"""
import math

from .common import (clamp, draw_text, gauss, hash2, lerp, mul, new_image, paint_box, box_faces, put, rect, rgba, save, smooth,
                     text_width, vnoise)

S = 2  # 画像の倍率

COATS = {
    # 鹿毛
    "kage": dict(body=(138, 74, 36), belly=(152, 88, 46), points=(30, 24, 22), mane=(26, 21, 19), muzzle=(50, 36, 30), hoof=(40, 34, 32)),
    # 黒鹿毛
    "kurokage": dict(body=(88, 50, 31), belly=(102, 60, 37), points=(24, 20, 19), mane=(21, 17, 16), muzzle=(42, 30, 26), hoof=(36, 31, 29)),
    # 青鹿毛
    "aokage": dict(body=(50, 37, 33), belly=(70, 48, 37), points=(22, 19, 19), mane=(19, 16, 16), muzzle=(78, 52, 38), hoof=(32, 29, 28)),
    # 青毛
    "aoge": dict(body=(33, 32, 38), belly=(39, 38, 44), points=(22, 22, 27), mane=(17, 17, 22), muzzle=(28, 27, 33), hoof=(30, 29, 32)),
    # 栗毛
    "kurige": dict(body=(180, 100, 46), belly=(194, 116, 58), points=(170, 94, 44), mane=(200, 128, 64), muzzle=(124, 74, 48), hoof=(96, 74, 56)),
    # 栃栗毛
    "tochikurige": dict(body=(116, 62, 36), belly=(128, 72, 42), points=(106, 58, 34), mane=(154, 108, 70), muzzle=(78, 44, 32), hoof=(72, 56, 44)),
    # 芦毛
    "ashige": dict(body=(170, 172, 180), belly=(194, 196, 200), points=(96, 98, 108), mane=(124, 126, 136), muzzle=(88, 86, 94), hoof=(62, 60, 64)),
    # 白毛
    "shiroge": dict(body=(238, 236, 230), belly=(246, 245, 240), points=(232, 230, 224), mane=(250, 249, 245), muzzle=(228, 182, 176), hoof=(198, 182, 162)),
}

LEATHER = (82, 48, 30)
STRAP = (44, 28, 22)
STEEL = (188, 192, 202)


def dapple(u, v, seed):
    """芦毛の銭形模様 (0..1)"""
    cu = math.floor(u / 3.0)
    cv = math.floor(v / 3.0)
    best = 9.0
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            px = (cu + a + 0.5 + 0.7 * (hash2(cu + a, cv + b, seed) - 0.5)) * 3.0
            py = (cv + b + 0.5 + 0.7 * (hash2(cu + a, cv + b, seed + 1) - 0.5)) * 3.0
            d = math.hypot(u - px, v - py)
            if d < best:
                best = d
    return smooth(1.35, 0.55, best)


def horse_coat(name):
    p = COATS[name]
    seed = sum(ord(ch) for ch in name) * 7
    img = new_image(64 * S, 64 * S)
    grey = name == "ashige"
    body_c, belly_c, points_c, mane_c, muzzle_c, hoof_c = p["body"], p["belly"], p["points"], p["mane"], p["muzzle"], p["hoof"]

    def nz(i, j, k):
        return 0.965 + 0.07 * hash2(i, j, seed + k)

    def body(face, x, y, z, i, j, w, h):
        col = body_c
        if face in ("left", "right"):
            l = 1.10 - 0.26 * y
            col = lerp(col, belly_c, smooth(0.60, 1.0, y) * 0.8)
            l -= 0.10 * gauss(z, y, 0.17 + 0.10 * (y - 0.5), 0.55, 0.030, 0.42)   # 肩の線
            l += 0.07 * gauss(z, y, 0.45, 0.40, 0.20, 0.30)                        # 胴の張り
            l -= 0.09 * gauss(z, y, 0.70, 0.72, 0.050, 0.36)                       # ひばらの影
            l += 0.13 * gauss(z, y, 0.88, 0.28, 0.085, 0.22)                       # 尻のつや
            if grey:
                l += 0.11 * dapple(z * 22.0, y * 10.0, seed) * smooth(0.95, 0.5, y)
        elif face == "top":
            l = 1.13 - 0.10 * abs(x - 0.5) * 2.0
            l -= 0.05 * math.exp(-((x - 0.5) / 0.06) ** 2)                        # 背骨
            l += 0.08 * math.exp(-((z - 0.88) / 0.10) ** 2)
            if grey:
                l += 0.09 * dapple(z * 22.0, x * 10.0 + 40.0, seed)
        elif face == "bottom":
            col = belly_c
            l = 0.72
        elif face == "front":
            l = 1.02 - 0.16 * y
            l -= 0.08 * math.exp(-((x - 0.5) / 0.06) ** 2) * smooth(0.2, 0.9, y)   # 胸の谷
        else:
            l = 0.95 - 0.14 * y
            l -= 0.10 * math.exp(-((x - 0.5) / 0.07) ** 2)
            if grey:
                l += 0.09 * dapple(x * 10.0 + 80.0, y * 10.0, seed)
        return mul(col, l * nz(i, j, 1 + ord(face[0])))

    def neck(face, x, y, z, i, j, w, h):
        col = body_c
        if face in ("left", "right"):
            l = 1.04 - 0.10 * y
            l -= 0.10 * smooth(0.35, 0.0, z)                                        # のど側
            l += 0.05 * gauss(z, y, 0.55, 0.5, 0.25, 0.4)
            if z > 0.88:
                col = lerp(body_c, mane_c, 0.65)
            if grey:
                l += 0.09 * dapple(z * 7.0 + 20.0, y * 12.0, seed + 5)
        elif face == "front":
            l = 0.92 - 0.08 * y
        elif face == "back":
            col = lerp(body_c, mane_c, 0.75)
            l = 0.95
        elif face == "top":
            l = 1.0
        else:
            l = 0.80
        return mul(col, l * nz(i, j, 20 + ord(face[0])))

    def mane(face, x, y, z, i, j, w, h):
        streak = 0.84 + 0.30 * hash2(i, 0, seed + 30 + ord(face[0]))
        streak *= 0.95 + 0.10 * vnoise(i * 1.3, j / 3.0, seed + 31)
        l = streak * (1.06 - 0.12 * y)
        if face == "top":
            l *= 1.08
        return mul(mane_c, l)

    def head(face, x, y, z, i, j, w, h):
        col = body_c
        zu = z * 7.0
        yu = y * 5.0
        if face in ("left", "right"):
            l = 1.06 - 0.16 * y
            l += 0.08 * gauss(z, y, 0.70, 0.62, 0.16, 0.25)                        # ほお
            l -= 0.07 * gauss(z, y, 0.36, 0.34, 0.16, 0.20)                        # 目のくぼみ
            if 2.0 <= zu < 3.5 and 1.5 <= yu < 2.5:
                if 2.0 <= zu < 2.5 and yu < 2.0:
                    return (236, 236, 232)                                         # 目の光
                return (22, 17, 15)
            if 1.5 <= zu < 4.0 and 1.0 <= yu < 1.5:
                l *= 0.80                                                          # まぶたの影
        elif face == "top":
            l = 1.10 - 0.06 * abs(x - 0.5) * 2.0
            if z > 0.60 + 0.9 * abs(x - 0.5):                                      # 前髪
                col = mane_c
                l = 0.88 + 0.26 * hash2(i, 0, seed + 40)
        elif face == "front":
            l = 0.90
        elif face == "back":
            l = 0.92
            if abs(x - 0.5) < 0.2:
                col = lerp(body_c, mane_c, 0.7)
        else:
            l = 0.74
        return mul(col, l * nz(i, j, 40 + ord(face[0])))

    def mouth(face, x, y, z, i, j, w, h):
        t = smooth(0.80, 0.15, z)
        col = lerp(body_c, muzzle_c, t)
        if face in ("left", "right"):
            l = 1.04 - 0.14 * y
            if 0.70 <= y < 0.80 and z < 0.62:
                l *= 0.62                                                          # 口の線
            if z < 0.22 and 0.20 <= y < 0.42:
                l *= 0.80
        elif face == "front":
            col = muzzle_c
            l = 1.02 - 0.10 * y
            if (0.10 < x < 0.38 or 0.62 < x < 0.90) and 0.20 <= y < 0.40:
                return mul(muzzle_c, 0.42)                                         # 鼻の穴
            if 0.70 <= y < 0.80:
                l *= 0.62
        elif face == "top":
            l = 1.08
        elif face == "bottom":
            l = 0.72
        else:
            l = 0.9
        return mul(col, l * nz(i, j, 50 + ord(face[0])))

    def leg(face, x, y, z, i, j, w, h):
        if face == "top":
            return mul(body_c, 0.9 * nz(i, j, 60))
        if face == "bottom":
            return mul(hoof_c, 0.70)
        a = z if face in ("left", "right") else x
        round_l = 0.88 + 0.18 * (1.0 - abs(a - 0.5) * 2.0)
        if j >= h - 3 * S // 2:                                                    # 蹄
            l = round_l * (1.22 if j == h - 3 * S // 2 else 1.0)
            return mul(hoof_c, l)
        col = lerp(body_c, points_c, smooth(0.28, 0.60, y))
        l = round_l
        l += 0.07 * math.exp(-((y - 0.47) / 0.05) ** 2)                            # ひざ
        l += 0.05 * math.exp(-((y - 0.78) / 0.035) ** 2)                           # 球節
        l *= 1.03 - 0.06 * y
        return mul(col, l * nz(i, j, 61 + ord(face[0])))

    def tail(face, x, y, z, i, j, w, h):
        streak = 0.82 + 0.32 * hash2(i, 0, seed + 70 + ord(face[0]))
        streak *= 0.94 + 0.12 * vnoise(i * 1.1, j / 4.0, seed + 71)
        col = lerp(body_c, mane_c, smooth(0.0, 0.10, y))
        return mul(col, streak * (1.05 - 0.12 * y))

    def ear(face, x, y, z, i, j, w, h):
        if face == "front" and 0.2 < x < 0.8 and y > 0.25:
            return mul(lerp(muzzle_c, (70, 46, 40), 0.5), 0.9)
        return mul(lerp(body_c, points_c, smooth(0.5, 0.0, y) * 0.5), 0.95 * nz(i, j, 80))

    def saddle(face, x, y, z, i, j, w, h):
        if face == "top":
            e = ((x - 0.5) / 0.30) ** 2 + ((z - 0.48) / 0.36) ** 2
            if e <= 1.0:
                l = 1.12 - 0.36 * e + (0.16 if z < 0.24 else 0.0)
                return mul(LEATHER, l)
            return None
        if face in ("left", "right"):
            if y < 0.24 and abs(z - 0.45) < 0.19:
                return mul(LEATHER, 0.98 - 0.9 * y)                                # あおり革
            if abs(z - 0.45) < 0.058:
                return mul(STRAP, 1.25 if j % 3 == 0 else 1.0)                     # 腹帯
        return None

    def bridle(face, x, y, z, i, j, w, h):
        if face in ("left", "right"):
            if abs(z - 0.30) < 0.09:
                return STRAP                                                       # ほお革
            if y < 0.2 and z >= 0.30:
                return STRAP
            return None
        if face == "top":
            if abs(z - 0.36) < 0.09 or abs(z - 0.86) < 0.085:
                return STRAP                                                       # 額革・項革
        return None

    def noseband(face, x, y, z, i, j, w, h):
        if face in ("left", "right", "top", "bottom") and abs(z - 0.5) < 0.26:
            return STRAP
        return None

    def bit(face, x, y, z, i, j, w, h):
        return mul(STEEL, 0.75 + 0.35 * hash2(i, j, 90))

    def rein(face, x, y, z, i, j, w, h):
        if face in ("left", "right") and h // 3 <= j < h - h // 3:
            return STRAP
        return None

    paint_box(img, S, 0, 32, 10, 10, 22, body)
    paint_box(img, S, 0, 35, 4, 12, 7, neck)
    paint_box(img, S, 0, 13, 6, 5, 7, head)
    paint_box(img, S, 56, 36, 2, 16, 2, mane)
    paint_box(img, S, 0, 25, 4, 5, 5, mouth)
    paint_box(img, S, 48, 21, 4, 11, 4, leg)
    paint_box(img, S, 42, 36, 3, 14, 4, tail)
    paint_box(img, S, 19, 16, 2, 3, 1, ear)
    paint_box(img, S, 26, 0, 10, 9, 9, saddle)
    paint_box(img, S, 1, 1, 6, 5, 6, bridle)
    paint_box(img, S, 19, 0, 4, 5, 2, noseband)
    paint_box(img, S, 29, 5, 1, 2, 2, bit)
    paint_box(img, S, 32, 2, 0, 3, 16, rein)
    return img


WHITE_MARK = (246, 244, 238)


def horse_marking(kind):
    """1: 流星  2: 四白 (白い脚)  3: 流星 + 四白  4: 星"""
    img = new_image(64 * S, 64 * S)
    blaze = kind in (1, 3)
    socks = kind in (2, 3)
    star = kind == 4

    def white(i, j, k, alpha=255):
        f = 0.95 + 0.05 * hash2(i, j, 100 + k)
        return rgba(mul(WHITE_MARK, f), alpha)

    def head(face, x, y, z, i, j, w, h):
        if face != "top":
            return None
        if blaze:
            width = 0.15 + 0.10 * math.exp(-((z - 0.42) / 0.14) ** 2)
            if z < 0.62 and abs(x - 0.5) < width:
                return white(i, j, 1)
        if star:
            if abs(x - 0.5) + abs(z - 0.38) * 0.9 < 0.20:
                return white(i, j, 2)
        return None

    def mouth(face, x, y, z, i, j, w, h):
        if not blaze:
            return None
        if face == "top" and abs(x - 0.5) < 0.24:
            return white(i, j, 3)
        if face == "front" and abs(x - 0.5) < 0.13 and y < 0.5:
            return white(i, j, 4, 235)
        return None

    def leg(face, x, y, z, i, j, w, h):
        if not socks or face in ("top", "bottom"):
            return None
        if j >= h - 3 * S // 2:
            return None                                                            # 蹄はそのまま
        a = z if face in ("left", "right") else x
        edge = 0.60 + 0.05 * (hash2(i, 0, 110 + ord(face[0])) - 0.5)
        if y > edge:
            l = 0.88 + 0.16 * (1.0 - abs(a - 0.5) * 2.0)
            return rgba(mul(WHITE_MARK, l), 255)
        return None

    paint_box(img, S, 0, 13, 6, 5, 7, head)
    paint_box(img, S, 0, 25, 4, 5, 5, mouth)
    paint_box(img, S, 48, 21, 4, 11, 4, leg)
    return img


CLOTH = (247, 247, 243)
CLOTH_TRIM = (214, 172, 62)


def horse_number(number):
    """ゼッケン (鞍の下の布) と馬番"""
    img = new_image(64 * S, 64 * S)

    def cloth(face, x, y, z, i, j, w, h):
        if face == "top":
            e = ((x - 0.5) / 0.30) ** 2 + ((z - 0.48) / 0.36) ** 2
            if e <= 1.0:
                return None                                                        # 鞍が見えるように空ける
            if i in (0, w - 1) or j in (0, h - 1):
                return CLOTH_TRIM
            return mul(CLOTH, 0.95 + 0.05 * hash2(i, j, 120))
        if face in ("left", "right"):
            bottom = h - 4
            if j > bottom:
                return None
            if y < 0.24 and abs(z - 0.45) < 0.19:
                return None                                                        # あおり革の下
            if j == bottom or i in (0, w - 1):
                return CLOTH_TRIM
            return mul(CLOTH, 1.0 - 0.10 * y)
        return None

    paint_box(img, S, 26, 0, 10, 9, 9, cloth)
    faces = box_faces(26, 0, 10, 9, 9)
    text = str(number)
    tw = text_width(text, "bold")
    for name in ("left", "right"):
        u, v, w, h = faces[name]
        x0 = u * S + (w * S - tw) // 2
        y0 = v * S + 5
        draw_text(img, x0, y0, text, (20, 20, 24), "bold")
    return img


# ------------------------------------------------------------------ 騎手 (プレイヤーと同じ 64x64 のスキン配置)

SKIN = (238, 190, 152)
HAIR = (52, 38, 30)
BREECHES = (250, 250, 246)
BOOT = (30, 30, 36)
PART = {
    "head": (0, 0, 8, 8, 8),
    "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4),
    "right_arm": (40, 16, 4, 12, 4),
    "left_arm": (32, 48, 4, 12, 4),
    "right_leg": (0, 16, 4, 12, 4),
    "left_leg": (16, 48, 4, 12, 4),
}


def paint_part(img, name, fn):
    u, v, dx, dy, dz = PART[name]
    paint_box(img, S, u, v, dx, dy, dz, fn)


def jockey_base():
    img = new_image(64 * S, 64 * S)

    def head(face, x, y, z, i, j, w, h):
        n = 0.97 + 0.05 * hash2(i, j, 200 + ord(face[0]))
        if face == "top":
            return mul(HAIR, n)
        if face == "bottom":
            return mul(SKIN, 0.82)
        if face == "front":
            if y < 0.30:
                return mul(HAIR, n)
            # 目 (16x16px の顔)
            if j in (8, 9):
                if i in (3, 12):
                    return (250, 250, 250)
                if i in (4, 11):
                    return (40, 30, 28) if j == 8 or True else None
            if j == 7 and (3 <= i <= 5 or 10 <= i <= 12):
                return mul(HAIR, 1.0)                                              # まゆ
            if j == 12 and 6 <= i <= 9:
                return (176, 104, 96)                                              # 口
            if j in (10, 11) and i in (7, 8):
                return mul(SKIN, 0.90)                                             # 鼻
            return mul(SKIN, (1.02 - 0.08 * y) * n)
        if face == "back":
            return mul(HAIR, n) if y < 0.72 else mul(SKIN, 0.90 * n)
        # 横
        if y < 0.42 or (z > 0.70 and y < 0.70):
            return mul(HAIR, n)
        if 0.40 < z < 0.62 and 0.45 < y < 0.68:
            return mul(SKIN, 0.86)                                                 # 耳
        return mul(SKIN, (1.0 - 0.06 * y) * n)

    def hat(face, x, y, z, i, j, w, h):
        # あごひも
        if face in ("left", "right") and y > 0.55 and abs(z - 0.42) < 0.07:
            return (36, 36, 42)
        if face == "bottom" and abs(z - 0.42) < 0.07:
            return (36, 36, 42)
        return None

    def body(face, x, y, z, i, j, w, h):
        return mul((236, 236, 232), 1.0 - 0.08 * y)

    def arm(face, x, y, z, i, j, w, h):
        if face == "bottom" or y > 0.84:
            return mul(SKIN, 0.95)                                                 # 手
        return mul((236, 236, 232), 1.0 - 0.06 * y)

    def leg(face, x, y, z, i, j, w, h):
        if face == "bottom":
            return (18, 18, 22)
        if face == "top":
            return BREECHES
        a = z if face in ("left", "right") else x
        round_l = 0.90 + 0.14 * (1.0 - abs(a - 0.5) * 2.0)
        if y > 0.56:
            if y < 0.62:
                return mul((120, 72, 44), round_l)                                 # ブーツの折り返し
            l = round_l * (1.25 if (0.80 < y < 0.86 and face == "front") else 1.0)
            return mul(BOOT, l * 1.2)
        return mul(BREECHES, round_l * (1.0 - 0.06 * y))

    paint_part(img, "head", head)
    paint_part(img, "hat", hat)
    paint_part(img, "body", body)
    for name in ("right_arm", "left_arm"):
        paint_part(img, name, arm)
    for name in ("right_leg", "left_leg"):
        paint_part(img, name, leg)
    return img


def jockey_silk_base():
    """勝負服の地 (白で描いて、ゲーム内で色を掛ける)"""
    img = new_image(64 * S, 64 * S)

    def body(face, x, y, z, i, j, w, h):
        l = 1.0 - 0.10 * y
        if face in ("front", "back"):
            l -= 0.06 * abs(x - 0.5) * 2.0
            if face == "front" and y < 0.16 and abs(x - 0.5) < 0.16 - y * 0.8:
                l *= 0.74                                                          # えり
            if face == "front" and abs(x - 0.5) < 0.035 and y > 0.14:
                l *= 0.90                                                          # 前合わせ
        elif face in ("left", "right"):
            l *= 0.90
        elif face == "bottom":
            l = 0.70
        v = 255 * clamp(l, 0.0, 1.0)
        return (v, v, v)

    def arm(face, x, y, z, i, j, w, h):
        if face == "bottom" or y > 0.84:
            return None
        a = z if face in ("left", "right") else x
        l = (0.90 + 0.10 * (1.0 - abs(a - 0.5) * 2.0)) * (1.0 - 0.08 * y)
        if 0.78 < y <= 0.84:
            l *= 0.80                                                              # そで口
        v = 255 * clamp(l, 0.0, 1.0)
        return (v, v, v)

    paint_part(img, "body", body)
    paint_part(img, "right_arm", arm)
    paint_part(img, "left_arm", arm)
    return img


def jockey_silk_pattern(kind):
    """0: 無地  1: 縦縞  2: 二本輪  3: たすき  4: 水玉  5: 山形 + 袖"""
    img = new_image(64 * S, 64 * S)
    on = (255, 255, 255, 255)

    def body(face, x, y, z, i, j, w, h):
        if face in ("top", "bottom"):
            return None
        if kind == 1:
            if face in ("front", "back"):
                return on if i in (2, 3, 7, 8, 12, 13) else None
            return on if i in (3, 4) else None
        if kind == 2:
            return on if j in (5, 6, 7, 14, 15, 16) else None
        if kind == 3:
            if face == "front":
                d = (x - (0.08 + 0.84 * y))
                return on if abs(d) < 0.14 else None
            if face == "back":
                d = (x - (0.92 - 0.84 * y))
                return on if abs(d) < 0.14 else None
            return None
        if kind == 4:
            cx = i // 2
            cy = j // 2
            if cy % 3 == 1 and (cx + (cy // 3) * 2) % 4 == 1:
                return on
            return None
        if kind == 5:
            if face in ("front", "back"):
                for base in (0.18, 0.50):
                    d = y - (base + 0.36 * (0.5 - abs(x - 0.5)))
                    if 0.0 <= d < 0.13:
                        return on
            return None
        return None

    def arm(face, x, y, z, i, j, w, h):
        if face == "bottom" or y > 0.84:
            return None
        if kind == 1:
            return on if face != "top" and i in (3, 4) else None
        if kind == 2:
            return on if face != "top" and j in (5, 6, 7, 14, 15, 16) else None
        if kind == 4:
            if face == "top":
                return None
            cx = i // 2
            cy = j // 2
            return on if cy % 3 == 1 and (cx + (cy // 3) * 2) % 4 == 1 else None
        if kind == 5:
            return on
        return None

    if kind != 0:
        paint_part(img, "body", body)
        paint_part(img, "right_arm", arm)
        paint_part(img, "left_arm", arm)
    return img


def jockey_cap():
    """ヘルメットの帽子カバー (白で描いて枠色を掛ける)"""
    img = new_image(64 * S, 64 * S)

    def hat(face, x, y, z, i, j, w, h):
        if face == "bottom":
            return None
        if face == "top":
            l = 1.0 - 0.10 * (abs(x - 0.5) + abs(z - 0.5))
            if abs(x - 0.5) < 0.07 and abs(z - 0.5) < 0.07:
                l = 0.70                                                           # 天ボタン
            elif abs(x - 0.5) < 0.035 or abs(z - 0.5) < 0.035:
                l *= 0.90                                                          # 縫い目
            v = 255 * l
            return (v, v, v)
        limit = 0.44 if face == "front" else 0.58
        if y < limit:
            l = 0.96 - 0.16 * y
            if face == "front" and y > limit - 0.07:
                l = 0.66                                                           # ふち
            if face != "front" and y > limit - 0.07:
                l = 0.74
            v = 255 * l
            return (v, v, v)
        if face == "front" and y < limit + 0.12 and 0.08 < x < 0.92:
            v = 255 * 0.56                                                         # つば
            return (v, v, v)
        return None

    paint_part(img, "hat", hat)
    return img


# ------------------------------------------------------------------ 発馬機 (128x128 の UV, 画像は 2 倍)

GATE_GREEN = (40, 112, 72)
GATE_PAD = (206, 212, 204)
GATE_PIPE = (224, 226, 230)


def starting_gate():
    img = new_image(128 * S, 128 * S)

    def metal(col, i, j, k, l=1.0):
        return mul(col, l * (0.95 + 0.08 * hash2(i, j, 300 + k)))

    def post(face, x, y, z, i, j, w, h):
        if face in ("top", "bottom"):
            return metal(GATE_GREEN, i, j, 1, 0.85)
        a = z if face in ("left", "right") else x
        l = 0.86 + 0.26 * (1.0 - abs(a - 0.5) * 2.0)
        if y > 0.93:
            return metal((34, 34, 38), i, j, 2, l)                                 # 足もと
        if 0.30 < y < 0.34 or 0.62 < y < 0.66:
            return metal((232, 232, 228), i, j, 3, l)                              # 白い帯
        return metal(GATE_GREEN, i, j, 4, l)

    def wall(face, x, y, z, i, j, w, h):
        if face in ("left", "right"):
            if i < S or i >= w - S or j < S or j >= h - S:
                return metal(GATE_GREEN, i, j, 5)
            l = 1.0 - 0.10 * y
            if (i // S) % 11 == 5:
                l *= 0.88                                                          # パッドの縫い目
            if j in (h // 2, h // 2 - 1):
                l *= 0.90
            return metal(GATE_PAD, i, j, 6, l)
        return metal(GATE_GREEN, i, j, 7, 0.9)

    def beam(face, x, y, z, i, j, w, h):
        l = 1.05 if face == "top" else 0.80 if face == "bottom" else 0.95
        if face in ("front", "back", "left", "right") and h // 3 <= j < h - h // 3:
            return metal((236, 236, 232), i, j, 8, l)                              # 白い線
        return metal(GATE_GREEN, i, j, 9, l)

    def bar(face, x, y, z, i, j, w, h):
        l = 1.08 if face == "top" else 0.78 if face == "bottom" else 0.94
        return metal(GATE_PIPE, i, j, 10, l)

    def door(face, x, y, z, i, j, w, h):
        if face in ("front", "back"):
            frame = i < S or i >= w - S or j < S or j >= h - S
            if frame:
                return metal(GATE_GREEN, i, j, 11)
            # 格子 (すき間は透明)
            if (j // S) % 3 == 0:
                return metal(GATE_PIPE, i, j, 12, 0.96)
            if (i // S) % 4 == 2:
                return metal(GATE_PIPE, i, j, 13, 0.86)
            return None
        return metal(GATE_GREEN, i, j, 14, 0.9)

    def plate(face, x, y, z, i, j, w, h):
        if face in ("front", "back"):
            if i < 1 or i >= w - 1 or j < 1 or j >= h - 1:
                return (120, 120, 120)
            return mul((255, 255, 255), 1.0 - 0.08 * y)
        return (200, 200, 200)

    paint_box(img, S, 0, 0, 2, 42, 2, post)
    paint_box(img, S, 10, 0, 1, 16, 44, wall)
    paint_box(img, S, 0, 64, 24, 3, 2, beam)
    paint_box(img, S, 0, 70, 2, 3, 44, beam)
    paint_box(img, S, 56, 64, 22, 2, 1, bar)
    paint_box(img, S, 104, 8, 10, 18, 1, door)
    paint_box(img, S, 104, 0, 10, 6, 1, plate)
    return img


def generate():
    for name in COATS:
        save(horse_coat(name), "entity", "horse", "coat_" + name + ".png")
    for k in range(1, 5):
        save(horse_marking(k), "entity", "horse", "marking_%d.png" % k)
    for n in range(1, 19):
        save(horse_number(n), "entity", "horse", "number_%d.png" % n)
    save(jockey_base(), "entity", "jockey", "jockey.png")
    save(jockey_silk_base(), "entity", "jockey", "silk_base.png")
    for k in range(6):
        save(jockey_silk_pattern(k), "entity", "jockey", "silk_pattern_%d.png" % k)
    save(jockey_cap(), "entity", "jockey", "cap.png")
    save(starting_gate(), "entity", "starting_gate.png")
