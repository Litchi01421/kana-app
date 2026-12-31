#!/usr/bin/env python3
"""
生成 N5 汉字笔顺数据（v3.8.0）。

- 只打包所选 30 个 N5 汉字的 KanjiVG 笔画路径（不打包全部 KanjiVG，控制体积）。
- 复用 tools/gen_strokes_kanjivg.py 的解析/采样/RDP 简化管线：
  KanjiVG path（按 -sN 顺序）→ 贝塞尔采样 60 段 → RDP ε=0.3 → 缩放到 0..255。
- 来源与许可：KanjiVG © Ulrich Apel, CC BY-SA 3.0（署名同时写入 kanji.json 头注与 README）。

用法：python3 tools/gen_kanji.py
输出：app/src/main/assets/kanji.json
"""
import json
import math
import os
import re
import sys
import urllib.request

CACHE = os.path.join(os.path.dirname(os.path.abspath(__file__)), "kvg_cache")
RAW = "https://raw.githubusercontent.com/KanjiVG/kanjivg/master/kanji/{cp}.svg"
SVG_UNIT = 109.0
TARGET = 255.0

# id, 汉字, 音读(片假名), 训读(平假名), 中文, English, 例词读音, 例词中文
KANJI = [
    ("k01", "山", "サン", "やま", "山", "mountain", "やま", "山"),
    ("k02", "川", "セン", "かわ", "河", "river", "かわ", "河"),
    ("k03", "海", "カイ", "うみ", "海", "sea", "うみ", "海"),
    ("k04", "空", "クウ", "そら", "天空", "sky", "そら", "天空"),
    ("k05", "木", "モク", "き", "树", "tree", "き", "树"),
    ("k06", "花", "カ", "はな", "花", "flower", "はな", "花"),
    ("k07", "人", "ジン", "ひと", "人", "person", "ひと", "人"),
    ("k08", "子", "シ", "こ", "孩子", "child", "こども", "孩子"),
    ("k09", "目", "モク", "め", "眼睛", "eye", "め", "眼睛"),
    ("k10", "耳", "ジ", "みみ", "耳朵", "ear", "みみ", "耳朵"),
    ("k11", "手", "シュ", "て", "手", "hand", "て", "手"),
    ("k12", "足", "ソク", "あし", "脚", "leg", "あし", "脚"),
    ("k13", "口", "コウ", "くち", "嘴", "mouth", "くち", "嘴"),
    ("k14", "水", "スイ", "みず", "水", "water", "みず", "水"),
    ("k15", "火", "カ", "ひ", "火", "fire", "ひ", "火"),
    ("k16", "日", "ニチ", "ひ", "太阳；日", "day; sun", "ひ", "太阳"),
    ("k17", "月", "ゲツ", "つき", "月亮；月", "month; moon", "つき", "月"),
    ("k18", "犬", "ケン", "いぬ", "狗", "dog", "いぬ", "狗"),
    ("k19", "食", "ショク", "たべる", "吃；食物", "food; eat", "たべる", "吃"),
    ("k20", "本", "ホン", "もと", "书", "book", "ほん", "书"),
    ("k21", "学", "ガク", "まなぶ", "学习", "study", "がっこう", "学校"),
    ("k22", "先", "セン", "さき", "先；前辈", "ahead; senior", "せんせい", "老师"),
    ("k23", "友", "ユウ", "とも", "朋友", "friend", "ともだち", "朋友"),
    ("k24", "名", "メイ", "な", "名字", "name", "なまえ", "名字"),
    ("k25", "田", "デン", "た", "田地", "field", "た", "田地"),
    ("k26", "雨", "ウ", "あめ", "雨", "rain", "あめ", "雨"),
    ("k27", "米", "ベイ", "こめ", "米", "rice", "こめ", "米"),
    ("k28", "上", "ジョウ", "うえ", "上面", "up; above", "うえ", "上面"),
    ("k29", "下", "カ", "した", "下面", "down; below", "した", "下面"),
    ("k30", "大", "ダイ", "おお", "大", "big", "おおきい", "大的"),
]


def hexname(cp: int) -> str:
    return f"{cp:05x}".rjust(5, "0")


def fetch(cp: int) -> str:
    os.makedirs(CACHE, exist_ok=True)
    path = os.path.join(CACHE, hexname(cp) + ".svg")
    if os.path.exists(path) and os.path.getsize(path) > 500:
        return open(path, encoding="utf-8").read()
    url = RAW.format(cp=hexname(cp))
    with urllib.request.urlopen(url, timeout=20) as r:
        data = r.read().decode("utf-8")
    open(path, "w", encoding="utf-8").write(data)
    return data


TOKEN = re.compile(r"[MmLlCcQqSsZz]|-?\d+(?:\.\d+)?")


