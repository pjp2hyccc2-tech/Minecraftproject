#!/usr/bin/env python3
"""シェーダーパックの本物のソースで、テスト用の簡単なシーンを描画する (Mesa / llvmpipe)。
OptiFine / Iris の描画の流れ (影 → gbuffers → composite → composite1 → final) をまねている。

    python3 tools/dev/shader_harness.py [noon sunset night rain water nether]

結果は tools/dev/out に PNG で出る。Minecraft の画面ではなく、ライティングの計算を確かめるためのもの。"""
import ctypes
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import glsl_check  # noqa: E402

_ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
PACK = os.path.join(_ROOT, "shaderpack", "KeibaCraftShaders", "shaders")
TEX = os.path.join(_ROOT, "src", "main", "resources", "assets", "keibacraft", "textures")
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "out")
W, H = 960, 540
SHADOW_RES = 2048
SHADOW_DIST = 128.0

c_f = ctypes.c_float
c_i = ctypes.c_int
c_u = ctypes.c_uint
vp = ctypes.c_void_p

gl = glsl_check.make_context()
for name, args in {
    "glUniform1f": [c_i, c_f], "glUniform3f": [c_i, c_f, c_f, c_f], "glUniform4f": [c_i, c_f, c_f, c_f, c_f],
    "glUniform1i": [c_i, c_i], "glUniform2i": [c_i, c_i, c_i], "glUniformMatrix4fv": [c_i, c_i, ctypes.c_ubyte, vp],
    "glColor4f": [c_f] * 4, "glVertex3f": [c_f] * 3, "glNormal3f": [c_f] * 3, "glTexCoord2f": [c_f] * 2,
    "glMultiTexCoord2f": [c_u, c_f, c_f], "glVertexAttrib4f": [c_u, c_f, c_f, c_f, c_f], "glClearColor": [c_f] * 4,
    "glLoadMatrixf": [vp], "glTexImage2D": [c_u, c_i, c_i, c_i, c_i, c_i, c_u, c_u, vp],
    "glReadPixels": [c_i, c_i, c_i, c_i, c_u, c_u, vp], "glTexParameteri": [c_u, c_u, c_i],
    "glGetUniformLocation": [c_u, ctypes.c_char_p], "glBindAttribLocation": [c_u, c_u, ctypes.c_char_p],
    "glFramebufferTexture2D": [c_u, c_u, c_u, c_u, c_i], "glClearDepth": [ctypes.c_double],
    "glPolygonOffset": [c_f, c_f],
}.items():
    getattr(gl, name).argtypes = args

GL = dict(TEXTURE_2D=0x0DE1, RGBA=0x1908, RGBA16F=0x881A, RGB16F=0x881B, RGB=0x1907, RGBA8=0x8058, FLOAT=0x1406, UBYTE=0x1401,
          DEPTH_COMPONENT=0x1902, DEPTH24=0x81A6, FRAMEBUFFER=0x8D40, COLOR0=0x8CE0, DEPTH_ATT=0x8D00, NEAREST=0x2600, LINEAR=0x2601,
          LINEAR_MIPMAP_LINEAR=0x2703, MIN=0x2801, MAG=0x2800, WRAP_S=0x2802, WRAP_T=0x2803, CLAMP=0x812F, REPEAT=0x2901,
          TEXTURE0=0x84C0, DEPTH_TEST=0x0B71, BLEND=0x0BE2, SRC_ALPHA=0x0302, ONE_MINUS_SRC_ALPHA=0x0303, ONE=1,
          COLOR_BIT=0x4000, DEPTH_BIT=0x100, QUADS=0x0007, MODELVIEW=0x1700, PROJECTION=0x1701, TEXTURE=0x1702, COMPLETE=0x8CD5)


def mat_ptr(m):
    arr = np.ascontiguousarray(np.asarray(m, dtype=np.float32).T)
    return arr, arr.ctypes.data_as(vp)


