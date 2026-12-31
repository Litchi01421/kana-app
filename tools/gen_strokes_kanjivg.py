#!/usr/bin/env python3
"""
用 KanjiVG（CC BY-SA 3.0）重建字形轨迹：真实笔顺 + 真实起笔点。

背景：v0.2 的内容包由「字体栅格化 → skeletonize」生成，一处一根骨架线，
既没有笔顺也没有笔画切分（あ 被切成 8 段），教学上是错的。
本脚本按 KanjiVG 的 <path id="...-sN"> 顺序取笔，第 N 条就是第 N 笔，
path 起点即起笔点；再采样成 0..255 坐标的多段线，写入 content.json。

用法：python3 tools/gen_strokes_kanjivg.py
"""
import json
import math
import os
import re
import sys
import urllib.request

CACHE = os.path.join(os.path.dirname(__file__), "kvg_cache")
RAW = "https://raw.githubusercontent.com/KanjiVG/kanjivg/master/kanji/{cp}.svg"
SVG_UNIT = 109.0
TARGET = 255.0


def hexname(cp: int) -> str:
    """KanjiVG 文件名是 5 位小写十六进制码位，如 03042.svg"""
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


TOKEN = re.compile(r"[MmLlCcQqZz]|-?\d+(?:\.\d+)?")


def parse_path(d: str, samples: int = 60) -> list[tuple[float, float]]:
    """把 SVG path 采样为折线（只处理 KanjiVG 实际用到的 M/L/C/Q/Z 及相对指令）"""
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
        if t in "MmLlCcQqZz":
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


def strokes_of(cp: int) -> list[list[dict]]:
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
    content_path = os.path.join(root, "app", "src", "main", "assets", "content.json")
    doc = json.load(open(content_path, encoding="utf-8"))

    replaced, failed = 0, []
    for u in doc["units"]:
        cp = int(u["id"][1:], 16)
        try:
            strokes = strokes_of(cp)
        except Exception as e:  # noqa: BLE001
            failed.append((u["id"], u["ch"], str(e)))
            continue
        if len(strokes) < 1:
            failed.append((u["id"], u["ch"], "no path"))
            continue
        u["strokes"] = strokes
        replaced += 1

    doc["source"]["method"] = "KanjiVG 逐笔轨迹（笔顺与起笔点由 -sN 编号决定）"
    doc["provenance"] = {
        "strokes": "KanjiVG (https://kanjivg.tagaini.net) — CC BY-SA 3.0, Ulrich Apel",
        "generator": "tools/gen_strokes_kanjivg.py",
        "pipeline": "KanjiVG path（按 -sN 顺序）→ 三次/二次贝塞尔采样 60 段 → RDP ε=0.3 → 缩放到 0..255",
        "note": "第 N 条轨迹就是第 N 笔；轨迹首点即起笔点，与教材笔顺一致",
    }
    json.dump(doc, open(content_path, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))

    strokes_total = sum(len(u["strokes"]) for u in doc["units"])
    points_total = sum(len(s) for u in doc["units"] for s in u["strokes"])
    print(f"units={len(doc['units'])} replaced={replaced} failed={len(failed)} strokes={strokes_total} points={points_total}")
    for f in failed:
        print("FAILED", f)
    return 0 if not failed else 1


if __name__ == "__main__":
    sys.exit(main())
