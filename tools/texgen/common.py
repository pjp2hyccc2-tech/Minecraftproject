"""テクスチャ生成の共通部品 (ノイズ・色・箱の UV 展開・ドット文字)。"""
import math
import os

import numpy as np
from PIL import Image

ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "keibacraft", "textures"))


def clamp(v, lo=0.0, hi=1.0):
    return lo if v < lo else hi if v > hi else v


def c8(v):
    return int(max(0, min(255, round(v))))


def mul(c, f):
    return (c[0] * f, c[1] * f, c[2] * f)


def lerp(a, b, t):
    t = clamp(t)
    return (a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t)


def rgba(c, a=255):
    return (c8(c[0]), c8(c[1]), c8(c[2]), c8(a))


def smooth(a, b, x):
    if a == b:
        return 0.0 if x < a else 1.0
    t = clamp((x - a) / (b - a))
    return t * t * (3.0 - 2.0 * t)


def gauss(x, y, cx, cy, sx, sy):
    return math.exp(-(((x - cx) / sx) ** 2 + ((y - cy) / sy) ** 2))


def hash2(i, j, seed=0):
    """整数座標 → 0..1 の決まった乱数 (模様が出ないよう、よく混ぜる)"""
    h = ((int(i) * 0x1F1F1F1F) ^ (int(j) * 0x9E3779B1) ^ (int(seed) * 0x85EBCA6B)) & 0xFFFFFFFF
    h ^= h >> 16
    h = (h * 0x7FEB352D) & 0xFFFFFFFF
    h ^= h >> 15
    h = (h * 0x846CA68B) & 0xFFFFFFFF
    h ^= h >> 16
    return h / 4294967296.0


def vnoise(x, y, seed=0):
    """なめらかな値ノイズ 0..1"""
    x0 = math.floor(x)
    y0 = math.floor(y)
    fx = x - x0
    fy = y - y0
    fx = fx * fx * (3 - 2 * fx)
    fy = fy * fy * (3 - 2 * fy)
    a = hash2(x0, y0, seed)
    b = hash2(x0 + 1, y0, seed)
    c = hash2(x0, y0 + 1, seed)
    d = hash2(x0 + 1, y0 + 1, seed)
    return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy


def new_image(w, h, fill=(0, 0, 0, 0)):
    img = np.zeros((h, w, 4), dtype=np.uint8)
    img[:, :] = fill
    return img


def save(img, *path):
    full = os.path.join(ROOT, *path)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    Image.fromarray(img, "RGBA").save(full, optimize=True)
    return full


def put(img, x, y, color):
    h, w = img.shape[:2]
    if 0 <= x < w and 0 <= y < h:
        img[y, x] = color if len(color) == 4 else rgba(color)


def rect(img, x0, y0, x1, y1, color):
    """x0..x1-1, y0..y1-1 を塗る"""
    col = color if len(color) == 4 else rgba(color)
    h, w = img.shape[:2]
    img[max(0, y0):min(h, y1), max(0, x0):min(w, x1)] = col


# ------------------------------------------------------------------ 箱の UV 展開 (Minecraft の ModelPart.Cube と同じ)

def box_faces(u0, v0, dx, dy, dz):
    """面の名前 → (u, v, 幅, 高さ)。left = x が小さい側, front = z が小さい側 (馬や人の正面)。"""
    return {
        "top": (u0 + dz, v0, dx, dz),
        "bottom": (u0 + dz + dx, v0, dx, dz),
        "left": (u0, v0 + dz, dz, dy),
        "front": (u0 + dz, v0 + dz, dx, dy),
        "right": (u0 + dz + dx, v0 + dz, dz, dy),
        "back": (u0 + dz + dx + dz, v0 + dz, dx, dy),
    }


def face_xyz(face, a, b):
    """面の中の位置 (a: 左→右, b: 上→下, どちらも 0..1) → 箱の中の位置 (x, y, z)。
    x: 0 = x が小さい側, y: 0 = 上, z: 0 = 正面 (z が小さい側) / 1 = 後ろ。"""
    if face == "top":
        return a, 0.0, 1.0 - b
    if face == "bottom":
        return a, 1.0, 1.0 - b
    if face == "left":
        return 0.0, b, 1.0 - a
    if face == "front":
        return a, b, 0.0
    if face == "right":
        return 1.0, b, a
    return 1.0 - a, b, 1.0


