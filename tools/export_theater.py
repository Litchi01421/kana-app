#!/usr/bin/env python3
"""v4.5.0：把 APP 轨 core/Anime2.kt（46 集 × 8 拍「かなシアター」剧本，唯一源）导出为 WEB 可加载的 JSON。

输出（--out <dir>/theater.json）：
{
  "schema": 1,
  "source": "app/src/main/java/com/kana/app/core/Anime2.kt",
  "series": {"jp": "...", "cn": "...", "tag": "..."},
  "episodes": [
    {"id":"e01","no":1,"kana":"あ","word":"あさ","wordCn":"…","wordEn":"…","wordTw":"…","wordJa":"…",
     "scene":"SCHOOL","fx":"PETALS","charId":"shin","phrase":"…","phraseCn":"…","phraseEn":"…","phraseTw":"…","phraseJa":"…",
     "title":"あ の はなし","titleCn":"あさ · 早上",
     "beats":[{"idx":0,"mood":"wave","showJp":"…","jp":"…","kana":"…","cn":"…","en":"…","tw":"…","ja":"…","tts":"…","interact":"NONE"}, …]}
  ]
}
"""
import argparse
import json
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SRC = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Anime2.kt")


def unescape(raw: str) -> str:
    out, i = [], 0
    while i < len(raw):
        ch = raw[i]
        if ch == "\\" and i + 1 < len(raw):
            nxt = raw[i + 1]
            out.append({"n": "\n", "t": "\t", '"': '"', "\\": "\\"}.get(nxt, nxt))
            i += 2
        else:
            out.append(ch)
            i += 1
    return "".join(out)


def scan_call(text: str, start: int):
    """start 指向 '(' 后的第一个字符；返回 (内部文本, 结束下标之后)。"""
    depth, i, in_str, esc = 1, start, False, False
    while i < len(text):
        ch = text[i]
        if in_str:
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
        elif ch == '"':
            in_str = True
        elif ch == "(":
            depth += 1
        elif ch == ")":
            depth -= 1
            if depth == 0:
                return text[start:i], i + 1
        i += 1
    raise ValueError("unterminated call")


def split_args(body: str):
    """按顶层逗号切分参数；字符串 / 嵌套调用整体保留为一段。"""
    args, buf, i, in_str, esc, depth = [], [], 0, False, False, 0
    while i < len(body):
        ch = body[i]
        if in_str:
            buf.append(ch)
            if esc:
                esc = False
            elif ch == "\\":
                esc = True
            elif ch == '"':
                in_str = False
        elif ch == '"':
            in_str = True
            buf.append(ch)
        elif ch == "(":
            depth += 1
            buf.append(ch)
        elif ch == ")":
            depth -= 1
            buf.append(ch)
        elif ch == "," and depth == 0:
            args.append("".join(buf).strip())
            buf = []
        else:
            buf.append(ch)
        i += 1
    tail = "".join(buf).strip()
    if tail:
        args.append(tail)
    return args


def as_str(tok: str) -> str:
    tok = tok.strip()
    assert tok.startswith('"') and tok.endswith('"'), tok[:60]
    return unescape(tok[1:-1])


def as_enum(tok: str, enum: str) -> str:
    tok = tok.strip()
    prefix = enum + "."
    assert tok.startswith(prefix), tok[:60]
    return tok[len(prefix):]


def as_int(tok: str) -> int:
    return int(tok.strip())


