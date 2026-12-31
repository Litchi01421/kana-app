#!/opt/python3.12/bin/python3
"""v2 帧动画生成器：把静态立绘拆成「部件 + 枢轴」，逐帧做仿射，
输出真正的逐帧序列（每帧像素都不同），而不是单图位移。

为什么这样做而不是让模型出 spritesheet：
  * 生成式 spritesheet 跨格一致性差、透明底不可控；
  * 2D 卡通片的行业做法本来就是 cut-out + 逐帧渲染，脸的大小严格不变。

输出：app/src/main/assets/art/anim2/<clip>/f00.webp ...(480x600) + clips.json
"""
import json
import math
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import normalize as N  # noqa: E402

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.abspath(os.path.join(HERE, "../../app/src/main/assets/art/chars2"))
OUT = os.path.abspath(os.path.join(HERE, "../../app/src/main/assets/art/anim2"))

FW, FH = 480, 600          # 输出帧尺寸（母版 960x1200 的等比一半）


def part(full, box, pivot, rot, dy, canvas, sy=1.0, dx=0.0):
    """从整图切一块，绕枢轴旋转 rot 度、整体平移 dy，贴回画布。"""
    W, H = full.size
    b = box
    x0, y0, x1, y1 = [int(v) for v in (b[0] * W, b[1] * H, b[2] * W, b[3] * H)]
    m = int(0.22 * max(x1 - x0, y1 - y0))            # 边距，避免旋转裁边
    eb = (max(0, x0 - m), max(0, y0 - m), min(W, x1 + m), min(H, y1 + m))
    piece = full.crop(eb)
    px, py = pivot[0] * W - eb[0], pivot[1] * H - eb[1]
    if abs(sy - 1.0) > 0.01:
        nw = max(1, int(piece.width))
        nh = max(1, int(piece.height * sy))
        piece = piece.resize((nw, nh), Image.LANCZOS)
        py = py * sy                                  # 枢轴随底边一起缩放
    if abs(rot) < 0.01 and abs(dy) < 0.01 and abs(dx) < 0.01:
        canvas.alpha_composite(piece, (int(eb[0] + dx), int(eb[1])))
        return
    rot_img = piece.rotate(-rot, resample=Image.BICUBIC, center=(px, py), expand=True)
    nw, nh = rot_img.size
    # expand 后中心变了：原中心 (w/2,h/2) -> 新中心 (nw/2,nh/2)
    cw, ch = piece.size[0] / 2, piece.size[1] / 2
    ncw, nch = nw / 2, nh / 2
    tx = px - cw
    ty = py - ch
    rad = math.radians(rot)
    rx = tx * math.cos(rad) - ty * math.sin(rad)
    ry = tx * math.sin(rad) + ty * math.cos(rad)
    new_px, new_py = ncw + rx, nch + ry
    canvas.alpha_composite(rot_img, (int(eb[0] + px - new_px + dx), int(eb[1] + py - new_py + dy)))


def build(clip):
    full = Image.open(os.path.join(SRC, clip["src"] + ".webp")).convert("RGBA")
    bbox = full.getbbox()
    net = full.crop(bbox)
    # 以净图为坐标系做变换，最后贴回母版画布（脚底对齐 + 居中，与静态帧一致）
    ox = (960 - net.width) // 2
    oy = N.BASELINE - net.height
    base = net.copy()
    for r in clip.get("erase", []):
        W, H = net.size
        base.paste((0, 0, 0, 0), (int(r[0] * W), int(r[1] * H), int(r[2] * W), int(r[3] * H)))
    frames = []
    for i in range(clip["frames"]):
        t = i / clip["frames"]
        canvas = base.copy()
        for p in clip["parts"]:
            ph = math.radians(p.get("phase", 0))
            w = math.sin(2 * math.pi * t + ph)
            part(net, p["box"], p["pivot"], p.get("rot", 0) * w, p.get("dy", 0) * w,
                 canvas,
                 sy=1.0 + p.get("sy", 0) * w, dx=p.get("dx", 0) * w)
        bounce = clip.get("bounce", 0) * abs(math.sin(2 * math.pi * t + math.radians(clip.get("bounce_phase", 0))))
        plate = Image.new("RGBA", (960, 1200), (0, 0, 0, 0))
        plate.alpha_composite(canvas, (ox, int(oy - bounce)))
        frames.append(plate.resize((FW, FH), Image.LANCZOS))
    d = os.path.join(OUT, clip["name"])
    os.makedirs(d, exist_ok=True)
    for i, f in enumerate(frames):
        f.save(os.path.join(d, f"f{i:02d}.webp"), "WEBP", quality=84, method=6)
    return {"name": clip["name"], "frames": len(frames), "fps": clip["fps"], "size": [FW, FH]}



