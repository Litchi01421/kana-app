#!/usr/bin/env python3
"""v3.9.0 国际化资源生成器：由 values/strings.xml 为基准生成 values-zh-rTW 与 values-ja。

设计：
- 键集合、顺序、占位符、plurals 结构完全对齐源文件；
- 译文来自 tools/i18n_data.py 的 TW / JA（人工编写，非机器翻译）；
- 生成前校验：源里每个键在两套译文里都非空、占位符集合一致、不含禁词；
- 新语言复数不区分单复数，one 与 other 同文。

改界面文案请先改 values/strings.xml，再补 i18n_data.py，最后重跑本脚本。
"""
import argparse
import json
import os
import re
import xml.etree.ElementTree as ET

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SRC = os.path.join(ROOT, "app/src/main/res/values/strings.xml")
TW_DIR = os.path.join(ROOT, "app/src/main/res/values-zh-rTW")
JA_DIR = os.path.join(ROOT, "app/src/main/res/values-ja")
EN_DIR = os.path.join(ROOT, "app/src/main/res/values-en")

# v4.2.0：WEB 线（web 分支）从同一份 XML 源产出 JSON，键集合与 values/strings.xml 完全一致。
JSON_LOCALES = [
    ("zh-CN", "values", "简体中文"),
    ("en", "values-en", "English"),
    ("zh-TW", "values-zh-rTW", "繁體中文（臺灣）"),
    ("ja", "values-ja", "日本語"),
]
ANDROID_ESCAPE = {"'": "'", '"': '"', "n": "\n", "t": "\t", "\\": "\\"}

PLACEHOLDER = re.compile(r"%(\d+)\$[sd]")
FORBIDDEN = ["可商用", "MIT", "CC BY-NC-SA"]

import i18n_data
from i18n_web import WEB_EXTRAS


def esc(s: str) -> str:
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")


def parse_source():
    tree = ET.parse(SRC)
    strings, plurals = [], {}
    for e in tree.getroot():
        if e.tag == "string":
            strings.append(
                (e.get("name"), e.text or "", e.get("tools:ignore"))
            )
        elif e.tag == "plurals":
            items = {i.get("quantity"): (i.text or "") for i in e.iter("item")}
            plurals[e.get("name")] = items
    return strings, plurals


def placeholders(text: str):
    return sorted(PLACEHOLDER.findall(text))


def validate(strings, plurals):
    problems = []
    for key, zh, _ in strings:
        for locale, table in (("TW", i18n_data.TW), ("JA", i18n_data.JA)):
            val = table.get(key)
            if val is None:
                problems.append(f"{locale} 缺键 {key}")
                continue
            if not val.strip():
                problems.append(f"{locale} 空值 {key}")
            if placeholders(zh) != placeholders(val):
                problems.append(f"{locale} 占位符不一致 {key}: {placeholders(zh)} vs {placeholders(val)}")
            for bad in FORBIDDEN:
                if bad in val:
                    problems.append(f"{locale} 禁词 {bad} @ {key}")
    for key, items in plurals.items():
        zh = items["other"]
        for locale, table in (("TW", i18n_data.PLURAL_TW), ("JA", i18n_data.PLURAL_JA)):
            val = table.get(key)
            if val is None:
                problems.append(f"{locale} 缺复数键 {key}")
                continue
            if placeholders(zh) != placeholders(val):
                problems.append(f"{locale} 复数占位符不一致 {key}")
            for bad in FORBIDDEN:
                if bad in val:
                    problems.append(f"{locale} 禁词 {bad} @ {key}")
    if problems:
        raise SystemExit("校验失败：\n" + "\n".join(problems))


def emit(strings, plurals, table, plural_table, out_dir, comment):
    lines = ['<?xml version="1.0" encoding="utf-8"?>', f"<!-- {comment} -->",
             '<resources xmlns:tools="http://schemas.android.com/tools">']
    for key, zh, ignore in strings:
        val = esc(table[key])
        attr = f' tools:ignore="{ignore}"' if ignore else ""
        lines.append(f'    <string name="{key}"{attr}>{val}</string>')
    for key, items in plurals.items():
        val = esc(plural_table[key])
        # v4.1.0：繁中 / 日语不区分单复数，只输出 other；保留 one 会触发 lint UnusedQuantity。
        lines.append(f'    <plurals name="{key}">')
        lines.append(f'        <item quantity="other">{val}</item>')
        lines.append("    </plurals>")
    lines.append("</resources>")
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "strings.xml"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def unescape_android(text: str) -> str:
    """把 Android string 资源里的转义（\\' \\" \\n \\t \\\\）还原为纯文本，供 JSON 使用。"""
    return re.sub(r"\\(.)", lambda m: ANDROID_ESCAPE.get(m.group(1), m.group(0)), text)


