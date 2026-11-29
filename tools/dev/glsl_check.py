#!/usr/bin/env python3
"""シェーダーパックの全プログラムを、実際の OpenGL (Mesa の EGL・互換プロファイル) でコンパイル・リンクして確かめる。
#include は OptiFine / Iris と同じ規則 (/ で始まるパスは shaders フォルダ基準) で展開する。

    python3 tools/dev/glsl_check.py shaderpack/KeibaCraftShaders/shaders [SHADOWS=off など]

Linux で libEGL / libGL (Mesa) が必要。"""
import ctypes
import os
import re
import sys

EGL_NONE = 0x3038
EGL_SURFACE_TYPE = 0x3033
EGL_PBUFFER_BIT = 0x0001
EGL_RENDERABLE_TYPE = 0x3040
EGL_OPENGL_BIT = 0x0008
EGL_OPENGL_API = 0x30A2
EGL_CONTEXT_MAJOR_VERSION = 0x3098
EGL_CONTEXT_MINOR_VERSION = 0x30FB
EGL_CONTEXT_OPENGL_PROFILE_MASK = 0x30FD
EGL_CONTEXT_OPENGL_COMPATIBILITY_PROFILE_BIT = 0x00000002
EGL_WIDTH = 0x3057
EGL_HEIGHT = 0x3056
EGL_PLATFORM_SURFACELESS_MESA = 0x31DD

GL_VERTEX_SHADER = 0x8B31
GL_FRAGMENT_SHADER = 0x8B30
GL_COMPILE_STATUS = 0x8B81
GL_LINK_STATUS = 0x8B82
GL_VERSION = 0x1F02
GL_RENDERER = 0x1F01
GL_SHADING_LANGUAGE_VERSION = 0x8B8C


def make_context():
    egl = ctypes.CDLL("libEGL.so.1")
    gl = ctypes.CDLL("libGL.so.1")
    egl.eglGetPlatformDisplay.restype = ctypes.c_void_p
    egl.eglGetPlatformDisplay.argtypes = [ctypes.c_uint, ctypes.c_void_p, ctypes.c_void_p]
    dpy = egl.eglGetPlatformDisplay(EGL_PLATFORM_SURFACELESS_MESA, None, None)
    if not dpy:
        egl.eglGetDisplay.restype = ctypes.c_void_p
        dpy = egl.eglGetDisplay(None)
    major, minor = ctypes.c_int(), ctypes.c_int()
    egl.eglInitialize.argtypes = [ctypes.c_void_p, ctypes.POINTER(ctypes.c_int), ctypes.POINTER(ctypes.c_int)]
    if not egl.eglInitialize(dpy, ctypes.byref(major), ctypes.byref(minor)):
        raise RuntimeError("eglInitialize failed")
    egl.eglBindAPI(EGL_OPENGL_API)
    attrs = (ctypes.c_int * 5)(EGL_SURFACE_TYPE, EGL_PBUFFER_BIT, EGL_RENDERABLE_TYPE, EGL_OPENGL_BIT, EGL_NONE)
    config = ctypes.c_void_p()
    n = ctypes.c_int()
    egl.eglChooseConfig.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.POINTER(ctypes.c_void_p), ctypes.c_int, ctypes.POINTER(ctypes.c_int)]
    if not egl.eglChooseConfig(dpy, attrs, ctypes.byref(config), 1, ctypes.byref(n)) or n.value < 1:
        raise RuntimeError("eglChooseConfig failed")
    cattrs = (ctypes.c_int * 7)(EGL_CONTEXT_MAJOR_VERSION, 3, EGL_CONTEXT_MINOR_VERSION, 3,
                                EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL_CONTEXT_OPENGL_COMPATIBILITY_PROFILE_BIT, EGL_NONE)
    egl.eglCreateContext.restype = ctypes.c_void_p
    egl.eglCreateContext.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_void_p, ctypes.c_void_p]
    ctx = egl.eglCreateContext(dpy, config, None, cattrs)
    if not ctx:
        raise RuntimeError("eglCreateContext failed")
    pattrs = (ctypes.c_int * 5)(EGL_WIDTH, 16, EGL_HEIGHT, 16, EGL_NONE)
    egl.eglCreatePbufferSurface.restype = ctypes.c_void_p
    egl.eglCreatePbufferSurface.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_void_p]
    surf = egl.eglCreatePbufferSurface(dpy, config, pattrs)
    egl.eglMakeCurrent.argtypes = [ctypes.c_void_p, ctypes.c_void_p, ctypes.c_void_p, ctypes.c_void_p]
    if not egl.eglMakeCurrent(dpy, surf, surf, ctx):
        raise RuntimeError("eglMakeCurrent failed")
    gl.glGetString.restype = ctypes.c_char_p
    return gl