CY = [
    # 16 帧跑步：头完全不动（避免脸部错位），两条腿与双臂反相摆动，整体上下弹跳
    {
        "name": "run", "src": "shin_run", "frames": 16, "fps": 16, "bounce": 16,
        "erase": [(0.10, 0.880, 0.58, 1.00), (0.53, 0.800, 1.00, 1.00),
                  (0.00, 0.510, 0.29, 0.655), (0.725, 0.450, 1.00, 0.595)],
        "parts": [
            {"box": (0.53, 0.790, 1.00, 1.00), "pivot": (0.66, 0.815), "rot": -20, "phase": 180},
            {"box": (0.725, 0.440, 1.00, 0.595), "pivot": (0.770, 0.460), "rot": 15, "phase": 0},
            {"box": (0.10, 0.870, 0.58, 1.00), "pivot": (0.29, 0.885), "rot": 20, "phase": 0},
            {"box": (0.00, 0.500, 0.29, 0.655), "pivot": (0.225, 0.520), "rot": -15, "phase": 180},
        ],
    },
    # 12 帧挥手：只让举起的手绕肩摆动
    {
        "name": "wave", "src": "shin_wave", "frames": 12, "fps": 12, "bounce": 3,
        "erase": [(0.00, 0.02, 0.44, 0.50)],
        "parts": [
            {"box": (0.00, 0.02, 0.46, 0.50), "pivot": (0.30, 0.46), "rot": 15, "phase": 0},
        ],
    },
    # 14 帧欢呼：整体抛物线弹跳（不切部件，避免破坏张臂造型）
    {
        "name": "cheer", "src": "shin_cheer", "frames": 14, "fps": 14, "bounce": 44,
        "parts": [],
    },
    # 10 帧说话：只做嘴部垂直缩放（卡通口型开合），头与身体静止
    {
        "name": "talk", "src": "shin_talk", "frames": 10, "fps": 10, "bounce": 2,
        "erase": [(0.375, 0.295, 0.690, 0.395)],
        "parts": [
            {"box": (0.375, 0.295, 0.690, 0.395), "pivot": (0.530, 0.345), "sy": 0.09, "phase": 0},
        ],
    },
    # 16 帧待机呼吸
    {
        "name": "idle", "src": "shin_base", "frames": 16, "fps": 10, "bounce": 4,
        "parts": [],
    },
    # 10 帧惊讶抖动
    {
        "name": "surprise", "src": "shin_surprise", "frames": 10, "fps": 12, "bounce": 0,
        "parts": [],
        "shake": 6,
    },
    # 12 帧小白跑
    {
        "name": "shiro_run", "src": "shiro_run", "frames": 12, "fps": 14, "bounce": 10,
        "parts": [],
    },
]


def main():
    os.makedirs(OUT, exist_ok=True)
    meta = []
    for c in CY:
        m = build(c)
        d = os.path.join(OUT, c["name"])
        kb = sum(os.path.getsize(os.path.join(d, f)) for f in os.listdir(d)) / 1024
        print(f"{m['name']:10s} {m['frames']:2d}f @{m['fps']}fps  {kb:7.1f} KB")
        meta.append(m)
    with open(os.path.join(OUT, "clips.json"), "w") as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    print("->", OUT)


if __name__ == "__main__":
    main()