def parse_locale(res_dir: str):
    """解析任一 values*/strings.xml → (strings{key:text}, plurals{key:{qty:text}})，文本已还原转义。"""
    tree = ET.parse(os.path.join(ROOT, "app/src/main/res", res_dir, "strings.xml"))
    strings, plurals = {}, {}
    for e in tree.getroot():
        if e.tag == "string":
            strings[e.get("name")] = unescape_android(e.text or "")
        elif e.tag == "plurals":
            plurals[e.get("name")] = {
                i.get("quantity"): unescape_android(i.text or "") for i in e.iter("item")
            }
    return strings, plurals


def check_web_extras():
    """WEB 专属键四语齐全、非空、占位符与 zh-CN 一致、无禁词。"""
    ref = WEB_EXTRAS["zh-CN"]
    for locale, table in WEB_EXTRAS.items():
        if sorted(table) != sorted(ref):
            raise SystemExit(f"WEB_EXTRAS[{locale}] 键集合与 zh-CN 不一致")
        for key, val in table.items():
            if not val.strip():
                raise SystemExit(f"WEB_EXTRAS[{locale}] 空值 {key}")
            if placeholders(ref[key]) != placeholders(val):
                raise SystemExit(f"WEB_EXTRAS[{locale}] 占位符不一致 {key}")
            for bad in FORBIDDEN:
                if bad in val:
                    raise SystemExit(f"WEB_EXTRAS[{locale}] 禁词 {bad} @ {key}")


def emit_json(out_dir: str):
    """v4.2.0：--emit-json 产出四语 JSON（键与 XML 一一对应；四语键集合必须完全一致）。"""
    os.makedirs(out_dir, exist_ok=True)
    ref_keys = None
    stats = []
    check_web_extras()
    for locale, res_dir, label in JSON_LOCALES:
        strings, plurals = parse_locale(res_dir)
        extras = WEB_EXTRAS.get(locale, {})
        overlap = sorted(set(extras) & set(strings))
        if overlap:
            raise SystemExit(f"{locale} WEB_EXTRAS 与 Android 资源键冲突：{overlap[:5]}")
        strings.update(extras)
        keys = (sorted(strings), sorted(plurals))
        if ref_keys is None:
            ref_keys = keys
        elif keys != ref_keys:
            missing = set(ref_keys[0]) ^ set(keys[0])
            raise SystemExit(f"{locale} 键集合与基准不一致：{sorted(missing)[:10]}")
        doc = {
            "locale": locale,
            "label": label,
            "schema": 1,
            "source": "tools/gen_i18n.py --emit-json",
            "strings": dict(sorted(strings.items())),
            "plurals": dict(sorted(plurals.items())),
        }
        path = os.path.join(out_dir, f"strings.{locale}.json")
        with open(path, "w", encoding="utf-8") as f:
            json.dump(doc, f, ensure_ascii=False, indent=1)
            f.write("\n")
        stats.append(f"{locale}:{len(strings)}/{len(plurals)}")
    return " ".join(stats)


def main():
    ap = argparse.ArgumentParser(description="生成 zh-rTW / ja strings.xml，并可产出四语 JSON")
    ap.add_argument("--emit-json", metavar="DIR", help="同时把四语字符串写成 strings.<locale>.json 到 DIR")
    args = ap.parse_args()
    strings, plurals = parse_source()
    validate(strings, plurals)
    emit(strings, plurals, i18n_data.TW, i18n_data.PLURAL_TW, TW_DIR,
         "繁體中文（臺灣）。键集合/占位符与 values/strings.xml 对齐（StringsConsistencyTest 守护）。")
    emit(strings, plurals, i18n_data.JA, i18n_data.PLURAL_JA, JA_DIR,
         "日本語（こども向け）。键集合/占位符与 values/strings.xml 对齐（StringsConsistencyTest 守护）。")
    print(f"strings={len(strings)} plurals={len(plurals)} -> TW/JA")
    if args.emit_json:
        print("json:", emit_json(os.path.abspath(args.emit_json)))


if __name__ == "__main__":
    main()