def resolve(path, root, seen=None):
    """#include を展開する"""
    seen = seen or []
    if path in seen:
        raise RuntimeError("include loop: " + path)
    out = []
    with open(path, encoding="utf-8") as f:
        for line in f.read().split("\n"):
            m = re.match(r'\s*#include\s+"([^"]+)"', line)
            if m:
                inc = m.group(1)
                target = os.path.join(root, inc.lstrip("/")) if inc.startswith("/") else os.path.join(os.path.dirname(path), inc)
                if not os.path.isfile(target):
                    raise RuntimeError("%s: include not found: %s" % (path, inc))
                out.append(resolve(target, root, seen + [path]))
            else:
                out.append(line)
    return "\n".join(out)


def compile_shader(gl, kind, src):
    sh = gl.glCreateShader(kind)
    data = src.encode("utf-8")
    arr = (ctypes.c_char_p * 1)(data)
    gl.glShaderSource(sh, 1, arr, None)
    gl.glCompileShader(sh)
    ok = ctypes.c_int()
    gl.glGetShaderiv(sh, GL_COMPILE_STATUS, ctypes.byref(ok))
    log = ctypes.create_string_buffer(16384)
    gl.glGetShaderInfoLog(sh, 16384, None, log)
    return sh, bool(ok.value), log.value.decode("utf-8", "replace")


def link(gl, vs, fs):
    prog = gl.glCreateProgram()
    gl.glAttachShader(prog, vs)
    gl.glAttachShader(prog, fs)
    gl.glLinkProgram(prog)
    ok = ctypes.c_int()
    gl.glGetProgramiv(prog, GL_LINK_STATUS, ctypes.byref(ok))
    log = ctypes.create_string_buffer(16384)
    gl.glGetProgramInfoLog(prog, 16384, None, log)
    return bool(ok.value), log.value.decode("utf-8", "replace")


def main():
    root = sys.argv[1]
    gl = make_context()
    print("GL:", gl.glGetString(GL_VERSION).decode(), "|", gl.glGetString(GL_RENDERER).decode(), "| GLSL", gl.glGetString(GL_SHADING_LANGUAGE_VERSION).decode())
    failures = 0
    programs = 0
    extra = sys.argv[2:]  # optional: "NAME=value" overrides applied to #define lines, to test other option combinations
    for dirpath, _, files in sorted(os.walk(root)):
        names = sorted(set(os.path.splitext(f)[0] for f in files if f.endswith((".vsh", ".fsh"))))
        for name in names:
            v = os.path.join(dirpath, name + ".vsh")
            f = os.path.join(dirpath, name + ".fsh")
            shaders = []
            okall = True
            for path, kind in ((v, GL_VERTEX_SHADER), (f, GL_FRAGMENT_SHADER)):
                if not os.path.isfile(path):
                    print("MISSING", os.path.relpath(path, root))
                    okall = False
                    failures += 1
                    continue
                src = resolve(path, root)
                for ov in extra:
                    key, val = ov.split("=", 1)
                    if val == "off":
                        src = re.sub(r"(?m)^(\s*)#define %s\b" % re.escape(key), r"\1//#define %s" % key, src)
                    elif val == "on":
                        src = re.sub(r"(?m)^(\s*)//\s*#define %s\b" % re.escape(key), r"\1#define %s" % key, src)
                    else:
                        src = re.sub(r"(?m)^(\s*#define %s) \S+" % re.escape(key), r"\1 %s" % val, src)
                sh, ok, log = compile_shader(gl, kind, src)
                if not ok or (log.strip() and "warning" in log.lower()):
                    print(("FAIL " if not ok else "WARN ") + os.path.relpath(path, root))
                    for ln in log.strip().split("\n")[:12]:
                        print("    " + ln)
                if not ok:
                    okall = False
                    failures += 1
                shaders.append(sh)
            if okall:
                ok, log = link(gl, shaders[0], shaders[1])
                programs += 1
                if not ok:
                    failures += 1
                    print("LINK FAIL " + os.path.relpath(os.path.join(dirpath, name), root))
                    for ln in log.strip().split("\n")[:12]:
                        print("    " + ln)
    print("programs linked: %d, failures: %d" % (programs, failures))
    sys.exit(1 if failures else 0)


if __name__ == "__main__":
    main()
