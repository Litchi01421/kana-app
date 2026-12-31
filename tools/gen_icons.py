#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
五档启动图标生成（v0.4 和かわ・樱花粉 #D2345F）

设计口径
- 底色：樱花粉渐变 #DE4A78 -> #B0254D（垂直线性，上浅下深，保持白色字面在深色端仍有对比）
- 字面：Noto Sans CJK JP Bold 的「あ」，纯白 #FFFFFF；右上角一朵白色小樱花（5 瓣 + 花心）
- 形状：22% 圆角方形（Android 8.0 以下 legacy 图标）；8.0+ 走 adaptive-icon：
  背景为纯色 #D2345F，前景为「あ」+ 小樱花，整体落在 66/108dp 安全区（0.611）
- 尺寸：mdpi 48 / hdpi 72 / xhdpi 96 / xxhdpi 144 / xxxhdpi 192
  前景层：108dp 对应 mdpi 108 / hdpi 162 / xhdpi 216 / xxhdpi 324 / xxxhdpi 432
"""
import math
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app/src/main/res")
FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"

BRAND_TOP = (0xDE, 0x4A, 0x78)
BRAND_BOTTOM = (0xB0, 0x25, 0x4D)
BRAND_HEX = "#D2345F"
GLYPH = "あ"
CH = "あ"

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}
# 108dp 自适应图标前景层
FG_DENSITIES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}


def gradient(size):
    img = Image.new("RGB", (size, size), BRAND_TOP)
    px = img.load()
    for y in range(size):
        t = y / max(size - 1, 1)
        c = tuple(round(BRAND_TOP[i] + (BRAND_BOTTOM[i] - BRAND_TOP[i]) * t) for i in range(3))
        for x in range(size):
            px[x, y] = c
    return img


def draw_glyph(canvas, box_ratio, font_ratio):
    """在 canvas 中心绘制白字，字号 = 画布 * font_ratio"""
    size = canvas.size[0]
    font = ImageFont.truetype(FONT, int(size * font_ratio))
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(layer)
    l, t, r, b = d.textbbox((0, 0), CH, font=font)
    w, h = r - l, b - t
    d.text(((size - w) / 2 - l, (size - h) / 2 - t), CH, font=font, fill=(255, 255, 255, 255))
    # 右上角小樱花：5 个圆瓣 + 花心（白色实心，主题图标里作为镂空/着色轮廓同样可读）
    if box_ratio > 0:
        cx, cy, r = size * 0.705, size * 0.295, size * 0.055
        for i in range(5):
            ang = math.radians(i * 72 - 90)
            px = cx + math.cos(ang) * r * 1.15
            py = cy + math.sin(ang) * r * 1.15
            d.ellipse([px - r, py - r, px + r, py + r], fill=(255, 255, 255, 255))
        d.ellipse([cx - r * 0.75, cy - r * 0.75, cx + r * 0.75, cy + r * 0.75], fill=(255, 255, 255, 255))
    return Image.alpha_composite(canvas.convert("RGBA"), layer)


def rounded_mask(size, radius_ratio=0.22):
    s = 4  # 超采样抗锯齿
    m = Image.new("L", (size * s, size * s), 0)
    ImageDraw.Draw(m).rounded_rectangle(
        [0, 0, size * s - 1, size * s - 1], radius=int(size * s * radius_ratio), fill=255
    )
    return m.resize((size, size), Image.LANCZOS)


def main():
    for dpi, size in DENSITIES.items():
        base = gradient(size).convert("RGBA")
        icon = draw_glyph(base, 0.72, 0.58)
        icon.putalpha(rounded_mask(size))
        # 圆形变体（android:roundIcon，仅 API<26 会用到）
        circle = draw_glyph(gradient(size).convert("RGBA"), 0.72, 0.56)
        cm = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(cm).ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
        circle.putalpha(cm.resize((size, size), Image.LANCZOS))
        circle.save(os.path.join(RES, f"mipmap-{dpi}", "ic_launcher_round.png"), "PNG", optimize=True)
        out = os.path.join(RES, f"mipmap-{dpi}", "ic_launcher.png")
        os.makedirs(os.path.dirname(out), exist_ok=True)
        icon.save(out, "PNG", optimize=True)
        print("legacy", dpi, size, os.path.getsize(out))

        # 自适应前景：透明底 + 白字，字形占位 <= 安全区 66/108
        fg_size = FG_DENSITIES[dpi]
        fg = Image.new("RGBA", (fg_size, fg_size), (0, 0, 0, 0))
        fg = draw_glyph(fg, 1.0, 0.42)  # 0.42 * 108 = 45dp 视觉字面，含安全区留白
        fout = os.path.join(RES, f"mipmap-{dpi}", "ic_launcher_foreground.png")
        fg.save(fout, "PNG", optimize=True)
        print("foreground", dpi, fg_size, os.path.getsize(fout))

        # monochrome 层：同尺寸、纯白字形，供 Android 13+ 主题图标着色
        mono = draw_glyph(Image.new("RGBA", (fg_size, fg_size), (0, 0, 0, 0)), 1.0, 0.42)
        mono.save(os.path.join(RES, f"mipmap-{dpi}", "ic_launcher_monochrome.png"), "PNG", optimize=True)

    anydpi = os.path.join(RES, "mipmap-anydpi")
    os.makedirs(anydpi, exist_ok=True)
    xml = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
        '</adaptive-icon>\n'
    )
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        with open(os.path.join(anydpi, name), "w", encoding="utf-8") as f:
            f.write(xml)

    colors = os.path.join(RES, "values", "colors.xml")
    os.makedirs(os.path.dirname(colors), exist_ok=True)
    with open(colors, "w", encoding="utf-8") as f:
        f.write(
            '<?xml version="1.0" encoding="utf-8"?>\n'
            "<resources>\n"
            '    <color name="ic_launcher_background">' + BRAND_HEX + '</color>\n'
            "</resources>\n"
        )
    print("adaptive xml + colors written")


if __name__ == "__main__":
    main()