def parse_path(d: str, samples: int = 60) -> list[tuple[float, float]]:
    toks = TOKEN.findall(d.replace(",", " "))
    pts: list[tuple[float, float]] = []
    i = 0
    cur = (0.0, 0.0)
    start = (0.0, 0.0)
    cmd = None

    def num() -> float:
        nonlocal i
        v = float(toks[i])
        i += 1
        return v

    def cubic(p0, p1, p2, p3, n):
        for k in range(1, n + 1):
            t = k / n
            x = (1 - t) ** 3 * p0[0] + 3 * (1 - t) ** 2 * t * p1[0] + 3 * (1 - t) * t ** 2 * p2[0] + t ** 3 * p3[0]
            y = (1 - t) ** 3 * p0[1] + 3 * (1 - t) ** 2 * t * p1[1] + 3 * (1 - t) * t ** 2 * p2[1] + t ** 3 * p3[1]
            pts.append((x, y))

    def quad(p0, p1, p2, n):
        for k in range(1, n + 1):
            t = k / n
            x = (1 - t) ** 2 * p0[0] + 2 * (1 - t) * t * p1[0] + t ** 2 * p2[0]
            y = (1 - t) ** 2 * p0[1] + 2 * (1 - t) * t * p1[1] + t ** 2 * p2[1]
            pts.append((x, y))

    while i < len(toks):
        t = toks[i]
        if t in "MmLlCcQqSsZz":
            cmd = t
            i += 1
            if cmd in "Zz":
                cur = start
                continue
        if cmd in ("M", "m"):
            x, y = num(), num()
            cur = (x, y) if cmd == "M" else (cur[0] + x, cur[1] + y)
            start = cur
            pts.append(cur)
            cmd = "L" if cmd == "M" else "l"
        elif cmd in ("L", "l"):
            x, y = num(), num()
            cur = (x, y) if cmd == "L" else (cur[0] + x, cur[1] + y)
            pts.append(cur)
        elif cmd in ("C", "c"):
            x1, y1, x2, y2, x3, y3 = (num() for _ in range(6))
            if cmd == "c":
                x1, y1 = cur[0] + x1, cur[1] + y1
                x2, y2 = cur[0] + x2, cur[1] + y2
                x3, y3 = cur[0] + x3, cur[1] + y3
            p3 = (x3, y3)
            cubic(cur, (x1, y1), (x2, y2), p3, samples)
            cur = p3
        elif cmd in ("Q", "q"):
            x1, y1, x2, y2 = (num() for _ in range(4))
            if cmd == "q":
                x1, y1 = cur[0] + x1, cur[1] + y1
                x2, y2 = cur[0] + x2, cur[1] + y2
            p2 = (x2, y2)
            quad(cur, (x1, y1), p2, samples)
            cur = p2
        elif cmd in ("S", "s"):
            x2, y2, x3, y3 = (num() for _ in range(4))
            if cmd == "s":
                x2, y2 = cur[0] + x2, cur[1] + y2
                x3, y3 = cur[0] + x3, cur[1] + y3
            p3 = (x3, y3)
            # 平滑三次贝塞尔：缺省反射前一控制点，近似用当前点作第一控制点
            cubic(cur, cur, (x2, y2), p3, samples)
            cur = p3
        else:
            i += 1
    return pts


def rdp(points: list[tuple[float, float]], eps: float) -> list[tuple[float, float]]:
    if len(points) < 3:
        return points
    a, b = points[0], points[-1]
    idx, dist = -1, -1.0
    for i in range(1, len(points) - 1):
        p = points[i]
        if a == b:
            d = math.hypot(p[0] - a[0], p[1] - a[1])
        else:
            d = abs((b[0] - a[0]) * (a[1] - p[1]) - (a[0] - p[0]) * (b[1] - a[1])) / math.hypot(b[0] - a[0], b[1] - a[1])
        if d > dist:
            idx, dist = i, d
    if dist > eps:
        left = rdp(points[: idx + 1], eps)
        right = rdp(points[idx:], eps)
        return left[:-1] + right
    return [a, b]


def strokes_of(cp: int) -> list[list[list[float]]]:
    svg = fetch(cp)
    paths = re.findall(r'<path[^>]*id="kvg:' + hexname(cp) + r'-s(\d+)"[^>]*d="([^"]+)"', svg)
    if not paths:
        paths2 = re.findall(r'<path[^>]*d="([^"]+)"', svg)
        paths = [(str(i + 1), d) for i, d in enumerate(paths2)]
    out = []
    for _, d in sorted(paths, key=lambda t: int(t[0])):
        poly = parse_path(d)
        if len(poly) < 2:
            continue
        poly = rdp(poly, 0.3)
        pts = [[round(p[0] / SVG_UNIT * TARGET, 2), round(p[1] / SVG_UNIT * TARGET, 2)] for p in poly]
        out.append(pts)
    return out


def main() -> int:
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    out_path = os.path.join(root, "app", "src", "main", "assets", "kanji.json")

    items = []
    failed = []
    for kid, ch, on, kun, cn, en, ex, exCn in KANJI:
        cp = ord(ch)
        try:
            strokes = strokes_of(cp)
        except Exception as e:  # noqa: BLE001
            failed.append((kid, ch, str(e)))
            continue
        if len(strokes) < 1:
            failed.append((kid, ch, "no path"))
            continue
        items.append({
            "id": kid,
            "char": ch,
            "on": on,
            "kun": kun,
            "cn": cn,
            "en": en,
            "ex": ex,
            "exCn": exCn,
            "strokes": strokes,
        })

    doc = {
        "source": "KanjiVG",
        "copyright": "Copyright (C) 2009-2011 Ulrich Apel",
        "license": "CC BY-SA 3.0",
        "url": "https://github.com/KanjiVG/kanjivg",
        "pipeline": "KanjiVG path（按 -sN 顺序）→ 贝塞尔采样 60 段 → RDP ε=0.3 → 缩放到 0..255；第 N 条轨迹即第 N 笔",
        "note": "只打包所选 30 个 N5 汉字的笔画路径；KanjiVG 内容以 CC BY-SA 3.0 提供，详见 README 署名。",
        "items": items,
    }
    json.dump(doc, open(out_path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))

    strokes_total = sum(len(it["strokes"]) for it in items)
    points_total = sum(len(s) for it in items for s in it["strokes"])
    print(f"items={len(items)} failed={len(failed)} strokes={strokes_total} points={points_total}")
    for f in failed:
        print("FAILED", f)
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
