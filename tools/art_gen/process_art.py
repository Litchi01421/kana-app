# -*- coding: utf-8 -*-
"""v0.8.0 美术资源后处理：raw PNG → 压缩 WebP（assets/art）+ 启动图标 mipmap。"""
import os, glob
from PIL import Image, ImageDraw, ImageOps

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RAW = os.path.join(ROOT, "tools/art_gen/raw")
ART = os.path.join(ROOT, "app/src/main/assets/art")
SCENES = os.path.join(ART, "scenes")
CHARS = os.path.join(ART, "chars")
RES = os.path.join(ROOT, "app/src/main/res")
os.makedirs(SCENES, exist_ok=True)
os.makedirs(CHARS, exist_ok=True)

SCENE_NAMES = ["school","rain_street","sakura","kitchen","festival","night_sky","magic","mountain",
               "ramen","zoo","library","park","sea","station","onsen","room","snow","forest",
               "airport","port","shop","shrine"]
CHAR_NAMES = ["shin_happy","shin_cheer","shin_surprise","shin_think","shin_shy",
              "shiro_happy","kazama_happy","nene_happy","masao_happy","bochan_happy",
              "misae_happy","hiroshi_happy","himawari_happy","yoshinaga_happy"]

total = 0
for n in SCENE_NAMES:
    im = Image.open(os.path.join(RAW, n + ".png")).convert("RGB")
    im = ImageOps.fit(im, (768, 1024), method=Image.LANCZOS, centering=(0.5, 0.5))
    out = os.path.join(SCENES, n + ".webp")
    im.save(out, "WEBP", quality=78, method=6)
    total += os.path.getsize(out)

for n in CHAR_NAMES:
    im = Image.open(os.path.join(RAW, n + ".png")).convert("RGBA")
    bbox = im.getchannel("A").getbbox()
    im = im.crop(bbox)
    w, h = im.size
    th = 640
    tw = max(1, round(w * th / h))
    if tw > 640:
        tw, th = 640, max(1, round(h * 640 / w))
    im = im.resize((tw, th), Image.LANCZOS)
    out = os.path.join(CHARS, n + ".webp")
    im.save(out, "WEBP", quality=84, method=6, alpha_quality=100)
    total += os.path.getsize(out)
    print("char", n, im.size, os.path.getsize(out))

hero = Image.open(os.path.join(RAW, "hero.png")).convert("RGB")
hero = ImageOps.fit(hero, (1280, 720), method=Image.LANCZOS)
hero.save(os.path.join(ART, "hero.webp"), "WEBP", quality=80, method=6)
total += os.path.getsize(os.path.join(ART, "hero.webp"))

# ---------- 启动图标 ----------
icon = Image.open(os.path.join(RAW, "app_icon.png")).convert("RGB")
DENS = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}
def circle_mask(sz):
    m = Image.new("L", (sz, sz), 0)
    ImageDraw.Draw(m).ellipse((0, 0, sz - 1, sz - 1), fill=255)
    return m

for d, k in DENS.items():
    folder = os.path.join(RES, "mipmap-" + d)
    legacy = round(48 * k)
    fg = round(108 * k)
    # 传统方形图标
    icon.resize((legacy, legacy), Image.LANCZOS).convert("RGBA").save(os.path.join(folder, "ic_launcher.png"))
    # 圆形图标
    sq = icon.resize((legacy, legacy), Image.LANCZOS).convert("RGBA")
    sq.putalpha(circle_mask(legacy))
    sq.save(os.path.join(folder, "ic_launcher_round.png"))
    # 自适应前景：内容缩到 66% 并圆形裁切，居中，四周透明
    inner = round(fg * 0.66)
    cut = icon.resize((inner, inner), Image.LANCZOS).convert("RGBA")
    cut.putalpha(circle_mask(inner))
    canvas = Image.new("RGBA", (fg, fg), (0, 0, 0, 0))
    off = (fg - inner) // 2
    canvas.alpha_composite(cut, (off, off))
    canvas.save(os.path.join(folder, "ic_launcher_foreground.png"))
    # 单色层：深色线条/头发 → 白色剪影
    g = ImageOps.grayscale(cut)
    mono = Image.new("RGBA", (inner, inner), (255, 255, 255, 0))
    px = mono.load(); gp = g.load()
    for y in range(inner):
        for x in range(inner):
            if cut.getpixel((x, y))[3] > 0:
                px[x, y] = (255, 255, 255, max(0, min(255, int((160 - gp[x, y]) * 2.0))))
    mcanvas = Image.new("RGBA", (fg, fg), (0, 0, 0, 0))
    mcanvas.alpha_composite(mono, (off, off))
    mcanvas.save(os.path.join(folder, "ic_launcher_monochrome.png"))

print("assets art total bytes", total)
