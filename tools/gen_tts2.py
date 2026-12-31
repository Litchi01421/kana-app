#!/opt/python3.12/bin/python3
"""v0.9 剧场语音生成：把 anime2_lines.json 里的台词全部合成进 APK，
并输出 durations.txt（毫秒）—— 播放器用**真实音频时长**当节拍时钟，
这是"多路语音抢拍 / 动画与配音对不上"的根治手段。

用法：python3 tools/gen_tts2.py [--force]
输出：app/src/main/assets/tts_extra2/<hash>.ogg + index.txt(key|file) + durations.txt(key|ms)
"""
import asyncio
import hashlib
import json
import os
import subprocess
import sys

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
LINES = os.path.join(ROOT, "tools/anime2_lines.json")
OUT = os.path.join(ROOT, "app/src/main/assets/tts_extra2")
CACHE = os.path.join(ROOT, "tools/tts_cache2")

VOICE = "ja-JP-NanamiNeural"
RATE = "-30%"     # 比旧版再放慢 5%：低龄儿童需要更长的音节
TRIM = (
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.012:start_threshold=-45dB,"
    "areverse,"
    "silenceremove=start_periods=1:start_duration=0:start_silence=0.055:start_threshold=-45dB,"
    "areverse,"
    "volume=2.0dB,alimiter=limit=0.92:level=disabled"
)


async def synth(text, mp3, sem, retries=4):
    import edge_tts
    for attempt in range(retries):
        try:
            async with sem:
                await edge_tts.Communicate(text, VOICE, rate=RATE).save(mp3)
            if os.path.exists(mp3) and os.path.getsize(mp3) > 1200:
                return True
        except Exception as e:  # noqa: BLE001
            print(f"  retry {text}: {e}", file=sys.stderr)
        await asyncio.sleep(0.8 * (attempt + 1))
    return False


def encode(mp3, ogg):
    subprocess.run(["ffmpeg", "-hide_banner", "-loglevel", "error", "-y", "-i", mp3,
                    "-af", TRIM, "-ac", "1", "-ar", "24000",
                    "-c:a", "libopus", "-b:a", "32k", "-vbr", "on", "-application", "voip", ogg],
                   check=True)
    d = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                        "-of", "csv=p=0", ogg], capture_output=True, text=True)
    return int(round(float(d.stdout.strip()) * 1000))


async def main():
    force = "--force" in sys.argv
    os.makedirs(OUT, exist_ok=True)
    os.makedirs(CACHE, exist_ok=True)
    items = json.load(open(LINES))
    sem = asyncio.Semaphore(4)
    idx, dur = [], []
    fails = 0
    tasks = []
    for it in items:
        text = it["text"]
        h = hashlib.md5(text.encode()).hexdigest()[:10]
        mp3 = os.path.join(CACHE, h + ".mp3")
        ogg = os.path.join(OUT, h + ".ogg")
        if force or not os.path.exists(mp3):
            tasks.append(synth(text, mp3, sem))
        else:
            tasks.append(asyncio.sleep(0))
    await asyncio.gather(*tasks)
    for it in items:
        text = it["text"]
        h = hashlib.md5(text.encode()).hexdigest()[:10]
        mp3 = os.path.join(CACHE, h + ".mp3")
        ogg = os.path.join(OUT, h + ".ogg")
        if not os.path.exists(mp3):
            print("FAIL", it["key"], text)
            fails += 1
            continue
        if force or not os.path.exists(ogg):
            ms = encode(mp3, ogg)
        else:
            d = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                                "-of", "csv=p=0", ogg], capture_output=True, text=True)
            ms = int(round(float(d.stdout.strip()) * 1000))
        idx.append(f"{it['key']}|{h}.ogg")
        dur.append(f"{it['key']}|{ms}")
    with open(os.path.join(OUT, "index.txt"), "w") as f:
        f.write("# voice=%s rate=%s codec=opus 24k sr=24000\n# count=%d\n" % (VOICE, RATE, len(idx)))
        f.write("\n".join(idx) + "\n")
    with open(os.path.join(OUT, "durations.txt"), "w") as f:
        f.write("# key|ms\n")
        f.write("\n".join(dur) + "\n")
    size = sum(os.path.getsize(os.path.join(OUT, x)) for x in os.listdir(OUT) if x.endswith(".ogg"))
    print(f"ok={len(idx)} fail={fails} size={size/1024:.0f}KB")


if __name__ == "__main__":
    asyncio.run(main())
