#!/usr/bin/env python3
"""
KeibaCraft の効果音を合成して OGG (Vorbis・モノラル) で書き出す。numpy / scipy / ffmpeg が必要。

    python3 tools/gen_sounds.py

ファンファーレはこの MOD のために作ったオリジナルの旋律 (実在の競馬のファンファーレではない)。
生成済みの .ogg は src/main/resources/assets/keibacraft/sounds に同梱してある。
"""
import os
import subprocess
import tempfile
import wave

import numpy as np
from scipy import signal

SR = 44100
OUT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "src", "main", "resources", "assets", "keibacraft", "sounds"))


def midi(n):
    return 440.0 * 2.0 ** ((n - 69) / 12.0)


def brass(freq, dur, amp=1.0, bright=1.0):
    n = int(dur * SR)
    t = np.arange(n) / SR
    env = np.minimum(1.0, t / 0.028) * (0.78 + 0.22 * np.exp(-t / 0.10))
    env *= np.clip((dur - t) / 0.07, 0.0, 1.0)
    vib = 1.0 + 0.0045 * np.sin(2 * np.pi * 5.6 * t) * np.minimum(1.0, t / 0.30)
    phase = 2 * np.pi * freq * np.cumsum(vib) / SR
    sig = np.zeros(n)
    for k in range(1, 13):
        if freq * k > SR * 0.45:
            break
        w = (1.0 / k ** 0.85) * np.power(np.clip(env * 1.25, 0.0, 1.0), 0.22 * (k - 1) / bright)
        sig += w * np.sin(k * phase + 0.3 * k)
    return amp * env * sig


def timpani(freq, dur=0.9, amp=1.0):
    n = int(dur * SR)
    t = np.arange(n) / SR
    f = freq * (1.0 + 0.06 * np.exp(-t / 0.03))
    phase = 2 * np.pi * np.cumsum(f) / SR
    body = np.sin(phase) + 0.45 * np.sin(1.5 * phase) + 0.25 * np.sin(1.99 * phase)
    env = np.exp(-t / 0.28)
    rng = np.random.default_rng(int(freq))
    thump = rng.standard_normal(n) * np.exp(-t / 0.012) * 0.6
    b, a = signal.butter(2, 900 / (SR / 2), "low")
    thump = signal.lfilter(b, a, thump)
    return amp * (body * env + thump)


def reverb(x, wet=0.20, length=1.1, seed=1):
    n = int(length * SR)
    rng = np.random.default_rng(seed)
    t = np.arange(n) / SR
    ir = rng.standard_normal(n) * np.exp(-t / 0.32)
    b, a = signal.butter(2, 5000 / (SR / 2), "low")
    ir = signal.lfilter(b, a, ir)
    ir /= np.sqrt(np.sum(ir ** 2))
    tail = signal.fftconvolve(x, ir)
    out = np.zeros(len(tail))
    out[: len(x)] += x
    out += wet * tail
    return out


def place(buf, sig, start):
    i = int(start * SR)
    end = min(len(buf), i + len(sig))
    if end > i:
        buf[i:end] += sig[: end - i]


def render_score(beat, voices, timps, total_beats):
    buf = np.zeros(int((total_beats * beat + 0.5) * SR))
    for notes, amp, bright in voices:
        pos = 0.0
        for note, beats in notes:
            if note is not None:
                pitches = note if isinstance(note, (list, tuple)) else [note]
                for p in pitches:
                    place(buf, brass(midi(p), beats * beat * 0.96, amp, bright), pos * beat)
            pos += beats
    for at, note, amp in timps:
        place(buf, timpani(midi(note), 0.9, amp), at * beat)
    return buf


