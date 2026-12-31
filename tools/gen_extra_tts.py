#!/usr/bin/env python3
"""生成「例词 + 剧场台词」内置发音（v0.6，仍然全部打在主 APK 的 assets 里，不做单独语音包）。

流程：
  1. 直接从 Kotlin 数据源取文本，避免「数据一份、音频另一份」对不上：
     - `core/Vocab.kt` 里 `w("lead", "kana", ...)` → key `w:<lead>`，朗读文本 = kana；
     - `core/Anime.kt`（v0.7 番剧包）里 `TheaterEpisode("e01", ...)` 块内的 `line("jp", "kana", ...)`
       → key `l:<eid>:<i>`，朗读文本 = kana（用假名朗读，避免汉字多音误读）；
  2. edge-tts `ja-JP-NanamiNeural`（女声，rate -25% 放慢，方便儿童跟读）；
  3. ffmpeg 去首尾静音 + 轻量限幅 + Opus 24kbps 单声道 24 kHz（ogg）；
  4. 输出 `app/src/main/assets/tts_extra/<file>.ogg` 与 `index.txt`（每行 `key|相对 assets 路径`）。

用法：
  python3 tools/gen_extra_tts.py [--force] [--limit N]
"""
import argparse
import asyncio
import os
import re
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
VOCAB_SRC = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Vocab.kt")
THEATER_SRC = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Anime.kt")
OUT_DIR = os.path.join(ROOT, "app/src/main/assets/tts_extra")
CACHE_DIR = os.path.join(ROOT, "tools/tts_extra_cache")

VOICE = "ja-JP-NanamiNeural"
RATE = "-25%"
OPUS_BITRATE = "24k"
SAMPLE_RATE = "24000"

TRIM_FILTER = (
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.015:start_threshold=-45dB,"
    "areverse,"
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.070:start_threshold=-45dB,"
    "areverse,"
    "volume=2.0dB,alimiter=limit=0.92:level=disabled"
)

WORD_RE = re.compile(r'w\("([^"]+)",\s*"([^"]+)"')
EP_RE = re.compile(r'TheaterEpisode\(\s*"([^"]+)"')
LINE_RE = re.compile(r'line\("([^"]*)",\s*"([^"]*)"')


def hexname(key: str) -> str:
    """key → 稳定文件名（避免中文字符文件名在不同打包链路里被转义）"""
    return "k" + "_".join(f"{ord(ch):x}" for ch in key)


def collect() -> list[tuple[str, str]]:
    targets: list[tuple[str, str]] = []

    with open(VOCAB_SRC, encoding="utf-8") as f:
        vocab = f.read()
    for lead, kana in WORD_RE.findall(vocab):
        targets.append((f"w:{lead}", kana))

    with open(THEATER_SRC, encoding="utf-8") as f:
        theater = f.read()
    for block in theater.split("TheaterEpisode(")[1:]:
        eid = EP_RE.match("TheaterEpisode(" + block)
        if not eid:
            continue
        for i, (_, kana) in enumerate(LINE_RE.findall(block)):
            targets.append((f"l:{eid.group(1)}:{i}", kana))

    # 去重（同一 key 只保留一条）
    seen: dict[str, str] = {}
    for key, text in targets:
        seen.setdefault(key, text)
    return list(seen.items())


async def synth(text: str, mp3_path: str, sem: asyncio.Semaphore, retries: int = 4) -> bool:
    import edge_tts

    for attempt in range(retries):
        try:
            async with sem:
                comm = edge_tts.Communicate(text, VOICE, rate=RATE)
                await comm.save(mp3_path)
            if os.path.exists(mp3_path) and os.path.getsize(mp3_path) > 1200:
                probe = subprocess.run(
                    ["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", mp3_path],
                    capture_output=True, text=True,
                )
                try:
                    if float(probe.stdout.strip()) >= 0.3:
                        return True
                except ValueError:
                    pass
        except Exception as e:  # noqa: BLE001 — 网络抖动重试
            print(f"  retry {text} ({attempt + 1}/{retries}): {e}", file=sys.stderr)
        await asyncio.sleep(0.6 * (attempt + 1))
    return False


def encode(mp3_path: str, ogg_path: str) -> float:
    tmp = ogg_path + ".tmp.ogg"
    subprocess.run(
        [
            "ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", mp3_path,
            "-af", TRIM_FILTER,
            "-ac", "1", "-ar", SAMPLE_RATE,
            "-c:a", "libopus", "-b:a", OPUS_BITRATE, "-vbr", "on", "-application", "voip",
            tmp,
        ],
        check=True,
    )
    os.replace(tmp, ogg_path)
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", ogg_path],
        capture_output=True, text=True, check=True,
    )
    return float(probe.stdout.strip())


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--force", action="store_true")
    ap.add_argument("--limit", type=int, default=0, help="只处理前 N 条（调试用）")
    args = ap.parse_args()

    os.makedirs(OUT_DIR, exist_ok=True)
    os.makedirs(CACHE_DIR, exist_ok=True)

    targets = collect()
    if args.limit:
        targets = targets[: args.limit]
    print(f"targets={len(targets)} voice={VOICE} rate={RATE}")

    need = []
    for key, text in targets:
        mp3 = os.path.join(CACHE_DIR, hexname(key) + ".mp3")
        ogg = os.path.join(OUT_DIR, hexname(key) + ".ogg")
        if not args.force and os.path.exists(ogg) and os.path.getsize(ogg) > 500:
            continue
        need.append((key, text, mp3, ogg))

    need_synth = [(k, t, m) for (k, t, m, _) in need
                  if args.force or not (os.path.exists(m) and os.path.getsize(m) > 1200)]
    print(f"to_synth={len(need_synth)} to_encode={len(need)}")

    if need_synth:
        async def run():
            sem = asyncio.Semaphore(4)
            results = await asyncio.gather(*[synth(t, m, sem) for (_, t, m) in need_synth])
            return [k for (k, _, _), ok in zip(need_synth, results) if not ok]

        failed = asyncio.run(run())
        if failed:
            print(f"SYNTH FAILED: {failed}", file=sys.stderr)
            return 1

    total = 0
    for key, text, mp3, ogg in need:
        encode(mp3, ogg)
    for key, text in targets:
        p = os.path.join(OUT_DIR, hexname(key) + ".ogg")
        if os.path.exists(p):
            total += os.path.getsize(p)

    lines = []
    missing = []
    for key, text in targets:
        name = hexname(key) + ".ogg"
        if os.path.exists(os.path.join(OUT_DIR, name)):
            lines.append(f"{key}|tts_extra/{name}")
        else:
            missing.append(key)
    with open(os.path.join(OUT_DIR, "index.txt"), "w", encoding="utf-8") as f:
        f.write(f"# voice={VOICE} rate={RATE} codec=opus/ogg {OPUS_BITRATE} sr={SAMPLE_RATE}\n")
        f.write(f"# count={len(lines)}\n")
        f.write("# key=w:<例词字> / l:<集>:<拍>，由 core/Vocab.kt 与 core/Anime.kt 约定\n")
        for ln in lines:
            f.write(ln + "\n")

    print(f"encoded={len(need)} index entries={len(lines)} missing={len(missing)} out_bytes={total}")
    return 0 if not missing else 2


if __name__ == "__main__":
    sys.exit(main())
