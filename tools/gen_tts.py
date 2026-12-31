#!/usr/bin/env python3
"""生成内置日语发音资源（ADR-006：基础 140+ 条内置，不依赖设备 TTS 引擎）。

流程：
  1. 读 app/src/main/assets/content.json 的 142 个 KanaUnit（平/片假名各 71）；
  2. 用 edge-tts 的 ja-JP-NanamiNeural（女声，rate -25% 放慢便于儿童跟读）逐字合成；
  3. ffmpeg 去首尾静音（保留 15ms 头 + 70ms 尾）、轻量限幅、Opus 24kbps 单声道 24kHz（ogg 容器）；
  4. 输出 app/src/main/assets/tts/<id>.ogg 与 index.txt（每行 `字|文件名`），供 Speaker 运行时查表。
  5. 中间 mp3 缓存在 tools/tts_cache/，重跑跳过已缓存项；--force 强制重合成。

用法：
  python3 tools/gen_tts.py [--only h3042,h3044] [--force] [--no-cache]
"""
import argparse
import asyncio
import json
import os
import subprocess
import sys
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
CONTENT = os.path.join(ROOT, "app/src/main/assets/content.json")
OUT_DIR = os.path.join(ROOT, "app/src/main/assets/tts")
CACHE_DIR = os.path.join(ROOT, "tools/tts_cache")

VOICE = "ja-JP-NanamiNeural"
RATE = "-25%"
OPUS_BITRATE = "24k"
SAMPLE_RATE = "24000"

# 去首尾静音：头保留 15ms，尾保留 70ms；阈值 -45dB（实测语音峰值 -12dB 左右，不会伤到起音）
TRIM_FILTER = (
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.015:start_threshold=-45dB,"
    "areverse,"
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.070:start_threshold=-45dB,"
    "areverse,"
    "volume=2.0dB,alimiter=limit=0.92:level=disabled"
)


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
    """mp3 → 去静音 → ogg/opus；返回时长（秒）"""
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
    ap.add_argument("--only", default="", help="逗号分隔的 unit id，只处理这些（调试用）")
    ap.add_argument("--force", action="store_true", help="忽略缓存与已有产物，全部重做")
    ap.add_argument("--no-cache", action="store_true", help="不写缓存目录（临时目录合成）")
    args = ap.parse_args()

    os.makedirs(OUT_DIR, exist_ok=True)
    cache = tempfile.mkdtemp(prefix="tts_") if args.no_cache else CACHE_DIR
    os.makedirs(cache, exist_ok=True)

    with open(CONTENT, encoding="utf-8") as f:
        units = json.load(f)["units"]
    only = {x.strip() for x in args.only.split(",") if x.strip()}
    targets = [u for u in units if (not only or u["id"] in only)]

    need = []
    for u in targets:
        mp3 = os.path.join(cache, f"{u['id']}.mp3")
        ogg = os.path.join(OUT_DIR, f"{u['id']}.ogg")
        if not args.force and os.path.exists(ogg) and os.path.getsize(ogg) > 500:
            continue
        need.append((u, mp3, ogg))

    print(f"units={len(units)} targets={len(targets)} to_synth={len(need)} voice={VOICE} rate={RATE}")

    async def run():
        sem = asyncio.Semaphore(4)
        todo = []
        for u, mp3, ogg in need:
            mp3_exists = (not args.force) and os.path.exists(mp3) and os.path.getsize(mp3) > 1200
            todo.append((u, mp3, ogg, mp3_exists))
        to_synth = [(u, mp3) for (u, mp3, _, ok) in todo if not ok]
        if to_synth:
            results = await asyncio.gather(*[synth(u["ch"], mp3, sem) for u, mp3 in to_synth])
            failed = [u["ch"] for (u, _), ok in zip(to_synth, results) if not ok]
            if failed:
                print(f"SYNTH FAILED: {''.join(failed)}", file=sys.stderr)
                return failed
        return []

    failed = asyncio.run(run())
    if failed:
        return 1

    # 编码 + 统计
    dur_min, dur_max, total_bytes = 9e9, 0.0, 0
    for u, mp3, ogg in need:
        d = encode(mp3, ogg)
        dur_min = min(dur_min, d)
        dur_max = max(dur_max, d)
    for u in targets:
        ogg = os.path.join(OUT_DIR, f"{u['id']}.ogg")
        if os.path.exists(ogg):
            total_bytes += os.path.getsize(ogg)

    # index.txt：全量重算（不受 --only 影响），保证与 OUT_DIR 实物一致
    lines = []
    missing = []
    for u in units:
        ogg = os.path.join(OUT_DIR, f"{u['id']}.ogg")
        if os.path.exists(ogg):
            lines.append(f"{u['ch']}|{u['id']}.ogg")
        else:
            missing.append(u["ch"])
    with open(os.path.join(OUT_DIR, "index.txt"), "w", encoding="utf-8") as f:
        f.write(f"# voice={VOICE} rate={RATE} codec=opus/ogg {OPUS_BITRATE} sr={SAMPLE_RATE}\n")
        f.write(f"# count={len(lines)}\n")
        for ln in lines:
            f.write(ln + "\n")

    if need:
        print(f"encoded={len(need)} dur=[{dur_min:.2f},{dur_max:.2f}]s")
    print(f"index entries={len(lines)} missing={''.join(missing) if missing else '-'} out_bytes={total_bytes}")
    return 0 if not missing else 2


if __name__ == "__main__":
    sys.exit(main())