def perspective(fovy, aspect, n, f):
    t = 1.0 / math.tan(math.radians(fovy) / 2)
    m = np.zeros((4, 4))
    m[0, 0] = t / aspect
    m[1, 1] = t
    m[2, 2] = (f + n) / (n - f)
    m[2, 3] = 2 * f * n / (n - f)
    m[3, 2] = -1
    return m


def ortho(l, r, b, t, n, f):
    m = np.eye(4)
    m[0, 0] = 2 / (r - l)
    m[1, 1] = 2 / (t - b)
    m[2, 2] = -2 / (f - n)
    m[0, 3] = -(r + l) / (r - l)
    m[1, 3] = -(t + b) / (t - b)
    m[2, 3] = -(f + n) / (f - n)
    return m


def look_rotation(forward, up=(0, 1, 0)):
    f = np.array(forward, dtype=float)
    f /= np.linalg.norm(f)
    s = np.cross(f, up)
    s /= np.linalg.norm(s)
    u = np.cross(s, f)
    m = np.eye(4)
    m[0, :3] = s
    m[1, :3] = u
    m[2, :3] = -f
    return m


def build_program(name, folder=""):
    shaders = []
    for ext, kind in (("vsh", glsl_check.GL_VERTEX_SHADER), ("fsh", glsl_check.GL_FRAGMENT_SHADER)):
        src = glsl_check.resolve(os.path.join(PACK, folder, name + "." + ext), PACK)
        sh, ok, log = glsl_check.compile_shader(gl, kind, src)
        if not ok:
            raise RuntimeError(name + "." + ext + ": " + log)
        shaders.append(sh)
    prog = gl.glCreateProgram()
    gl.glAttachShader(prog, shaders[0])
    gl.glAttachShader(prog, shaders[1])
    gl.glBindAttribLocation(prog, 10, b"mc_Entity")
    gl.glBindAttribLocation(prog, 11, b"mc_midTexCoord")
    gl.glLinkProgram(prog)
    ok = c_i()
    gl.glGetProgramiv(prog, glsl_check.GL_LINK_STATUS, ctypes.byref(ok))
    if not ok.value:
        raise RuntimeError("link " + name)
    return prog


def make_texture(w, h, internal, fmt, typ, data=None, filt=None, wrap=None):
    t = c_u()
    gl.glGenTextures(1, ctypes.byref(t))
    gl.glBindTexture(GL["TEXTURE_2D"], t)
    gl.glTexImage2D(GL["TEXTURE_2D"], 0, internal, w, h, 0, fmt, typ, data)
    filt = filt or GL["LINEAR"]
    gl.glTexParameteri(GL["TEXTURE_2D"], GL["MIN"], filt)
    gl.glTexParameteri(GL["TEXTURE_2D"], GL["MAG"], GL["NEAREST"] if filt == GL["NEAREST"] else GL["LINEAR"])
    gl.glTexParameteri(GL["TEXTURE_2D"], GL["WRAP_S"], wrap or GL["CLAMP"])
    gl.glTexParameteri(GL["TEXTURE_2D"], GL["WRAP_T"], wrap or GL["CLAMP"])
    return t


def make_fbo(color=None, depth=None):
    f = c_u()
    gl.glGenFramebuffers(1, ctypes.byref(f))
    gl.glBindFramebuffer(GL["FRAMEBUFFER"], f)
    if color is not None:
        gl.glFramebufferTexture2D(GL["FRAMEBUFFER"], GL["COLOR0"], GL["TEXTURE_2D"], color, 0)
    if depth is not None:
        gl.glFramebufferTexture2D(GL["FRAMEBUFFER"], GL["DEPTH_ATT"], GL["TEXTURE_2D"], depth, 0)
    st = gl.glCheckFramebufferStatus(GL["FRAMEBUFFER"])
    if st != GL["COMPLETE"]:
        raise RuntimeError("fbo incomplete %x" % st)
    return f


