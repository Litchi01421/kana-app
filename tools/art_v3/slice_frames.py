#!/opt/python3.12/bin/python3
"""v3.0 帧动画切片器：把 image_gen 产出的 3x2 / 2x2 透明底精灵图切成逐帧 webp。
输出 app/src/main/assets/art/anim3/<clip>/fNN.webp（统一 480x520、脚底基线对齐 440）
以及 clips.json 供 Kotlin 读取。"""
import json, os, glob
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "raw_sheets")
OUT = os.path.abspath(os.path.join(HERE, "../../app/src/main/assets/art/anim2"))
CANVAS_W, CANVAS_H = 480, 520
BASE_Y = 504          # 脚底基线（像素）
TARGET_H = 432        # 归一化后的站立高度

SPEC = [
    ("wave",     "wave.png",     3, 2, 10, False),
    ("cheer",    "cheer.png",    3, 2, 11, False),
    ("talk",     "talk.png",     3, 2, 7,  False),
    ("idle",     "idle.png",     3, 2, 5,  False),
    ("surprise", "surprise.png", 2, 2, 6,  False),
    ("run",      "run.png",      3, 2, 12, True),
    ("shiro_run","shiro_run.png",3, 2, 11, "shiro"),
    ("kazama_wave","kazama_wave.png",3,2,10,False),
    ("nene_wave","nene_wave.png",3,2,10,False),
    ("masao_wave","masao_wave.png",3,2,10,False),
    ("bochan_wave","bochan_wave.png",3,2,10,False),
    ("himawari_wave","himawari_wave.png",3,2,8,False),
    ("misae_wave","misae_wave.png",3,2,10,False),
    ("hiroshi_wave","hiroshi_wave.png",3,2,10,False),
    ("yoshinaga_wave","yoshinaga_wave.png",3,2,10,False),
]

def blit(canvas, img, ox, oy):
    """把 img 贴到 canvas 的 (ox, oy)，正确处理负坐标（PIL 对负 dest 会裁坏）。"""
    sx0 = max(0, -ox); sy0 = max(0, -oy)
    sx1 = min(img.width, canvas.width - ox); sy1 = min(img.height, canvas.height - oy)
    if sx1 <= sx0 or sy1 <= sy0:
        return
    canvas.alpha_composite(img.crop((sx0, sy0, sx1, sy1)), (ox + sx0, oy + sy0))


def slice_sheet(path, cols, rows):
    im = Image.open(path).convert("RGBA")
    W, H = im.size
    cw, ch = W // cols, H // rows
    frames = []
    for r in range(rows):
        for c in range(cols):
            cell = im.crop((c * cw, r * ch, (c + 1) * cw, (r + 1) * ch))
            bb = cell.getbbox()
            if bb is None:
                frames.append(None); continue
            frames.append((cell, bb))
    return frames

def main():
    clips = []
    contact = []
    for name, fn, cols, rows, fps, anchored in SPEC:
        frames = slice_sheet(os.path.join(SRC, fn), cols, rows)
        frames = [f for f in frames if f]
        cells = [cell for cell, _ in frames]
        bbs = [bb for _, bb in frames]
        outdir = os.path.join(OUT, name); os.makedirs(outdir, exist_ok=True)
        for old in glob.glob(os.path.join(outdir, "f*.webp")):
            os.remove(old)
        if anchored == "shiro":
            maxw = max(bb[2] - bb[0] for bb in bbs)
            sc = 420 / maxw
            for i, (cell, bb) in enumerate(frames):
                img = cell.resize((max(1, int(cell.width * sc)), max(1, int(cell.height * sc))), Image.LANCZOS)
                x0, y0, x1, y1 = [int(v * sc) for v in bb]
                canvas = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
                ox = CANVAS_W // 2 - (x0 + (x1 - x0) // 2)
                oy = BASE_Y - y1
                blit(canvas, img, ox, oy)
                canvas.save(os.path.join(outdir, "f%02d.webp" % i), "WEBP", quality=82, method=6)
                contact.append(canvas)
        elif anchored:
            # 每帧自对齐：按本帧 bbox 高度缩放到 TARGET_H，脚底贴 BASE_Y，水平居中
            for i, ((cell, bb), _) in enumerate(zip(frames, frames)):
                bh = bb[3] - bb[1]
                bw0 = bb[2] - bb[0]
                sc = min(TARGET_H / bh, (CANVAS_W - 24) / bw0)
                img = cell.resize((max(1, int(cell.width * sc)), max(1, int(cell.height * sc))), Image.LANCZOS)
                x0, y0, x1, y1 = [int(v * sc) for v in bb]
                bw = x1 - x0
                canvas = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
                ox = CANVAS_W // 2 - (x0 + bw // 2)
                oy = BASE_Y - y1
                blit(canvas, img, ox, oy)
                canvas.save(os.path.join(outdir, "f%02d.webp" % i), "WEBP", quality=82, method=6)
                contact.append(canvas)
        else:
            # 保留帧间相对位移（跳跃）：以第 0 帧站立身高定比例，全部帧共用一个地面基线
            bh0 = bbs[0][3] - bbs[0][1]
            maxw = max(bb[2] - bb[0] for bb in bbs)
            sc = min(TARGET_H / bh0, (CANVAS_W - 24) / maxw)
            for i, (cell, bb) in enumerate(frames):
                img = cell.resize((max(1, int(cell.width * sc)), max(1, int(cell.height * sc))), Image.LANCZOS)
                x0, y0, x1, y1 = [int(v * sc) for v in bb]
                canvas = Image.new("RGBA", (CANVAS_W, CANVAS_H), (0, 0, 0, 0))
                ox = CANVAS_W // 2 - (x0 + (x1 - x0) // 2)
                oy = BASE_Y - int(bbs[0][3] * sc)
                blit(canvas, img, ox, oy)
                canvas.save(os.path.join(outdir, "f%02d.webp" % i), "WEBP", quality=82, method=6)
                contact.append(canvas)
        clips.append({"name": name, "frames": len(frames), "fps": fps, "loop": True, "size": [CANVAS_W, CANVAS_H]})
        print(name, len(frames), "fps", fps, "anchored" if anchored else "grounded", "scale %.3f" % (sc))
    with open(os.path.join(OUT, "clips.json"), "w") as f:
        json.dump(clips, f, ensure_ascii=False, indent=1)
    cw, ch = 160, 180
    sheet = Image.new("RGB", (cw * 6, ch * len(SPEC)), (250, 244, 230))
    k = 0
    for r in range(len(SPEC)):
        for i in range(6):
            if k < len(contact):
                t = contact[k].copy(); t.thumbnail((cw - 8, ch - 8))
                sheet.paste(t, (i * cw + (cw - t.width) // 2, r * ch + (ch - t.height)), t)
            k += 1
    sheet.save("/tmp/artreview/anim3_contact.png")
    print("contact saved")

if __name__ == "__main__":
    main()
