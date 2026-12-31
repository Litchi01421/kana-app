#!/opt/python3.12/bin/python3
"""把 22 张写实风场景插画「赛璐璐化」，使背景与新角色立绘成为同一部动画。

为什么必须做：旧场景是偏写实的柔和插画，新角色是硬描边扁平上色，
两者贴在一起就是"人物贴在照片上"的违和感 —— 这也是用户说"整体设计都很烂"的来源之一。
处理链：降色阶(4bit) + 提饱和 + 暖色统一色调 + 上/下压暗（给 UI 让位）+ 轻微描边。
"""
import os
import numpy as np
from PIL import Image, ImageEnhance, ImageFilter, ImageOps

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
SRC = os.path.join(ROOT, "app/src/main/assets/art/scenes")
OUT = os.path.join(ROOT, "app/src/main/assets/art/scenes2")
W, H = 640, 854


def stylize(path):
    im = Image.open(path).convert("RGB").resize((W, H), Image.LANCZOS)
    # 1) 扁平化色阶：动画背景只有几档色块
    im = ImageOps.posterize(im, 4)
    # 2) 提一点饱和 + 提亮，让背景不闷、不与前景角色抢注意力
    im = ImageEnhance.Color(im).enhance(1.18)
    im = ImageEnhance.Brightness(im).enhance(1.06)
    im = ImageEnhance.Contrast(im).enhance(1.04)
    arr = np.asarray(im).astype(np.float32)
    # 3) 暖色统一色调（蜡笔色偏黄）
    tint = np.array([255.0, 246.0, 214.0])
    arr = arr * 0.86 + tint * 0.14
    # 4) 极轻的描边叠加，模拟赛璐璐轮廓
    edges = np.asarray(im.filter(ImageFilter.FIND_EDGES).convert("L")).astype(np.float32)
    edges = (255.0 - edges) / 255.0
    arr = arr * (0.94 + 0.06 * edges[:, :, None])
    # 5) 上下压暗（顶部放标题、底部放对话框；半透明渐层由 UI 再叠一层）
    v = np.linspace(0, 1, H)[:, None, None]
    top = np.clip((0.14 - v) / 0.14, 0, 1) * 34
    bot = np.clip((v - 0.80) / 0.20, 0, 1) * 52
    arr = arr - top - bot
    out = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8), "RGB")
    return out


def main():
    os.makedirs(OUT, exist_ok=True)
    total = 0
    for f in sorted(os.listdir(SRC)):
        if not f.endswith(".webp"):
            continue
        o = os.path.join(OUT, f)
        stylize(os.path.join(SRC, f)).save(o, "WEBP", quality=80, method=6)
        kb = os.path.getsize(o) / 1024
        total += kb
        print(f"{f:16s} {kb:7.1f} KB")
    print(f"TOTAL {total/1024:.2f} MB -> {OUT}")


if __name__ == "__main__":
    main()
