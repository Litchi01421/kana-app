#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
内容管线（离线构建工具）：把假名字形栅格化后做骨架化（skeletonize）得到「中心线描红轨迹」，
输出 0..255 归一化折线；并用位图 IoU 计算形近字集合。

产出：app/src/main/assets/content.json
用法：python3 tools/gen_content.py
"""
import json, os, math
from collections import defaultdict, deque
from PIL import Image, ImageFont, ImageDraw
import numpy as np
from skimage.morphology import skeletonize

FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "content.json")
RASTER = 512          # 栅格分辨率
TARGET = 255          # 输出坐标空间
INK = 110             # 二值阈值

HIRA_BASE = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
KATA_BASE = "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン"

ROMAJI_BASE = {
    "あ": "a", "い": "i", "う": "u", "え": "e", "お": "o",
    "か": "ka", "き": "ki", "く": "ku", "け": "ke", "こ": "ko",
    "さ": "sa", "し": "shi", "す": "su", "せ": "se", "そ": "so",
    "た": "ta", "ち": "chi", "つ": "tsu", "て": "te", "と": "to",
    "な": "na", "に": "ni", "ぬ": "nu", "ね": "ne", "の": "no",
    "は": "ha", "ひ": "hi", "ふ": "fu", "へ": "he", "ほ": "ho",
    "ま": "ma", "み": "mi", "む": "mu", "め": "me", "も": "mo",
    "や": "ya", "ゆ": "yu", "よ": "yo",
    "ら": "ra", "り": "ri", "る": "ru", "れ": "re", "ろ": "ro",
    "わ": "wa", "を": "wo", "ん": "n",
}
DAKUTEN_H = "がぎぐげござじずぜぞだぢづでどばびぶべぼ"
DAKUTEN_K = "ガギグゲゴザジズゼゾダヂヅデドバビブベボ"
HAND_H = "ぱぴぷぺぽ"
HAND_K = "パピプペポ"
ROMAJI_DAK = {
    "が": "ga", "ぎ": "gi", "ぐ": "gu", "げ": "ge", "ご": "go",
    "ざ": "za", "じ": "ji", "ず": "zu", "ぜ": "ze", "ぞ": "zo",
    "だ": "da", "ぢ": "ji", "づ": "zu", "で": "de", "ど": "do",
    "ば": "ba", "び": "bi", "ぶ": "bu", "べ": "be", "ぼ": "bo",
}
ROMAJI_HAND = {"ぱ": "pa", "ぴ": "pi", "ぷ": "pu", "ぺ": "pe", "ぽ": "po"}

ROWS = [
    ("あ行", ["あ", "い", "う", "え", "お"]),
    ("か行", ["か", "き", "く", "け", "こ"]),
    ("さ行", ["さ", "し", "す", "せ", "そ"]),
    ("た行", ["た", "ち", "つ", "て", "と"]),
    ("な行", ["な", "に", "ぬ", "ね", "の"]),
    ("は行", ["は", "ひ", "ふ", "へ", "ほ"]),
    ("ま行", ["ま", "み", "む", "め", "も"]),
    ("や行", ["や", "ゆ", "よ"]),
    ("ら行", ["ら", "り", "る", "れ", "ろ"]),
    ("わ行", ["わ", "を", "ん"]),
]
DAK_ROWS = [("が行", "が"), ("ざ行", "ざ"), ("だ行", "だ"), ("ば行", "ば")]


def kata(ch):
    return chr(ord(ch) + 0x60)


def jp_index():
    from fontTools.ttLib import TTCollection
    coll = TTCollection(FONT, lazy=True)
    for i, f in enumerate(coll.fonts):
        if (f["name"].getDebugName(1) or "").endswith("JP"):
            return i, coll
    return 0, coll


IDX, _COLL = jp_index()
FONT_OBJ = _COLL.fonts[IDX]


def render_mask(ch, size=RASTER):
    """渲染字形，按紧致 bbox 等比缩放居中到 88% 画布。"""
    img = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(img)
    f = ImageFont.truetype(FONT, int(size * 0.82), index=IDX)
    d.text((size * 0.09, size * 0.02), ch, font=f, fill=255)
    bbox = img.getbbox()
    if not bbox:
        raise RuntimeError(f"empty glyph {ch}")
    crop = img.crop(bbox)
    w, h = crop.size
    target = int(size * 0.88)
    scale = target / max(w, h)
    nw, nh = max(1, int(w * scale)), max(1, int(h * scale))
    crop = crop.resize((nw, nh), Image.LANCZOS)
    canvas = Image.new("L", (size, size), 0)
    canvas.paste(crop, ((size - nw) // 2, (size - nh) // 2))
    return np.array(canvas) > INK


NBRS = [(-1, -1), (-1, 0), (-1, 1), (0, -1), (0, 1), (1, -1), (1, 0), (1, 1)]


def trace_paths(skel):
    """骨架像素图 → 折线集合（端点/交叉点为节点，双向游走）。"""
    ys, xs = np.nonzero(skel)
    pix = set(zip(xs.tolist(), ys.tolist()))

    def nb(p):
        return [(p[0] + dx, p[1] + dy) for dx, dy in NBRS if (p[0] + dx, p[1] + dy) in pix]

    deg = {p: len(nb(p)) for p in pix}
    visited = set()          # 已走过的无向边
    paths = []

    def walk(start, nxt):
        path = [start, nxt]
        visited.add(tuple(sorted((start, nxt))))
        prev, cur = start, nxt
        while deg.get(cur, 0) == 2:
            cand = [q for q in nb(cur) if q != prev and tuple(sorted((cur, q))) not in visited]
            if not cand:
                break
            q = cand[0]
            visited.add(tuple(sorted((cur, q))))
            path.append(q)
            prev, cur = cur, q
        return path

    nodes = [p for p in pix if deg[p] != 2]
    # 先走非环结构（端点 + 交叉点）
    for p in nodes:
        for q in nb(p):
            if tuple(sorted((p, q))) in visited:
                continue
            paths.append(walk(p, q))
    # 剩下的是纯环（如「〇」型笔画）
    for p in pix:
        for q in nb(p):
            if tuple(sorted((p, q))) in visited:
                continue
            paths.append(walk(p, q))

    return [p for p in paths if len(p) >= 5]


def prune_spurs(paths, max_len=14.0, join_tol=6.0):
    """删除挂在节点上的短毛刺（骨架化的副产物），保留独立短笔画。"""
    def plen(p):
        return sum(math.hypot(p[i + 1][0] - p[i][0], p[i + 1][1] - p[i][1]) for i in range(len(p) - 1))

    def near(a, b):
        return math.hypot(a[0] - b[0], a[1] - b[1]) <= join_tol

    keep = []
    for i, p in enumerate(paths):
        if plen(p) > max_len:
            keep.append(p)
            continue
        attached = False
        for j, q in enumerate(paths):
            if i == j:
                continue
            if near(p[0], q[0]) or near(p[0], q[-1]) or near(p[-1], q[0]) or near(p[-1], q[-1]):
                attached = True
                break
        if not attached:
            keep.append(p)
    return keep


def chaikin(points, iterations=2, keep_ends=True):
    """角切割平滑，避免折线硬拐角。"""
    pts = points
    for _ in range(iterations):
        if len(pts) < 3:
            return pts
        out = [pts[0]] if keep_ends else []
        for i in range(len(pts) - 1):
            a, b = pts[i], pts[i + 1]
            out.append([0.75 * a[0] + 0.25 * b[0], 0.75 * a[1] + 0.25 * b[1]])
            out.append([0.25 * a[0] + 0.75 * b[0], 0.25 * a[1] + 0.75 * b[1]])
        if keep_ends:
            out.append(pts[-1])
        pts = out
    return pts


def merge_paths(paths, tol=4.0, cos_min=0.65):
    """把骨架碎片在端点处按方向连续性合并，减少「一笔断成多段」。"""
    def dist(a, b):
        return math.hypot(a[0] - b[0], a[1] - b[1])

    def unit(a, b):
        dx, dy = b[0] - a[0], b[1] - a[1]
        n = math.hypot(dx, dy)
        return (dx / n, dy / n) if n else (0.0, 0.0)

    changed = True
    while changed:
        changed = False
        i = 0
        while i < len(paths):
            j = i + 1
            merged = False
            while j < len(paths):
                A, B = paths[i], paths[j]
                for revA in (False, True):
                    for revB in (False, True):
                        a = A[::-1] if revA else A
                        b = B[::-1] if revB else B
                        if dist(a[-1], b[0]) < tol and len(a) > 1 and len(b) > 1:
                            if unit(a[-2], a[-1])[0] * unit(b[0], b[1])[0] + unit(a[-2], a[-1])[1] * unit(b[0], b[1])[1] > cos_min:
                                paths[i] = a + b[1:]
                                paths.pop(j)
                                merged = changed = True
                                break
                    if merged:
                        break
                if merged:
                    break
                j += 1
            if not merged:
                i += 1
    return paths


def rdp(points, eps=2.0):
    if len(points) < 3:
        return points
    (x1, y1), (x2, y2) = points[0], points[-1]
    dx, dy = x2 - x1, y2 - y1
    denom = math.hypot(dx, dy)
    best_d, best_i = -1.0, 0
    for i in range(1, len(points) - 1):
        x0, y0 = points[i]
        d = abs(dy * (x0 - x1) - dx * (y0 - y1)) / denom if denom else math.hypot(x0 - x1, y0 - y1)
        if d > best_d:
            best_d, best_i = d, i
    if best_d > eps:
        return rdp(points[:best_i + 1], eps)[:-1] + rdp(points[best_i:], eps)
    return [points[0], points[-1]]


def polyline_of(ch):
    mask = render_mask(ch)
    skel = skeletonize(mask)
    raw = trace_paths(skel)
    scale = TARGET / RASTER
    out = []
    for p in raw:
        simp = rdp([[float(x) * scale, float(y) * scale] for x, y in p], eps=1.6)
        if len(simp) < 2:
            continue
        length = sum(math.hypot(simp[i + 1][0] - simp[i][0], simp[i + 1][1] - simp[i][1])
                     for i in range(len(simp) - 1))
        if length < 6:
            continue
        out.append([[round(x, 1), round(y, 1)] for x, y in simp])
    # 书写顺序启发：从上到下、从左到右
    out = prune_spurs(out)
    out = merge_paths(out)
    out = [rdp(chaikin(p, 2), eps=1.8) for p in out if len(p) >= 2]
    out.sort(key=lambda p: (min(pt[1] for pt in p) // 10, min(pt[0] for pt in p)))
    return out


def mask_feature(ch, size=40):
    m = render_mask(ch, RASTER)
    img = Image.fromarray((m * 255).astype(np.uint8)).resize((size, size), Image.LANCZOS)
    return [1 if v > 110 else 0 for v in img.getdata()]


def iou(a, b):
    inter = sum(1 for x, y in zip(a, b) if x and y)
    union = sum(1 for x, y in zip(a, b) if x or y)
    return inter / union if union else 0.0


def main():
    units = []

    def push(ch, romaji, script, row, group):
        units.append({
            "id": ("h" if script == "hiragana" else "k") + f"{ord(ch):04x}",
            "ch": ch, "romaji": romaji, "script": script, "row": row, "group": group,
            "strokes": polyline_of(ch),
            "confusables": [],
        })

    for script, base in (("hiragana", HIRA_BASE), ("katakana", KATA_BASE)):
        for row, chars in ROWS:
            for h_ch in chars:
                ch = h_ch if script == "hiragana" else kata(h_ch)
                push(ch, ROMAJI_BASE[h_ch], script, row, "basic")
        for row, head in DAK_ROWS:
            head_ch = head if script == "hiragana" else kata(head)
            src = DAKUTEN_H if script == "hiragana" else DAKUTEN_K
            start = src.index(head_ch)
            for k in range(5):
                ch = src[start + k]
                key = ch if script == "hiragana" else chr(ord(ch) - 0x60)
                push(ch, ROMAJI_DAK[key], script, row, "dakuten")
        src = HAND_H if script == "hiragana" else HAND_K
        for ch in src:
            key = ch if script == "hiragana" else chr(ord(ch) - 0x60)
            push(ch, ROMAJI_HAND[key], script, "ぱ行", "handakuten")

    feats = {u["ch"]: mask_feature(u["ch"]) for u in units}
    for u in units:
        cands = [(iou(feats[u["ch"]], feats[v["ch"]]), v["id"])
                 for v in units if v["script"] == u["script"] and v["ch"] != u["ch"]]
        cands.sort(reverse=True)
        u["confusables"] = [cid for _, cid in cands[:3]]

    payload = {
        "schema_version": 3,
        "pack_id": "kana-demo-2026.12.21",
        "channel": "stable",
        "source": {"glyph": "Noto Sans CJK JP (SIL OFL 1.1)",
                   "method": "rasterize + skeletonize（中心线轨迹）"},
        "units": units,
    }
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "w", encoding="utf-8") as f:
        json.dump(payload, f, ensure_ascii=False, separators=(",", ":"))
    n = sum(len(u["strokes"]) for u in units)
    pts = sum(len(s) for u in units for s in u["strokes"])
    print(f"units={len(units)} paths={n} points={pts} bytes={os.path.getsize(OUT)}")
    print(f"paths/glyph min={min(len(u['strokes']) for u in units)} max={max(len(u['strokes']) for u in units)}")


if __name__ == "__main__":
    main()