def fanfare():
    beat = 60.0 / 126.0
    t3 = 1.0 / 3.0
    lead = [(65, t3), (65, t3), (65, t3),
            (70, 1.5), (74, 0.5), (77, 2.0),
            (75, 1.0), (74, 1.0), (72, 0.5), (74, 0.5), (75, 1.0),
            (77, 1.5), (74, 0.5), (70, 1.0), (77, 1.0),
            (82, 4.0)]
    second = [(62, t3), (62, t3), (62, t3),
              (65, 1.5), (70, 0.5), (74, 2.0),
              (72, 1.0), (70, 1.0), (69, 0.5), (70, 0.5), (72, 1.0),
              (74, 1.5), (70, 0.5), (65, 1.0), (72, 1.0),
              ([74, 77], 4.0)]
    low = [(None, 1.0),
           ([46, 58], 4.0),
           ([51, 58], 2.0), ([53, 57], 2.0),
           ([46, 58], 2.0), ([53, 60], 2.0),
           ([46, 53, 58, 62], 4.0)]
    timps = [(1.0, 46, 0.55), (5.0, 51, 0.45), (7.0, 53, 0.45), (9.0, 46, 0.5), (11.0, 53, 0.45), (13.0, 46, 0.7)]
    for k in range(10):
        timps.append((13.0 + 0.25 * k, 46, 0.22 + 0.03 * k))
    x = render_score(beat, [(lead, 0.50, 1.15), (second, 0.30, 1.0), (low, 0.26, 0.8)], timps, 17.0)
    return reverb(x, 0.22, 1.2, 3)


def fanfare_graded():
    beat = 60.0 / 116.0
    lead = [(70, 0.5), (70, 0.25), (70, 0.25),
            (75, 1.0), (79, 1.0), (82, 1.5), (79, 0.5),
            (80, 1.0), (77, 1.0), (75, 1.0), (77, 0.5), (79, 0.5),
            (80, 1.5), (79, 0.5), (77, 1.0), (74, 1.0),
            (75, 1.0), (79, 1.0), (82, 2.0),
            (87, 4.0)]
    second = [(67, 0.5), (67, 0.25), (67, 0.25),
              (70, 1.0), (75, 1.0), (79, 1.5), (75, 0.5),
              (75, 1.0), (72, 1.0), (72, 1.0), (74, 0.5), (74, 0.5),
              (75, 1.5), (75, 0.5), (74, 1.0), (70, 1.0),
              (70, 1.0), (75, 1.0), (79, 2.0),
              ([79, 82], 4.0)]
    third = [(63, 0.5), (63, 0.25), (63, 0.25),
             (67, 1.0), (70, 1.0), (75, 1.5), (70, 0.5),
             (72, 1.0), (68, 1.0), (67, 1.0), (70, 0.5), (70, 0.5),
             (72, 1.5), (72, 0.5), (70, 1.0), (65, 1.0),
             (67, 1.0), (70, 1.0), (75, 2.0),
             (75, 4.0)]
    low = [(None, 1.0),
           ([39, 51, 58], 4.0),
           ([44, 56], 2.0), ([46, 58], 2.0),
           ([44, 56], 2.0), ([46, 53], 2.0),
           ([39, 51, 58], 4.0),
           ([39, 51, 58, 63], 4.0)]
    timps = [(1.0, 39, 0.6), (3.0, 39, 0.35), (5.0, 44, 0.5), (7.0, 46, 0.5), (9.0, 44, 0.5), (11.0, 46, 0.5),
             (13.0, 39, 0.55), (15.0, 46, 0.4), (16.0, 46, 0.45), (17.0, 39, 0.75)]
    for k in range(12):
        timps.append((17.0 + 0.25 * k, 39, 0.22 + 0.03 * k))
    x = render_score(beat, [(lead, 0.46, 1.2), (second, 0.28, 1.05), (third, 0.22, 0.95), (low, 0.25, 0.8)], timps, 21.0)
    return reverb(x, 0.26, 1.5, 5)


def gate_open():
    dur = 0.9
    n = int(dur * SR)
    t = np.arange(n) / SR
    rng = np.random.default_rng(11)
    x = np.zeros(n)
    # 金属のぶつかる音 (倍音が整数比でない減衰サイン)
    for f, a, d in ((412, 0.5, 0.10), (733, 0.45, 0.08), (1187, 0.35, 0.07), (1930, 0.3, 0.05), (2710, 0.22, 0.04), (3890, 0.15, 0.03)):
        x += a * np.sin(2 * np.pi * f * t + rng.uniform(0, 6.28)) * np.exp(-t / d)
    # 打撃音
    hit = rng.standard_normal(n) * np.exp(-t / 0.018)
    b, a = signal.butter(2, [300 / (SR / 2), 6000 / (SR / 2)], "band")
    x += 1.4 * signal.lfilter(b, a, hit)
    # 低い衝撃
    x += 0.9 * np.sin(2 * np.pi * (70 + 60 * np.exp(-t / 0.03)) * t) * np.exp(-t / 0.09)
    # ばねの余韻
    x += 0.12 * np.sin(2 * np.pi * 96 * t) * np.sin(2 * np.pi * 14 * t) * np.exp(-t / 0.25)
    # 2 回目の小さな当たり (扉が開ききる)
    k = int(0.16 * SR)
    x[k:] += 0.45 * x[: n - k] * np.exp(-t[: n - k] / 0.15)
    return reverb(x, 0.10, 0.5, 7)