def paint_box(img, scale, u0, v0, dx, dy, dz, fn, faces=None):
    """箱の各面を fn(face, x, y, z, i, j, w, h) で塗る。fn が None を返した画素は塗らない。"""
    for face, (u, v, w, h) in box_faces(u0, v0, dx, dy, dz).items():
        if faces is not None and face not in faces:
            continue
        pw = int(round(w * scale))
        ph = int(round(h * scale))
        px = int(round(u * scale))
        py = int(round(v * scale))
        for j in range(ph):
            for i in range(pw):
                x, y, z = face_xyz(face, (i + 0.5) / pw, (j + 0.5) / ph)
                col = fn(face, x, y, z, i, j, pw, ph)
                if col is not None:
                    img[py + j, px + i] = col if len(col) == 4 else rgba(col)


# ------------------------------------------------------------------ ドット文字

FONT5x7 = {
    "0": ["01110", "10001", "10011", "10101", "11001", "10001", "01110"],
    "1": ["00100", "01100", "00100", "00100", "00100", "00100", "01110"],
    "2": ["01110", "10001", "00001", "00010", "00100", "01000", "11111"],
    "3": ["11110", "00001", "00001", "01110", "00001", "00001", "11110"],
    "4": ["00010", "00110", "01010", "10010", "11111", "00010", "00010"],
    "5": ["11111", "10000", "11110", "00001", "00001", "10001", "01110"],
    "6": ["00110", "01000", "10000", "11110", "10001", "10001", "01110"],
    "7": ["11111", "00001", "00010", "00100", "01000", "01000", "01000"],
    "8": ["01110", "10001", "10001", "01110", "10001", "10001", "01110"],
    "9": ["01110", "10001", "10001", "01111", "00001", "00010", "01100"],
    "G": ["01110", "10001", "10000", "10111", "10001", "10001", "01111"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
}

FONT3x5 = {
    "0": ["111", "101", "101", "101", "111"],
    "1": ["010", "110", "010", "010", "111"],
    "2": ["111", "001", "111", "100", "111"],
    "3": ["111", "001", "111", "001", "111"],
    "4": ["101", "101", "111", "001", "001"],
    "5": ["111", "100", "111", "001", "111"],
    "6": ["111", "100", "111", "101", "111"],
    "7": ["111", "001", "010", "010", "010"],
    "8": ["111", "101", "111", "101", "111"],
    "9": ["111", "101", "111", "001", "111"],
    ".": ["0", "0", "0", "0", "1"],
}


def glyph_bold(ch):
    """5x7 の字を右に 1px 太らせた 6x7 の字"""
    rows = FONT5x7[ch]
    out = []
    for r in rows:
        bits = [0] * 6
        for i, c in enumerate(r):
            if c == "1":
                bits[i] = 1
                bits[i + 1] = 1
        out.append(bits)
    return out


def text_width(text, font="bold"):
    if font == "bold":
        return len(text) * 6 + (len(text) - 1)
    if font == "5x7":
        return len(text) * 5 + (len(text) - 1)
    return sum(len(FONT3x5[c][0]) for c in text) + (len(text) - 1)


def draw_text(img, x, y, text, color, font="bold"):
    col = color if len(color) == 4 else rgba(color)
    cx = x
    for ch in text:
        if font == "bold":
            g = glyph_bold(ch)
        elif font == "5x7":
            g = [[1 if c == "1" else 0 for c in r] for r in FONT5x7[ch]]
        else:
            g = [[1 if c == "1" else 0 for c in r] for r in FONT3x5[ch]]
        for j, row in enumerate(g):
            for i, bit in enumerate(row):
                if bit:
                    put(img, cx + i, y + j, col)
        cx += len(g[0]) + 1
    return cx - 1


def sprite(rows, palette, scale=1):
    """文字で描いたドット絵 → 画像"""
    h = len(rows)
    w = max(len(r) for r in rows)
    img = new_image(w * scale, h * scale)
    for j, row in enumerate(rows):
        for i, ch in enumerate(row):
            if ch in palette:
                rect(img, i * scale, j * scale, (i + 1) * scale, (j + 1) * scale, palette[ch])
    return img
