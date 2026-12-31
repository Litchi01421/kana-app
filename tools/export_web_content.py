#!/usr/bin/env python3
"""v4.3.0：把 APP 轨 core/ 里的 N5 内容（Kotlin 字面量，唯一源）导出为 WEB 线可加载的 JSON。

- N5Words.kt 的 `N5Word(...)` 构造调用 → n5_words.json（72 条）
- N5Sentences.kt 的 `N5Sentence(...)` 构造调用 → n5_sentences.json（20 条）

WEB 分支不复制 Kotlin 数据，只复制本脚本的输出（web/scripts/sync-content.mjs 调用本脚本）。
用法：python3 tools/export_web_content.py --out <dir>
"""
import argparse
import json
import os
import re

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
WORDS_KT = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/N5Words.kt")
SENTS_KT = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/N5Sentences.kt")

TOKEN = re.compile(r'\s*(?:"((?:[^"\\]|\\.)*)"|(listOf\([^)]*\))|(WordCategory\.[A-Z_]+)|([A-Za-z0-9_]+)|(,)|(\())')


def unescape_kt(raw: str) -> str:
    """只还原 Kotlin 字符串里的常见转义（\\" 与 \\\\），其余字符按原样保留（含中文）。"""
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


def split_args(body: str):
    """把构造调用括号内的参数切成 token 序列（字符串 / WordCategory.X / listOf(...) / 其他裸值）。"""
    out, i = [], 0
    while i < len(body):
        m = TOKEN.match(body, i)
        if not m:
            i += 1
            continue
        i = m.end()
        if m.group(1) is not None:
            out.append(("str", unescape_kt(m.group(1))))
        elif m.group(2) is not None:
            out.append(("list", re.findall(r'"([^"]*)"', m.group(2))))
        elif m.group(3) is not None:
            out.append(("cat", m.group(3).split(".", 1)[1]))
        elif m.group(4) is not None:
            out.append(("bare", m.group(4)))
    return out


def parse_calls(path: str, name: str):
    text = open(path, encoding="utf-8").read()
    # 去掉块注释与行注释，避免注释里的示例被当成数据
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    text = re.sub(r"//[^\n]*", "", text)
    calls = []
    for m in re.finditer(re.escape(name) + r"\(", text):
        start = m.end()
        depth, i, in_str, esc = 1, start, False, False
        while i < len(text) and depth > 0:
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
            i += 1
        body = text[start : i - 1]
        args = split_args(body)
        if args and args[0][0] == "str":  # 跳过 data class 声明等非调用
            calls.append(args)
    return calls


def export_words():
    items = []
    for a in parse_calls(WORDS_KT, "N5Word"):
        assert len(a) in (7, 8, 9), a
        assert a[6][0] == "cat", a
        items.append(
            {
                "id": a[0][1],
                "write": a[1][1],
                "kana": a[2][1],
                "romaji": a[3][1],
                "cn": a[4][1],
                "en": a[5][1],
                "category": a[6][1],
                "exKana": a[7][1] if len(a) > 7 else None,
                "exCn": a[8][1] if len(a) > 8 else None,
            }
        )
    return {"schema": 1, "source": "app/src/main/java/com/kana/app/core/N5Words.kt", "prefix": "w:", "items": items}


def export_sentences():
    items = []
    for a in parse_calls(SENTS_KT, "N5Sentence"):
        assert len(a) in (6, 7), a
        items.append(
            {
                "id": a[0][1],
                "write": a[1][1],
                "kana": a[2][1],
                "romaji": a[3][1],
                "cn": a[4][1],
                "en": a[5][1],
                "words": a[6][1] if len(a) > 6 and a[6][0] == "list" else [],
            }
        )
    return {"schema": 1, "source": "app/src/main/java/com/kana/app/core/N5Sentences.kt", "prefix": "s:", "items": items}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    words = export_words()
    sents = export_sentences()
    for fname, doc in (("n5_words.json", words), ("n5_sentences.json", sents)):
        with open(os.path.join(args.out, fname), "w", encoding="utf-8") as f:
            json.dump(doc, f, ensure_ascii=False, indent=1)
            f.write("\n")
    ids = [w["id"] for w in words["items"]]
    assert len(ids) == len(set(ids)), "duplicate word id"
    print(f"n5_words={len(words['items'])} n5_sentences={len(sents['items'])} -> {args.out}")


if __name__ == "__main__":
    main()