def crowd_cheer():
    dur = 6.0
    n = int(dur * SR)
    t = np.arange(n) / SR
    rng = np.random.default_rng(21)
    x = np.zeros(n)
    # たくさんの声 = 母音のフォルマントを通したノイズの重ね合わせ
    for k in range(22):
        noise = rng.standard_normal(n)
        f1 = rng.uniform(450, 950)
        f2 = rng.uniform(1100, 2400)
        v = np.zeros(n)
        for fc, q, g in ((f1, 4.0, 1.0), (f2, 6.0, 0.6)):
            lo = fc / (1 + 0.5 / q)
            hi = fc * (1 + 0.5 / q)
            b, a = signal.butter(2, [lo / (SR / 2), hi / (SR / 2)], "band")
            v += g * signal.lfilter(b, a, noise)
        am = 0.55 + 0.45 * np.sin(2 * np.pi * rng.uniform(0.25, 1.4) * t + rng.uniform(0, 6.28))
        am *= 0.7 + 0.3 * np.sin(2 * np.pi * rng.uniform(3.0, 7.0) * t + rng.uniform(0, 6.28))
        x += v * am
    # 全体のざわめき
    base = rng.standard_normal(n)
    b, a = signal.butter(2, [200 / (SR / 2), 3500 / (SR / 2)], "band")
    x += 2.5 * signal.lfilter(b, a, base)
    # 歓声の盛り上がり
    swell = np.minimum(1.0, t / 0.9) ** 1.5 * (0.75 + 0.25 * np.sin(2 * np.pi * 0.22 * t + 1.0))
    swell *= np.clip((dur - t) / 1.6, 0.0, 1.0)
    # 口笛
    for k in range(5):
        st = rng.uniform(0.6, 4.2)
        d = rng.uniform(0.35, 0.7)
        m = int(d * SR)
        tt = np.arange(m) / SR
        f = rng.uniform(1500, 2300) * (1.0 + 0.25 * tt / d)
        w = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.sin(np.pi * tt / d) ** 2
        place(x, 0.9 * w * np.max(np.abs(x)) * 0.10, st)
    return x * swell


def whip():
    dur = 0.32
    n = int(dur * SR)
    t = np.arange(n) / SR
    rng = np.random.default_rng(31)
    noise = rng.standard_normal(n)
    # 風を切る音
    b, a = signal.butter(2, [1500 / (SR / 2), 7000 / (SR / 2)], "band")
    whoosh = signal.lfilter(b, a, noise) * np.exp(-((t - 0.07) / 0.035) ** 2) * 0.5
    # 当たる音
    k = int(0.105 * SR)
    crack = np.zeros(n)
    tt = t[: n - k]
    b2, a2 = signal.butter(2, 1200 / (SR / 2), "high")
    crack[k:] = signal.lfilter(b2, a2, rng.standard_normal(n - k)) * np.exp(-tt / 0.012) * 1.6
    crack[k:] += 0.5 * np.sin(2 * np.pi * 190 * tt) * np.exp(-tt / 0.03)
    return whoosh + crack


def write_ogg(name, x, peak=0.89):
    x = np.asarray(x, dtype=np.float64)
    x = x / max(1e-9, np.max(np.abs(x))) * peak
    fade = int(0.01 * SR)
    x[-fade:] *= np.linspace(1.0, 0.0, fade)
    pcm = (np.clip(x, -1.0, 1.0) * 32767.0).astype("<i2")
    os.makedirs(OUT, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        wav = os.path.join(tmp, name + ".wav")
        with wave.open(wav, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(SR)
            w.writeframes(pcm.tobytes())
        ogg = os.path.join(OUT, name + ".ogg")
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", wav, "-c:a", "libvorbis", "-q:a", "4", "-ac", "1", "-map_metadata", "-1", ogg], check=True)
    return len(x) / SR


def main():
    for name, fn in (("fanfare", fanfare), ("fanfare_graded", fanfare_graded), ("gate_open", gate_open), ("crowd_cheer", crowd_cheer), ("whip", whip)):
        seconds = write_ogg(name, fn())
        print("%-16s %.2f s" % (name, seconds))


if __name__ == "__main__":
    main()