def parse_beats(body: str):
    beats = []
    for m in re.finditer(r"\bBeat\(", body):
        inner, _ = scan_call(body, m.end())
        a = split_args(inner)
        if not a[0].strip().startswith('"'):
            continue  # 跳过 data class Beat(...) 声明
        assert len(a) == 12, len(a)
        beats.append({
            "epId": as_str(a[0]), "idx": as_int(a[1]), "mood": as_str(a[2]),
            "showJp": as_str(a[3]), "jp": as_str(a[4]), "kana": as_str(a[5]),
            "cn": as_str(a[6]), "en": as_str(a[7]), "tw": as_str(a[8]), "ja": as_str(a[9]),
            "tts": as_str(a[10]), "interact": as_str(a[11]),
        })
    return beats


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    text = open(SRC, encoding="utf-8").read()
    # 去注释（字符串里的 // 这里不存在）
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    text = re.sub(r"//[^\n]*", "", text)

    series = {}
    for key in ("SERIES_JP", "SERIES_CN", "SERIES_TAG"):
        m = re.search(r"const val %s = \"((?:[^\"\\\\]|\\\\.)*)\"" % key, text)
        assert m, key
        series[{"SERIES_JP": "jp", "SERIES_CN": "cn", "SERIES_TAG": "tag"}[key]] = unescape(m.group(1))

    episodes = []
    for m in re.finditer(r"\bEpisode\(", text):
        inner, _ = scan_call(text, m.end())
        a = split_args(inner)
        if not a[0].strip().startswith('"'):
            continue  # 跳过 data class Episode(...) 声明
        assert len(a) == 17, (len(a), a[0][:20])
        ep_id, no, kana, word = as_str(a[0]), as_int(a[1]), as_str(a[2]), as_str(a[3])
        word_cn, word_en, word_tw, word_ja = as_str(a[4]), as_str(a[5]), as_str(a[6]), as_str(a[7])
        scene, fx = as_enum(a[8], "StageScene"), as_enum(a[9], "StageFx")
        char_id = as_str(a[10])
        phrase, phrase_cn, phrase_en, phrase_tw, phrase_ja = as_str(a[11]), as_str(a[12]), as_str(a[13]), as_str(a[14]), as_str(a[15])
        assert a[16].startswith("listOf("), a[16][:30]
        beats = parse_beats(a[16])
        assert len(beats) == 8, (ep_id, len(beats))
        for i, b in enumerate(beats):
            assert b["epId"] == ep_id and b["idx"] == i, (ep_id, b["idx"])
        episodes.append({
            "id": ep_id, "no": no, "kana": kana, "word": word,
            "wordCn": word_cn, "wordEn": word_en, "wordTw": word_tw, "wordJa": word_ja,
            "scene": scene, "fx": fx, "charId": char_id,
            "phrase": phrase, "phraseCn": phrase_cn, "phraseEn": phrase_en, "phraseTw": phrase_tw, "phraseJa": phrase_ja,
            "title": f"{kana} の はなし", "titleCn": f"{word} · {word_cn}",
            "beats": [{k: b[k] for k in ("idx", "mood", "showJp", "jp", "kana", "cn", "en", "tw", "ja", "tts", "interact")} for b in beats],
        })

    assert len(episodes) == 46, len(episodes)
    assert [e["no"] for e in episodes] == list(range(1, 47))
    doc = {"schema": 1, "source": "app/src/main/java/com/kana/app/core/Anime2.kt", "series": series, "episodes": episodes}
    os.makedirs(args.out, exist_ok=True)
    with open(os.path.join(args.out, "theater.json"), "w", encoding="utf-8") as f:
        json.dump(doc, f, ensure_ascii=False, indent=1)
        f.write("\n")
    print(f"theater episodes={len(episodes)} beats={sum(len(e['beats']) for e in episodes)}")

    # 同时导出 TTS 索引（key -> 文件相对路径），供 WEB 播报
    idx_path = os.path.join(ROOT, "app/src/main/assets/tts_extra/index.txt")
    if os.path.exists(idx_path):
        mapping = {}
        for line in open(idx_path, encoding="utf-8"):
            line = line.strip()
            if not line or "|" not in line:
                continue
            k, rel = line.split("|", 1)
            if k.startswith("l:"):
                mapping[k] = os.path.basename(rel)
        with open(os.path.join(args.out, "theater_audio.json"), "w", encoding="utf-8") as f:
            json.dump(mapping, f, ensure_ascii=False, indent=0)
            f.write("\n")
        print(f"theater_audio keys={len(mapping)}")


if __name__ == "__main__":
    main()