# ------------------------------------------------------------------ atlas
CELLS = ["turf_light_top", "turf_dark_top", "dirt_track_top", "rail", "track_lamp", "#8a4a24", "#ffffff", "water", "#c8c8c0", "#5a8a3c"]


def build_atlas():
    atlas = np.zeros((64, 64, 4), dtype=np.uint8)
    for k, name in enumerate(CELLS):
        cx, cy = (k % 4) * 16, (k // 4) * 16
        if name.startswith("#"):
            rgb = tuple(int(name[i:i + 2], 16) for i in (1, 3, 5))
            atlas[cy:cy + 16, cx:cx + 16] = rgb + (255,)
        elif name == "water":
            atlas[cy:cy + 16, cx:cx + 16] = (60, 110, 210, 170)
        else:
            im = Image.open(os.path.join(TEX, "block", name + ".png")).convert("RGBA").resize((16, 16), Image.NEAREST)
            atlas[cy:cy + 16, cx:cx + 16] = np.array(im)
    data = np.ascontiguousarray(atlas)
    return make_texture(64, 64, GL["RGBA8"], GL["RGBA"], GL["UBYTE"], data.ctypes.data_as(vp), GL["NEAREST"], GL["REPEAT"]), data


def cell_uv(k):
    cx, cy = (k % 4) / 4.0, (k // 4) / 4.0
    e = 0.002
    return cx + e, cy + e, cx + 0.25 - e, cy + 0.25 - e


# ------------------------------------------------------------------ scene
LAMPS = [(6, 5, 4), (-10, 5, -2), (14, 5, 12)]


def block_light(x, y, z, night):
    best = 0
    for lx, ly, lz in LAMPS:
        best = max(best, 15 - (abs(x - lx) + abs(y - ly) + abs(z - lz)))
    return max(0.0, min(15.0, best))


class Scene:
    def __init__(self, cam):
        self.cam = np.array(cam, dtype=float)
        self.opaque = []   # (verts(4x3 world), normal, cell, color, block id, [light per vertex])
        self.water = []
        self.entities = []

    def quad(self, target, verts, normal, cell, color=(1, 1, 1, 1), bid=0.0, sky=15.0):
        # split big faces into pieces of at most 1 block (like Minecraft terrain), so that the
        # non-linear shadow distortion is evaluated often enough
        v = np.array(verts, dtype=float)
        e1 = v[1] - v[0]
        e2 = v[3] - v[0]
        n1 = max(1, int(math.ceil(np.linalg.norm(e1) - 1e-6)))
        n2 = max(1, int(math.ceil(np.linalg.norm(e2) - 1e-6)))
        for i in range(n1):
            for j in range(n2):
                a = v[0] + e1 * (i / n1) + e2 * (j / n2)
                b = v[0] + e1 * ((i + 1) / n1) + e2 * (j / n2)
                c = v[0] + e1 * ((i + 1) / n1) + e2 * ((j + 1) / n2)
                d = v[0] + e1 * (i / n1) + e2 * ((j + 1) / n2)
                target.append((np.array([a, b, c, d]), normal, cell, color, bid, sky))

    def box(self, target, lo, hi, cell, color=(1, 1, 1, 1), bid=0.0):
        x0, y0, z0 = lo
        x1, y1, z1 = hi
        self.quad(target, [(x0, y1, z0), (x0, y1, z1), (x1, y1, z1), (x1, y1, z0)], (0, 1, 0), cell, color, bid)
        self.quad(target, [(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)], (0, -1, 0), cell, color, bid)
        self.quad(target, [(x0, y0, z0), (x0, y1, z0), (x1, y1, z0), (x1, y0, z0)], (0, 0, -1), cell, color, bid)
        self.quad(target, [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1), cell, color, bid)
        self.quad(target, [(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)], (-1, 0, 0), cell, color, bid)
        self.quad(target, [(x1, y0, z0), (x1, y1, z0), (x1, y1, z1), (x1, y0, z1)], (1, 0, 0), cell, color, bid)


def build_scene(cam):
    s = Scene(cam)
    for x in range(-40, 40):
        for z in range(-30, 60):
            if -22 <= x < -10 and 14 <= z < 26:
                continue  # pond
            if 12 <= z < 20:
                cell, bid = 2, 10021.0       # dirt track
            elif -8 <= z < 12:
                cell, bid = (0 if (x // 4) % 2 == 0 else 1), 10020.0   # turf stripes
            else:
                cell, bid = 9, 0.0           # ordinary grass
            s.quad(s.opaque, [(x, 0, z), (x, 0, z + 1), (x + 1, 0, z + 1), (x + 1, 0, z)], (0, 1, 0), cell, (1, 1, 1, 1), bid)
    # pond bottom + water surface
    s.quad(s.opaque, [(-22, -1.5, 14), (-22, -1.5, 26), (-10, -1.5, 26), (-10, -1.5, 14)], (0, 1, 0), 2)
    for x in range(-22, -10):
        for z in range(14, 26):
            s.quad(s.water, [(x, -0.12, z), (x, -0.12, z + 1), (x + 1, -0.12, z + 1), (x + 1, -0.12, z)], (0, 1, 0), 7, (1, 1, 1, 1), 10008.0)
    # rails
    for z in (-8.6, 12.1, 20.1):
        s.box(s.opaque, (-40, 0.75, z), (40, 0.95, z + 0.25), 3)
        for x in range(-40, 40, 2):
            s.box(s.opaque, (x + 0.44, 0, z + 0.06), (x + 0.56, 0.75, z + 0.19), 3)
    # lamp posts
    for lx, ly, lz in LAMPS:
        s.box(s.opaque, (lx + 0.44, 0, lz + 0.44), (lx + 0.56, ly - 1, lz + 0.56), 8)
        s.box(s.opaque, (lx, ly - 1, lz), (lx + 1, ly, lz + 1), 4, (1, 1, 1, 1), 10010.0)
    # stand (big white box) and a tree-like green box
    s.box(s.opaque, (-20, 0, 34), (24, 9, 40), 8)
    s.box(s.opaque, (20, 0, -4), (21, 4, -3), 5)
    s.box(s.opaque, (18.5, 3.5, -5.5), (22.5, 7, -1.5), 9)
    # horses (brown boxes with legs)
    for hx, hz in ((0, 2), (3, 4.5), (-4, 6)):
        s.box(s.entities, (hx - 1.1, 0.8, hz - 0.35), (hx + 1.1, 1.5, hz + 0.35), 5)
        for dx in (-0.9, 0.7):
            for dz in (-0.3, 0.1):
                s.box(s.entities, (hx + dx, 0, hz + dz), (hx + dx + 0.2, 0.8, hz + dz + 0.2), 5)
        s.box(s.entities, (hx + 0.9, 1.3, hz - 0.15), (hx + 1.5, 2.1, hz + 0.15), 5)
    return s


def draw_quads(quads, cam, night, with_light=True):
    gl.glBegin(GL["QUADS"])
    for verts, normal, cell, color, bid, sky in quads:
        u0, v0, u1, v1 = cell_uv(cell)
        uvs = ((u0, v0), (u0, v1), (u1, v1), (u1, v0))
        gl.glNormal3f(*[float(v) for v in normal])
        gl.glColor4f(*[float(v) for v in color])
        gl.glVertexAttrib4f(10, float(bid), 0.0, 0.0, 0.0)
        gl.glVertexAttrib4f(11, (u0 + u1) / 2, (v0 + v1) / 2, 0.0, 0.0)
        centre = verts.mean(axis=0) + np.array(normal) * 0.5
        bl = block_light(centre[0], centre[1], centre[2], night) if with_light else 0.0
        for (x, y, z), (u, v) in zip(verts, uvs):
            gl.glTexCoord2f(u, v)
            gl.glMultiTexCoord2f(GL["TEXTURE0"] + 1, bl / 15.0 * (15.0 / 16.0) + 1.0 / 32.0, sky / 15.0 * (15.0 / 16.0) + 1.0 / 32.0)
            gl.glVertex3f(float(x - cam[0]), float(y - cam[1]), float(z - cam[2]))
    gl.glEnd()


def set_uniforms(prog, u):
    gl.glUseProgram(prog)
    keep = []
    for name, val in u.items():
        loc = gl.glGetUniformLocation(prog, name.encode())
        if loc < 0:
            continue
        if isinstance(val, np.ndarray) and val.shape == (4, 4):
            arr, ptr = mat_ptr(val)
            keep.append(arr)
            gl.glUniformMatrix4fv(loc, 1, 0, ptr)
        elif isinstance(val, tuple) and len(val) == 3:
            gl.glUniform3f(loc, *[float(v) for v in val])
        elif isinstance(val, tuple) and len(val) == 4:
            gl.glUniform4f(loc, *[float(v) for v in val])
        elif isinstance(val, tuple) and len(val) == 2:
            gl.glUniform2i(loc, int(val[0]), int(val[1]))
        elif isinstance(val, int):
            gl.glUniform1i(loc, val)
        else:
            gl.glUniform1f(loc, float(val))


def load_matrix(mode, m):
    gl.glMatrixMode(mode)
    arr, ptr = mat_ptr(m)
    gl.glLoadMatrixf(ptr)


def fullscreen(prog, u, textures):
    set_uniforms(prog, u)
    for unit, (name, tex) in enumerate(textures):
        gl.glActiveTexture(GL["TEXTURE0"] + unit)
        gl.glBindTexture(GL["TEXTURE_2D"], tex)
        gl.glUniform1i(gl.glGetUniformLocation(prog, name.encode()), unit)
    gl.glActiveTexture(GL["TEXTURE0"])
    load_matrix(GL["PROJECTION"], ortho(0, 1, 0, 1, -1, 1))
    load_matrix(GL["MODELVIEW"], np.eye(4))
    load_matrix(GL["TEXTURE"], np.eye(4))
    gl.glDisable(GL["DEPTH_TEST"])
    gl.glDisable(GL["BLEND"])
    gl.glBegin(GL["QUADS"])
    for x, y in ((0, 0), (1, 0), (1, 1), (0, 1)):
        gl.glTexCoord2f(float(x), float(y))
        gl.glVertex3f(float(x), float(y), 0.0)
    gl.glEnd()


def render(name, sun_angle, rain=0.0, cam=(-3.0, 2.6, -15.0), target=(2.0, 0.6, 8.0), folder="", overrides=None):
    progs = {p: build_program(p, folder) for p in ("shadow", "gbuffers_skybasic", "gbuffers_terrain", "gbuffers_entities", "gbuffers_water", "composite", "composite1", "final")}
    atlas, _ = build_atlas()
    scene = build_scene(cam)
    cam = np.array(cam, dtype=float)
    fwd = np.array(target, dtype=float) - cam
    view = look_rotation(fwd)
    proj = perspective(70.0, W / H, 0.05, 256.0)
    a = sun_angle * 2 * math.pi
    sun = np.array([math.cos(a), math.sin(a), 0.0])
    tilt = math.radians(-25.0)
    sun = np.array([sun[0], sun[1] * math.cos(tilt) - sun[2] * math.sin(tilt), sun[1] * math.sin(tilt) + sun[2] * math.cos(tilt)])
    night = sun[1] < 0
    light = -sun if night else sun
    up0 = (0, 1, 0) if abs(light[1]) < 0.99 else (1, 0, 0)
    sx = np.cross(up0, light)
    sx /= np.linalg.norm(sx)
    sy = np.cross(light, sx)
    rot = np.eye(4)
    rot[0, :3], rot[1, :3], rot[2, :3] = sx, sy, light
    tr = np.eye(4)
    tr[2, 3] = -100.0
    shadow_view = tr @ rot
    shadow_proj = ortho(-SHADOW_DIST, SHADOW_DIST, -SHADOW_DIST, SHADOW_DIST, 0.05, 256.0)

    def vs(v):
        return tuple((view[:3, :3] @ (np.array(v) * 100.0)).tolist())

    day = max(0.0, min(1.0, (sun[1] + 0.12) / 0.34))
    fog = (0.75 * day + 0.02, 0.84 * day + 0.03, 1.0 * day + 0.06)
    u = {
        "sunAngle": float(sun_angle), "rainStrength": float(rain), "wetness": float(rain), "frameTimeCounter": 12.3,
        "nightVision": 0.0, "blindness": 0.0, "screenBrightness": 0.5, "far": 192.0, "near": 0.05,
        "viewWidth": float(W), "viewHeight": float(H), "isEyeInWater": 0, "eyeBrightnessSmooth": (0, 240),
        "fogColor": fog, "skyColor": (0.47 * day, 0.65 * day, 1.0 * day),
        "sunPosition": vs(sun), "moonPosition": vs(-sun), "shadowLightPosition": vs(light), "upPosition": vs((0, 1, 0)),
        "cameraPosition": tuple(cam.tolist()),
        "gbufferModelView": view, "gbufferModelViewInverse": np.linalg.inv(view),
        "gbufferProjection": proj, "gbufferProjectionInverse": np.linalg.inv(proj),
        "shadowModelView": shadow_view, "shadowModelViewInverse": np.linalg.inv(shadow_view), "shadowProjection": shadow_proj,
        "entityColor": (0.0, 0.0, 0.0, 0.0),
    }
    if overrides:
        u.update(overrides)

    # ---- shadow pass
    sdepth = make_texture(SHADOW_RES, SHADOW_RES, GL["DEPTH24"], GL["DEPTH_COMPONENT"], GL["FLOAT"], None, GL["NEAREST"])
    scolor = make_texture(SHADOW_RES, SHADOW_RES, GL["RGBA8"], GL["RGBA"], GL["UBYTE"], None, GL["NEAREST"])
    sfbo = make_fbo(scolor, sdepth)
    gl.glViewport(0, 0, SHADOW_RES, SHADOW_RES)
    gl.glClearDepth(1.0)
    gl.glClear(GL["COLOR_BIT"] | GL["DEPTH_BIT"])
    gl.glEnable(GL["DEPTH_TEST"])
    gl.glDisable(GL["BLEND"])
    set_uniforms(progs["shadow"], u)
    gl.glActiveTexture(GL["TEXTURE0"])
    gl.glBindTexture(GL["TEXTURE_2D"], atlas)
    gl.glUniform1i(gl.glGetUniformLocation(progs["shadow"], b"gtexture"), 0)
    load_matrix(GL["PROJECTION"], shadow_proj)
    load_matrix(GL["MODELVIEW"], shadow_view)
    load_matrix(GL["TEXTURE"], np.eye(4))
    draw_quads(scene.opaque + scene.entities, cam, night)

    # ---- gbuffers
    col0 = make_texture(W, H, GL["RGBA16F"], GL["RGBA"], GL["FLOAT"], None, GL["LINEAR_MIPMAP_LINEAR"])
    depth = make_texture(W, H, GL["DEPTH24"], GL["DEPTH_COMPONENT"], GL["FLOAT"], None, GL["NEAREST"])
    gfbo = make_fbo(col0, depth)
    gl.glViewport(0, 0, W, H)
    gl.glClearColor(0.0, 0.0, 0.0, 1.0)
    gl.glClear(GL["COLOR_BIT"] | GL["DEPTH_BIT"])
    load_matrix(GL["PROJECTION"], proj)
    load_matrix(GL["MODELVIEW"], view)
    # sky dome (a big box)
    gl.glDisable(GL["DEPTH_TEST"])
    set_uniforms(progs["gbuffers_skybasic"], u)
    gl.glBegin(GL["QUADS"])
    gl.glColor4f(0.47, 0.65, 1.0, 1.0)
    d = 150.0
    for face in (((-d, -d, d), (d, -d, d), (d, d, d), (-d, d, d)), ((-d, -d, -d), (-d, d, -d), (d, d, -d), (d, -d, -d)),
                 ((-d, d, -d), (-d, d, d), (d, d, d), (d, d, -d)), ((-d, -d, -d), (d, -d, -d), (d, -d, d), (-d, -d, d)),
                 ((d, -d, -d), (d, d, -d), (d, d, d), (d, -d, d)), ((-d, -d, -d), (-d, -d, d), (-d, d, d), (-d, d, -d))):
        for x, y, z in face:
            gl.glVertex3f(x, y, z)
    gl.glEnd()
    gl.glEnable(GL["DEPTH_TEST"])
    for prog_name, quads, blend in (("gbuffers_terrain", scene.opaque, False), ("gbuffers_entities", scene.entities, False), ("gbuffers_water", scene.water, True)):
        prog = progs[prog_name]
        set_uniforms(prog, u)
        gl.glActiveTexture(GL["TEXTURE0"])
        gl.glBindTexture(GL["TEXTURE_2D"], atlas)
        gl.glUniform1i(gl.glGetUniformLocation(prog, b"gtexture"), 0)
        gl.glActiveTexture(GL["TEXTURE0"] + 4)
        gl.glBindTexture(GL["TEXTURE_2D"], sdepth)
        gl.glUniform1i(gl.glGetUniformLocation(prog, b"shadowtex1"), 4)
        gl.glActiveTexture(GL["TEXTURE0"])
        if blend:
            gl.glEnable(GL["BLEND"])
            gl.glBlendFunc(GL["SRC_ALPHA"], GL["ONE_MINUS_SRC_ALPHA"])
        else:
            gl.glDisable(GL["BLEND"])
        draw_quads(quads, cam, night)
    gl.glDisable(GL["BLEND"])

    # ---- composite passes
    gl.glBindTexture(GL["TEXTURE_2D"], col0)
    gl.glGenerateMipmap(GL["TEXTURE_2D"])
    col1a = make_texture(W, H, GL["RGB16F"], GL["RGB"], GL["FLOAT"], None, GL["LINEAR"])
    col1b = make_texture(W, H, GL["RGB16F"], GL["RGB"], GL["FLOAT"], None, GL["LINEAR"])
    make_fbo(col1a)
    fullscreen(progs["composite"], u, [("colortex0", col0)])
    make_fbo(col1b)
    fullscreen(progs["composite1"], u, [("colortex1", col1a)])
    out = make_texture(W, H, GL["RGBA8"], GL["RGBA"], GL["UBYTE"], None, GL["NEAREST"])
    make_fbo(out)
    fullscreen(progs["final"], u, [("colortex0", col0), ("colortex1", col1b)])
    buf = (ctypes.c_ubyte * (W * H * 4))()
    gl.glReadPixels(0, 0, W, H, GL["RGBA"], GL["UBYTE"], buf)
    img = np.frombuffer(buf, dtype=np.uint8).reshape(H, W, 4)[::-1]
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(img[:, :, :3].copy(), "RGB").save(os.path.join(OUT, name + ".png"))
    print(name, "mean rgb", img[:, :, :3].mean(axis=(0, 1)).round(1))


if __name__ == "__main__":
    which = sys.argv[1:] or ["noon", "sunset", "night", "rain"]
    if "noon" in which:
        render("noon", 0.17)
    if "sunset" in which:
        render("sunset", 0.47, cam=(-12.0, 2.6, -14.0), target=(10.0, 1.5, 6.0))
    if "night" in which:
        render("night", 0.74)
    if "rain" in which:
        render("rain", 0.20, rain=1.0)
    if "water" in which:
        render("water", 0.12, cam=(-16.0, 2.4, 6.0), target=(-16.0, 0.0, 20.0))
    if "nether" in which:
        render("nether", 0.2, folder="world-1", overrides={"fogColor": (0.2, 0.03, 0.03)})
