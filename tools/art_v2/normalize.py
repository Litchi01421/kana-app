#!/opt/python3.12/bin/python3
"""v2 美术管线：抠图 -> 去噪 -> 统一缩放/画布 -> WebP。

★ 关键设计（解决"同一角色换表情就忽大忽小、不同角色大小不一致"）：
  不做每图独立的 bbox 归一，而是**全库共享同一个缩放系数**
  （由基准图 shin_base 的净高推出），每张图按同一 scale 缩放后
  以"脚底 = baseline"贴到同一块 960 x 1024 画布上。
  这样举手/跑步/叉腰等不同姿势自然产生不同的轮廓高度，
  而脸的大小在全库严格一致 —— 这正是 2D 卡通片集的做法。

抠图分三类来源（生成器返回的底色并不统一，必须逐类处理）：
  A. 已带有效 alpha 的 RGBA   -> 直接使用
  B. 纯白 / 近白底 RGB        -> 四角 floodfill 打标 -> 反向 alpha
  C. 浅灰绿纹理底（himawari） -> 低饱和+高亮 判据直接抠
最后 edge-extend 反混合，消掉白边 / 灰边。
"""
import os
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
RAW = os.path.join(HERE, "raw")
OUT = os.path.abspath(os.path.join(HERE, "../../app/src/main/assets/art/chars2"))

CANVAS = (960, 1200)
BASELINE = 1190

# 每个角色组的「目标净高」（画布像素）。同组内所有姿势共享同一缩放系数，
# 因此换表情/换动作时脸的大小完全不变；跨组则按原作身高关系（成人 > 儿童 > 宠物/婴儿）。
GROUPS = [
    (880,  ["shin_base", "shin_cheer", "shin_think", "shin_surprise", "shin_shy",
            "shin_run", "shin_wave", "shin_talk"]),
    (400,  ["shiro_base", "shiro_run"]),
    (880,  ["kazama", "masao", "bochan"]),
    (865,  ["nene"]),
    (1130, ["misae"]),
    (1160, ["hiroshi"]),
    (1090, ["yoshinaga"]),
    (430,  ["himawari"]),
]
CHARS = [n for _, g in GROUPS for n in g]
SENTINEL = (255, 0, 255)
LOW_SAT_CUT = {"himawari"}

CHARS = [
    "shin_base", "shin_cheer", "shin_think", "shin_surprise", "shin_shy",
    "shin_run", "shin_wave", "shin_talk",
    "shiro_base", "shiro_run",
    "kazama", "nene", "masao", "bochan",
    "misae", "hiroshi", "himawari", "yoshinaga",
]


def has_alpha(im):
    if im.mode != "RGBA":
        return False
    a = np.asarray(im.getchannel("A"))
    return a.min() < 20 and (a < 20).mean() > 0.02


def cut_floodfill(im, thresh):
    im = im.convert("RGB")
    w, h = im.size
    for seed in [(0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1), (w // 2, 0), (w // 2, h - 1)]:
        if im.getpixel(seed) != SENTINEL:
            ImageDraw.floodfill(im, seed, SENTINEL, thresh=thresh)
    arr = np.asarray(im).astype(np.int16)
    sent = (np.abs(arr[:, :, 0] - 255) < 6) & (arr[:, :, 1] < 6) & (np.abs(arr[:, :, 2] - 255) < 6)
    alpha = np.where(sent, 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([arr.astype(np.uint8), alpha]), "RGBA")


def cut_low_sat(im):
    arr = np.asarray(im.convert("RGB")).astype(np.float32)
    mx = arr.max(2)
    mn = arr.min(2)
    sat = np.where(mx > 0, (mx - mn) / np.maximum(mx, 1), 0)
    bg = (sat < 0.16) & (mx > 186)
    alpha = np.where(bg, 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([arr.astype(np.uint8), alpha]), "RGBA")


def edge_extend(im, times=3):
    arr = np.asarray(im).astype(np.float32)
    rgb, a = arr[:, :, :3], arr[:, :, 3]
    solid = a > 245
    for _ in range(times):
        grown = solid.copy()
        acc = np.zeros_like(rgb)
        cnt = np.zeros_like(a)
        for dy, dx in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            s = np.roll(solid, (dy, dx), (0, 1))
            c = np.roll(rgb, (dy, dx), (0, 1))
            acc += c * s[:, :, None]
            cnt += s
            grown |= s
        m = (~solid) & (cnt > 0)
        rgb[m] = acc[m] / np.maximum(cnt[m], 1)[:, None]
        solid = grown
    return Image.fromarray(np.dstack([np.clip(rgb, 0, 255), a]).astype(np.uint8), "RGBA")


def denoise(im):
    a = np.asarray(im.getchannel("A"))
    mask = (a > 24)
    h, w = mask.shape
    labels = np.zeros((h, w), np.int32)
    comps, cur = [], 0
    for y in range(h):
        for x in np.nonzero(mask[y])[0]:
            if labels[y, x] == 0:
                cur += 1
                labels[y, x] = cur
                stack = [(y, x)]
                area = 0
                while stack:
                    cy, cx = stack.pop()
                    area += 1
                    for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
                        if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and labels[ny, nx] == 0:
                            labels[ny, nx] = cur
                            stack.append((ny, nx))
                comps.append((area, cur))
    if not comps:
        return im
    comps.sort(reverse=True)
    biggest = comps[0][0]
    keep = [l for area, l in comps if area >= biggest * 0.01]
    a2 = np.where(np.isin(labels, keep), a, 0).astype(np.uint8)
    rgba = np.asarray(im).copy()
    rgba[:, :, 3] = a2
    return Image.fromarray(rgba, "RGBA")


def load_clean(name):
    src = Image.open(os.path.join(RAW, name + ".png"))
    if has_alpha(src):
        im = edge_extend(denoise(src.convert("RGBA")))
    elif name in LOW_SAT_CUT:
        im = edge_extend(denoise(cut_low_sat(src)))
    else:
        corner = src.convert("RGB").getpixel((0, 0))
        thresh = 40 if min(corner) > 240 else 110
        im = cut_floodfill(src, thresh)
        im = edge_extend(denoise(im.filter(ImageFilter.GaussianBlur(0.6))))
    return im


def main():
    os.makedirs(OUT, exist_ok=True)
    total = 0
    for target, names in GROUPS:
        base = names[0]
        bim = load_clean(base)
        bh = bim.crop(bim.getbbox()).size[1]
        s = target / bh
        print(f"[group {base}] target={target} base_h={bh} scale={s:.3f}")
        for name in names:
            if not os.path.exists(os.path.join(RAW, name + ".png")):
                print("MISS", name)
                continue
            im = load_clean(name)
            im = im.crop(im.getbbox())
            w, h = im.size
            s_local = s if h * s <= BASELINE - 12 else (BASELINE - 12) / h
            nw, nh = max(1, round(w * s_local)), max(1, round(h * s_local))
            im = im.resize((nw, nh), Image.LANCZOS)
            canvas = Image.new("RGBA", CANVAS, (0, 0, 0, 0))
            canvas.alpha_composite(im, ((CANVAS[0] - nw) // 2, BASELINE - nh))
            out = os.path.join(OUT, name + ".webp")
            canvas.save(out, "WEBP", quality=86, method=6)
            kb = os.path.getsize(out) / 1024
            total += kb
            print(f"  {name:16s} {nw:4d}x{nh:4d} {kb:7.1f} KB")
    print(f"TOTAL {total / 1024:.2f} MB -> {OUT}")


if __name__ == "__main__":
    main()
