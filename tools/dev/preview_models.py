#!/usr/bin/env python3
"""馬・騎手・発馬機のモデルに、生成したテクスチャを貼って描画してみる (UV の向きや見た目の確認用)。

    python3 tools/dev/preview_models.py [all horse coats jockey gate flat]

結果は tools/dev/out に PNG で出る。"""
import math
import os
import sys

import numpy as np
from PIL import Image

TEX = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src", "main", "resources", "assets", "keibacraft", "textures"))
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out")
PI = math.pi


class Cube:
    def __init__(self, u, v, x, y, z, dx, dy, dz, inflate=0.0, mirror=False):
        self.u, self.v, self.x, self.y, self.z = u, v, x, y, z
        self.dx, self.dy, self.dz, self.inflate, self.mirror = dx, dy, dz, inflate, mirror


class Part:
    def __init__(self, offset=(0, 0, 0), rot=(0, 0, 0), cubes=(), children=()):
        self.offset, self.rot, self.cubes, self.children = offset, rot, list(cubes), list(children)


def T(x, y, z):
    m = np.eye(4)
    m[:3, 3] = (x, y, z)
    return m


def Rx(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[1, 1], m[1, 2], m[2, 1], m[2, 2] = c, -s, s, c
    return m


def Ry(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0, 0], m[0, 2], m[2, 0], m[2, 2] = c, s, -s, c
    return m


def Rz(a):
    c, s = math.cos(a), math.sin(a)
    m = np.eye(4)
    m[0, 0], m[0, 1], m[1, 0], m[1, 1] = c, -s, s, c
    return m


def Sc(x, y, z):
    m = np.eye(4)
    m[0, 0], m[1, 1], m[2, 2] = x, y, z
    return m


def collect(part, M, quads):
    M2 = M @ T(*part.offset) @ Rz(part.rot[2]) @ Ry(part.rot[1]) @ Rx(part.rot[0])
    for c in part.cubes:
        x0, y0, z0 = c.x - c.inflate, c.y - c.inflate, c.z - c.inflate
        x1, y1, z1 = c.x + c.dx + c.inflate, c.y + c.dy + c.inflate, c.z + c.dz + c.inflate
        if c.mirror:
            x0, x1 = x1, x0
        V = [(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]
        f4 = c.u
        f5 = c.u + c.dz
        f6 = c.u + c.dz + c.dx
        f7 = c.u + c.dz + c.dx + c.dx
        f8 = c.u + c.dz + c.dx + c.dz
        f9 = c.u + c.dz + c.dx + c.dz + c.dx
        f10 = c.v
        f11 = c.v + c.dz
        f12 = c.v + c.dz + c.dy
        polys = [
            ((5, 4, 0, 1), f5, f10, f6, f11),   # DOWN (visually top)
            ((2, 3, 7, 6), f6, f11, f7, f10),   # UP
            ((0, 4, 7, 3), f4, f11, f5, f12),   # WEST
            ((1, 0, 3, 2), f5, f11, f6, f12),   # NORTH
            ((5, 1, 2, 6), f6, f11, f8, f12),   # EAST
            ((4, 5, 6, 7), f8, f11, f9, f12),   # SOUTH
        ]
        for idx, u1, v1, u2, v2 in polys:
            if u1 == u2 or v1 == v2:
                continue
            verts = []
            for k in idx:
                p = M2 @ np.array([V[k][0], V[k][1], V[k][2], 1.0])
                verts.append(p[:3])
            uvs = [(u2, v1), (u1, v1), (u1, v2), (u2, v2)]
            quads.append((np.array(verts), np.array(uvs, dtype=float)))
    for ch in part.children:
        collect(ch, M2, quads)


def render(quads_tex, yaw, pitch, scale, size, bg=(120, 170, 220, 255), center=(0, 12, 0)):
    """quads_tex: list of (quads, texture RGBA array, tex units (w,h)). World units = 1/16 block, y up."""
    W, H = size
    color = np.zeros((H, W, 4), dtype=np.float64)
    color[:, :] = bg
    depth = np.full((H, W), 1e9)
    cam = Rx(math.radians(pitch)) @ Ry(math.radians(yaw)) @ T(-center[0], -center[1], -center[2])
    L = np.array([-0.35, 0.85, -0.4])
    L = L / np.linalg.norm(L)
    Lc = (cam[:3, :3] @ L)
    for quads, tex, (tw, th) in quads_tex:
        ih, iw = tex.shape[:2]
        for verts, uvs in quads:
            pc = np.array([(cam @ np.array([v[0], v[1], v[2], 1.0]))[:3] for v in verts])
            sx = pc[:, 0] * scale + W / 2
            sy = -pc[:, 1] * scale + H / 2
            sz = -pc[:, 2]
            n = np.cross(pc[1] - pc[0], pc[2] - pc[0])
            ln = np.linalg.norm(n)
            if ln < 1e-9:
                continue
            n = n / ln
            if n[2] < 0:
                n = -n
            shade = 0.58 + 0.42 * max(0.0, float(n @ Lc))
            for tri in ((0, 1, 2), (0, 2, 3)):
                ax, ay, bx, by, cx, cy = sx[tri[0]], sy[tri[0]], sx[tri[1]], sy[tri[1]], sx[tri[2]], sy[tri[2]]
                minx = max(0, int(math.floor(min(ax, bx, cx))))
                maxx = min(W - 1, int(math.ceil(max(ax, bx, cx))))
                miny = max(0, int(math.floor(min(ay, by, cy))))
                maxy = min(H - 1, int(math.ceil(max(ay, by, cy))))
                if minx > maxx or miny > maxy:
                    continue
                den = (by - cy) * (ax - cx) + (cx - bx) * (ay - cy)
                if abs(den) < 1e-9:
                    continue
                xs, ys = np.meshgrid(np.arange(minx, maxx + 1) + 0.5, np.arange(miny, maxy + 1) + 0.5)
                w0 = ((by - cy) * (xs - cx) + (cx - bx) * (ys - cy)) / den
                w1 = ((cy - ay) * (xs - cx) + (ax - cx) * (ys - cy)) / den
                w2 = 1 - w0 - w1
                inside = (w0 >= -1e-6) & (w1 >= -1e-6) & (w2 >= -1e-6)
                if not inside.any():
                    continue
                z = w0 * sz[tri[0]] + w1 * sz[tri[1]] + w2 * sz[tri[2]]
                u = w0 * uvs[tri[0], 0] + w1 * uvs[tri[1], 0] + w2 * uvs[tri[2], 0]
                v = w0 * uvs[tri[0], 1] + w1 * uvs[tri[1], 1] + w2 * uvs[tri[2], 1]
                tx = np.clip((u / tw * iw).astype(int), 0, iw - 1)
                ty = np.clip((v / th * ih).astype(int), 0, ih - 1)
                texel = tex[ty, tx].astype(np.float64)
                sub_d = depth[miny:maxy + 1, minx:maxx + 1]
                sub_c = color[miny:maxy + 1, minx:maxx + 1]
                mask = inside & (texel[:, :, 3] > 25) & (z < sub_d + 1e-6)
                sub_d[mask] = z[mask]
                rgb = texel[:, :, :3] * shade
                sub_c[mask, 0] = rgb[mask, 0]
                sub_c[mask, 1] = rgb[mask, 1]
                sub_c[mask, 2] = rgb[mask, 2]
    return Image.fromarray(np.clip(color, 0, 255).astype(np.uint8), "RGBA")


def load(*path):
    return np.array(Image.open(os.path.join(TEX, *path)).convert("RGBA"))


def over(base, top, tint=None):
    b = base.astype(np.float64)
    t = top.astype(np.float64)
    if tint is not None:
        t[:, :, 0] *= tint[0] / 255.0
        t[:, :, 1] *= tint[1] / 255.0
        t[:, :, 2] *= tint[2] / 255.0
    a = t[:, :, 3:4] / 255.0
    out = b.copy()
    out[:, :, :3] = b[:, :, :3] * (1 - a) + t[:, :, :3] * a
    out[:, :, 3:4] = np.maximum(b[:, :, 3:4], t[:, :, 3:4])
    return out.astype(np.uint8)


def horse_model(ridden=True):
    P6 = PI / 6
    reins = []
    if ridden:
        reins = [Part(rot=(-P6, 0, 0), cubes=[Cube(32, 2, 3.1, -6, -8, 0, 3, 16)]),
                 Part(rot=(-P6, 0, 0), cubes=[Cube(32, 2, -3.1, -6, -8, 0, 3, 16)])]
    body = Part(offset=(0, 11, 5), cubes=[Cube(0, 32, -5, -8, -17, 10, 10, 22, 0.05)], children=[
        Part(offset=(0, -5, 2), rot=(P6, 0, 0), cubes=[Cube(42, 36, -1.5, 0, 0, 3, 14, 4)]),
        Part(cubes=[Cube(26, 0, -5, -8, -9, 10, 9, 9, 0.5)]),
    ])
    head = Part(cubes=[Cube(0, 13, -3, -11, -2, 6, 5, 7)], children=[
        Part(cubes=[Cube(19, 16, 0.55, -13, 4, 2, 3, 1, -0.001)]),
        Part(cubes=[Cube(19, 16, -2.55, -13, 4, 2, 3, 1, -0.001)]),
    ])
    head_parts = Part(offset=(0, 4, -12), rot=(P6, 0, 0), cubes=[Cube(0, 35, -2.05, -6, -2, 4, 12, 7)], children=[
        head,
        Part(cubes=[Cube(56, 36, -1, -11, 5.01, 2, 16, 2)]),
        Part(cubes=[Cube(0, 25, -2, -11, -7, 4, 5, 5)]),
        Part(cubes=[Cube(29, 5, 2, -9, -6, 1, 2, 2), Cube(29, 5, -3, -9, -6, 1, 2, 2)]),
        Part(cubes=[Cube(1, 1, -3, -11, -1.9, 6, 5, 6, 0.2), Cube(19, 0, -2, -11, -4, 4, 5, 2, 0.2)]),
    ] + reins)
    legs = [
        Part(offset=(4, 14, 7), cubes=[Cube(48, 21, -3, -1.01, -1, 4, 11, 4, 0, True)]),
        Part(offset=(-4, 14, 7), cubes=[Cube(48, 21, -1, -1.01, -1, 4, 11, 4)]),
        Part(offset=(4, 14, -12), cubes=[Cube(48, 21, -3, -1.01, -1.9, 4, 11, 4, 0, True)]),
        Part(offset=(-4, 14, -12), cubes=[Cube(48, 21, -1, -1.01, -1.9, 4, 11, 4)]),
    ]
    return Part(children=[body, head_parts] + legs)


def jockey_model(riding=True):
    lx = -1.4137 if riding else 0.0
    crouch = riding
    body = Part(offset=(0, 3.2 if crouch else 0, 0), rot=(0.5 if crouch else 0, 0, 0), cubes=[Cube(16, 16, -4, 0, -2, 8, 12, 4)])
    head = Part(offset=(0, 4.2 if crouch else 0, 0), cubes=[Cube(0, 0, -4, -8, -4, 8, 8, 8), Cube(32, 0, -4, -8, -4, 8, 8, 8, 0.5)])
    ay = 5.2 if crouch else 2.0
    ra = Part(offset=(-5, ay, 0), rot=((-PI / 5 + 0.4) if riding else 0, 0, 0), cubes=[Cube(40, 16, -3, -2, -2, 4, 12, 4)])
    la = Part(offset=(5, ay, 0), rot=((-PI / 5 + 0.4) if riding else 0, 0, 0), cubes=[Cube(32, 48, -1, -2, -2, 4, 12, 4)])
    lz = 4.0 if crouch else 0.0
    ly = 12.2 if crouch else 12.0
    rl = Part(offset=(-1.9, ly, lz), rot=(lx, PI / 10 if riding else 0, 0.07853982 if riding else 0), cubes=[Cube(0, 16, -2, 0, -2, 4, 12, 4)])
    ll = Part(offset=(1.9, ly, lz), rot=(lx, -PI / 10 if riding else 0, -0.07853982 if riding else 0), cubes=[Cube(16, 48, -2, 0, -2, 4, 12, 4)])
    return Part(children=[head, body, ra, la, rl, ll])


def gate_model(open_=0.0):
    frame = Part(cubes=[
        Cube(0, 0, -12, -18, -24, 2, 42, 2), Cube(0, 0, 10, -18, -24, 2, 42, 2), Cube(0, 0, -12, -18, 22, 2, 42, 2), Cube(0, 0, 10, -18, 22, 2, 42, 2),
        Cube(10, 0, -12, 2, -22, 1, 16, 44), Cube(10, 0, 11, 2, -22, 1, 16, 44),
        Cube(0, 64, -12, -21, -24, 24, 3, 2), Cube(0, 64, -12, -21, 22, 24, 3, 2),
        Cube(0, 70, -12, -21, -22, 2, 3, 44), Cube(0, 70, 10, -21, -22, 2, 3, 44),
        Cube(56, 64, -11, 6, 22.5, 22, 2, 1), Cube(56, 64, -11, 14, 22.5, 22, 2, 1),
    ])
    a = open_ * 1.45
    ld = Part(offset=(-10.5, 2, -23), rot=(0, a, 0), cubes=[Cube(104, 8, 0, 0, -0.5, 10, 18, 1)])
    rd = Part(offset=(10.5, 2, -23), rot=(0, -a, 0), cubes=[Cube(104, 8, -10, 0, -0.5, 10, 18, 1, 0, True)])
    plate = Part(cubes=[Cube(104, 0, -5, -28, -24, 10, 6, 1)])
    return Part(children=[frame, ld, rd]), plate


ENTITY = Sc(-1, -1, 1) @ T(0, -24.016, 0)


def horse_quads(scale=1.12):
    q = []
    collect(horse_model(), Sc(scale, scale, scale) @ ENTITY, q)
    return q


def jockey_quads(on_horse=True):
    q = []
    # rider sits on the horse: passenger offset roughly 1.6*0.75 blocks, minus the rider's own riding offset
    base = T(0, 16 * 0.80, 2.0) if on_horse else np.eye(4)
    collect(jockey_model(on_horse), base @ Sc(0.9, 0.9, 0.9) @ ENTITY, q)
    return q


def sheet(images, cols, pad=6, bg=(40, 40, 46, 255)):
    w = max(i.size[0] for i in images)
    h = max(i.size[1] for i in images)
    rows = (len(images) + cols - 1) // cols
    out = Image.new("RGBA", (cols * (w + pad) + pad, rows * (h + pad) + pad), bg)
    for k, im in enumerate(images):
        out.paste(im, (pad + (k % cols) * (w + pad), pad + (k // cols) * (h + pad)))
    return out


SILK = [0xE23A2E, 0x2F6FDE, 0xF2D024, 0x2FA84F, 0xF28A1E, 0xF58CB6, 0x8A4FD0, 0x2B2B2B, 0xFFFFFF, 0x38C6D9, 0x7A4A21, 0x9ACD32]
FRAME = [0xFFFFFF, 0x2B2B2B, 0xE23A2E, 0x2F6FDE, 0xF2D024, 0x2FA84F, 0xF28A1E, 0xF58CB6]


def rgb(v):
    return ((v >> 16) & 255, (v >> 8) & 255, v & 255)


def jockey_tex(pattern, base, pcol, frame):
    t = load("entity", "jockey", "jockey.png")
    t = over(t, load("entity", "jockey", "silk_base.png"), rgb(SILK[base]))
    t = over(t, load("entity", "jockey", "silk_pattern_%d.png" % pattern), rgb(SILK[pcol]))
    t = over(t, load("entity", "jockey", "cap.png"), rgb(FRAME[frame - 1]))
    return t


def main():
    os.makedirs(OUT, exist_ok=True)
    which = sys.argv[1] if len(sys.argv) > 1 else "all"
    hq = horse_quads()
    if which in ("all", "horse"):
        tex = load("entity", "horse", "coat_kage.png")
        tex = over(tex, load("entity", "horse", "marking_3.png"))
        tex = over(tex, load("entity", "horse", "number_7.png"))
        views = []
        for yaw, pitch in ((90, 8), (-90, 8), (140, 14), (180, 6), (35, 20), (90, 80)):
            views.append(render([(hq, tex, (64, 64))], yaw, pitch, 9.5, (460, 420), center=(0, 16, -4)))
        sheet(views, 3).save(os.path.join(OUT, "horse_views.png"))
        # close-up of head and saddle cloth
        views = [render([(hq, tex, (64, 64))], 90, 5, 26, (520, 420), center=(0, 27, -17)),
                 render([(hq, tex, (64, 64))], 20, 12, 26, (520, 420), center=(0, 27, -17)),
                 render([(hq, tex, (64, 64))], 90, 10, 30, (520, 420), center=(0, 17, 0))]
        tex2 = over(over(load("entity", "horse", "coat_kurige.png"), load("entity", "horse", "marking_1.png")), load("entity", "horse", "number_18.png"))
        views.append(render([(hq, tex2, (64, 64))], -90, 10, 34, (520, 420), center=(0, 17, 0)))
        sheet(views, 2).save(os.path.join(OUT, "horse_closeup.png"))
    if which in ("all", "coats"):
        views = []
        names = ["kage", "kurokage", "aokage", "aoge", "kurige", "tochikurige", "ashige", "shiroge"]
        for k, name in enumerate(names):
            tex = load("entity", "horse", "coat_%s.png" % name)
            if k % 4:
                tex = over(tex, load("entity", "horse", "marking_%d.png" % (k % 4 + 0)))
            tex = over(tex, load("entity", "horse", "number_%d.png" % (k + 1)))
            views.append(render([(hq, tex, (64, 64))], 55, 12, 9, (400, 360), center=(0, 16, -4)))
        sheet(views, 4).save(os.path.join(OUT, "coats.png"))
    if which in ("all", "jockey"):
        views = []
        for k in range(6):
            t = jockey_tex(k, k * 2 % 12, (k * 5 + 3) % 12, k + 1)
            q = []
            collect(jockey_model(False), ENTITY, q)
            views.append(render([(q, t, (64, 64))], 25, 10, 11, (220, 420), center=(0, 16, 0)))
        for k in range(6):
            t = jockey_tex(k, k * 2 % 12, (k * 5 + 3) % 12, k + 3)
            q = []
            collect(jockey_model(False), ENTITY, q)
            views.append(render([(q, t, (64, 64))], 205, 10, 11, (220, 420), center=(0, 16, 0)))
        sheet(views, 6).save(os.path.join(OUT, "jockeys.png"))
        # riding
        tex = over(over(load("entity", "horse", "coat_ashige.png"), load("entity", "horse", "marking_2.png")), load("entity", "horse", "number_5.png"))
        jt = jockey_tex(3, 1, 2, 3)
        jq = jockey_quads(True)
        views = [render([(hq, tex, (64, 64)), (jq, jt, (64, 64))], yaw, pitch, 9.5, (520, 520), center=(0, 22, -4)) for yaw, pitch in ((90, 8), (40, 14), (-60, 12), (0, 8))]
        sheet(views, 2).save(os.path.join(OUT, "riding.png"))
    if which in ("all", "gate"):
        gt = load("entity", "starting_gate.png")
        views = []
        for open_, yaw in ((0.0, 30), (1.0, 30), (0.0, 0), (0.3, 150)):
            m, plate = gate_model(open_)
            q = []
            collect(m, ENTITY, q)
            pq = []
            collect(plate, ENTITY, pq)
            tinted = gt.copy().astype(np.float64)
            tinted[:, :, 0] *= 226 / 255.0
            tinted[:, :, 1] *= 58 / 255.0
            tinted[:, :, 2] *= 46 / 255.0
            views.append(render([(q, gt, (128, 128)), (pq, tinted.astype(np.uint8), (128, 128))], yaw, 14, 8, (480, 480), center=(0, 22, 0)))
        sheet(views, 2).save(os.path.join(OUT, "gate.png"))
    if which in ("all", "flat"):
        ims = []
        for d in ("block", "item"):
            for f in sorted(os.listdir(os.path.join(TEX, d))):
                im = Image.open(os.path.join(TEX, d, f)).convert("RGBA")
                k = 160 // im.size[0]
                bgc = Image.new("RGBA", (160, 160), (90, 90, 100, 255))
                big = im.resize((im.size[0] * k, im.size[1] * k), Image.NEAREST)
                bgc.alpha_composite(big)
                ims.append(bgc)
        sheet(ims, 7).save(os.path.join(OUT, "flat.png"))
        # tiled turf / dirt to judge repetition
        tiles = []
        for name in ("turf_light_top", "turf_dark_top", "dirt_track_top"):
            im = Image.open(os.path.join(TEX, "block", name + ".png")).convert("RGBA")
            t = Image.new("RGBA", (16 * 6, 16 * 6))
            for a in range(6):
                for b in range(6):
                    t.paste(im.rotate(90 * ((a * 7 + b * 3) % 4)), (a * 16, b * 16))
            tiles.append(t.resize((16 * 6 * 4, 16 * 6 * 4), Image.NEAREST))
        sheet(tiles, 3).save(os.path.join(OUT, "tiles.png"))
        ims = []
        for f in ("coat_kage.png", "marking_3.png", "number_18.png"):
            im = Image.open(os.path.join(TEX, "entity", "horse", f)).convert("RGBA")
            bgc = Image.new("RGBA", (512, 512), (90, 90, 100, 255))
            bgc.alpha_composite(im.resize((512, 512), Image.NEAREST))
            ims.append(bgc)
        sheet(ims, 3).save(os.path.join(OUT, "horse_tex.png"))
    print("ok")


if __name__ == "__main__":
    main()
