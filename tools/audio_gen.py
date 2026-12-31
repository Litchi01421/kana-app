# -*- coding: utf-8 -*-
"""v0.8.0 原创 BGM 与音效合成（纯 numpy 合成，无第三方素材，商用无版权负担）。
输出：app/src/main/assets/audio/*.ogg（ffmpeg libvorbis）"""
import os, subprocess, math, wave
import numpy as np

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app/src/main/assets/audio")
TMP = os.path.join(ROOT, "tools/audio_tmp")
os.makedirs(OUT, exist_ok=True); os.makedirs(TMP, exist_ok=True)
SR = 44100

def midi(n):
    return 440.0 * (2 ** ((n - 69) / 12.0))

def tone(freq, dur, wave_type="sine", vol=0.3, attack=0.01, decay=4.0, vibrato=0.0):
    t = np.arange(int(SR * dur)) / SR
    if wave_type == "triangle":
        ph = (t * freq) % 1.0
        w = 4 * np.abs(ph - 0.5) - 1
    elif wave_type == "square":
        w = np.sign(np.sin(2 * np.pi * freq * t)) * 0.6
    elif wave_type == "saw":
        w = 2 * ((t * freq) % 1.0) - 1
    else:
        w = np.sin(2 * np.pi * freq * t)
    if vibrato > 0:
        w = w * (1 + vibrato * np.sin(2 * np.pi * 5.5 * t))
    env = np.minimum(1.0, t / max(attack, 1e-4)) * np.exp(-decay * t)
    # 结尾 15ms 淡出防爆音
    fade = int(SR * 0.015)
    if len(env) > fade:
        env[-fade:] *= np.linspace(1, 0, fade)
    return (w * env * vol).astype(np.float32)

def add(buf, start_s, sig):
    i = int(start_s * SR)
    if i >= len(buf):
        return
    n = min(len(sig), len(buf) - i)
    buf[i:i + n] += sig[:n]

def save_ogg(name, buf, quality=4):
    buf = np.clip(buf, -0.98, 0.98)
    pcm = (buf * 32767).astype(np.int16)
    wav = os.path.join(TMP, name + ".wav")
    with wave.open(wav, "wb") as f:
        f.setnchannels(1); f.setsampwidth(2); f.setframerate(SR)
        f.writeframes(pcm.tobytes())
    ogg = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", wav, "-c:a", "libvorbis", "-q:a", str(quality), ogg], check=True)
    print(name, os.path.getsize(ogg), "bytes", round(len(buf) / SR, 2), "s")

# ---------------- BGM：C 大调 · 110BPM · 16 小节循环 ----------------
BPM = 110.0
BEAT = 60.0 / BPM
BARS = 16
DUR = BEAT * 4 * BARS + 0.05
mix = np.zeros(int(SR * DUR), dtype=np.float32)

# 和弦进行：C G Am F | C G F C（每 2 小节换一组）→ 16 小节 = 4 轮
prog = [
    (48, [60, 64, 67]), (43, [59, 62, 67]), (45, [60, 64, 69]), (41, [60, 65, 69]),
    (48, [60, 64, 67]), (43, [59, 62, 67]), (41, [60, 65, 69]), (48, [60, 64, 67]),
]
for bar in range(BARS):
    root, chord = prog[bar % len(prog)]
    b0 = bar * 4 * BEAT
    # 贝斯：1、3 拍
    for beat in (0, 2):
        add(mix, b0 + beat * BEAT, tone(midi(root), BEAT * 1.6, "triangle", 0.30, 0.008, 2.2))
    # 和弦垫：每小节第一拍轻扫
    for k, n in enumerate(chord):
        add(mix, b0 + k * 0.012, tone(midi(n), BEAT * 3.6, "sine", 0.075, 0.04, 1.1, 0.004))
    # 轻鼓：底鼓 1/3 拍 + 踩镲 八分音符
    for beat in (0, 2):
        t = np.arange(int(SR * 0.16)) / SR
        kick = np.sin(2 * np.pi * (95 * np.exp(-18 * t) + 45) * t) * np.exp(-26 * t) * 0.30
        add(mix, b0 + beat * BEAT, kick.astype(np.float32))
    for eighth in range(8):
        t = np.arange(int(SR * 0.05)) / SR
        noise = np.random.default_rng(1000 + bar * 10 + eighth).normal(0, 1, len(t)) * np.exp(-70 * t) * 0.045
        add(mix, b0 + eighth * BEAT * 0.5, noise.astype(np.float32))

# 旋律：16 小节，8 分音符为主（C 大调五声音阶为主，最后半句收在主音）
melody_notes = [
    72, 76, 79, 76, 74, 72, 74, 76,
    79, 81, 79, 76, 74, 76, 74, 72,
    76, 79, 81, 79, 76, 74, 72, 74,
    76, 74, 72, 69, 72, 74, 76, 72,
    72, 76, 79, 84, 81, 79, 76, 79,
    74, 76, 79, 76, 74, 72, 74, 72,
    69, 72, 76, 72, 74, 76, 79, 76,
    72, 76, 74, 72, 69, 72, 72, 0,
]
step = BEAT * 0.5
for i, m in enumerate(melody_notes):
    if m == 0:
        continue
    st = i * step
    add(mix, st, tone(midi(m), step * 1.9, "triangle", 0.115, 0.006, 3.2, 0.006))
    add(mix, st + 0.01, tone(midi(m + 12), step * 1.2, "sine", 0.035, 0.004, 5.0))
# 整体轻压低 + 循环点 10ms 淡入淡出
mix *= 0.9
fade = int(SR * 0.02); mix[:fade] *= np.linspace(0, 1, fade); mix[-fade:] *= np.linspace(1, 0, fade)
save_ogg("bgm_main", mix, 4)

# ---------------- 音效 ----------------
def sfx_note(buf, delay, m, dur=0.22, wt="triangle", vol=0.5, decay=6.0):
    add(buf, delay, tone(midi(m), dur, wt, vol, 0.004, decay))

b = np.zeros(int(SR * 0.45), dtype=np.float32)
sfx_note(b, 0.0, 76, 0.20); sfx_note(b, 0.09, 81, 0.28)
save_ogg("sfx_correct", b, 5)

b = np.zeros(int(SR * 0.42), dtype=np.float32)
sfx_note(b, 0.0, 69, 0.18, "sine", 0.42, 7.0); sfx_note(b, 0.10, 64, 0.26, "sine", 0.40, 6.0)
save_ogg("sfx_wrong", b, 5)

b = np.zeros(int(SR * 0.70), dtype=np.float32)
for i, m in enumerate([84, 88, 91, 96]):
    sfx_note(b, i * 0.06, m, 0.30, "triangle", 0.36, 6.0)
save_ogg("sfx_star", b, 5)

b = np.zeros(int(SR * 0.09), dtype=np.float32)
add(b, 0.0, tone(1400, 0.07, "sine", 0.32, 0.001, 55.0))
save_ogg("sfx_tap", b, 5)

b = np.zeros(int(SR * 0.95), dtype=np.float32)
for i, m in enumerate([72, 76, 79, 84, 88]):
    sfx_note(b, i * 0.085, m, 0.34, "triangle", 0.40, 3.6)
sfx_note(b, 0.44, 84, 0.5, "triangle", 0.36, 3.2)
save_ogg("sfx_unlock", b, 5)
print("done")
