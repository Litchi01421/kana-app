# -*- coding: utf-8 -*-
"""由 tools/anime_src.py 生成 app/src/main/java/com/kana/app/core/Anime.kt（v0.7 番剧内容包）。"""
import os, random, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from anime_src import E

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Anime.kt")

KANA = {}
def add(a, b): KANA[a] = b
for k, v in [
 ("あ","a"),("い","i"),("う","u"),("え","e"),("お","o"),
 ("か","ka"),("き","ki"),("く","ku"),("け","ke"),("こ","ko"),
 ("さ","sa"),("し","shi"),("す","su"),("せ","se"),("そ","so"),
 ("た","ta"),("ち","chi"),("つ","tsu"),("て","te"),("と","to"),
 ("な","na"),("に","ni"),("ぬ","nu"),("ね","ne"),("の","no"),
 ("は","ha"),("ひ","hi"),("ふ","fu"),("へ","he"),("ほ","ho"),
 ("ま","ma"),("み","mi"),("む","mu"),("め","me"),("も","mo"),
 ("や","ya"),("ゆ","yu"),("よ","yo"),
 ("ら","ra"),("り","ri"),("る","ru"),("れ","re"),("ろ","ro"),
 ("わ","wa"),("を","o"),("ん","n"),
 ("が","ga"),("ぎ","gi"),("ぐ","gu"),("げ","ge"),("ご","go"),
 ("ざ","za"),("じ","ji"),("ず","zu"),("ぜ","ze"),("ぞ","zo"),
 ("だ","da"),("ぢ","ji"),("づ","zu"),("で","de"),("ど","do"),
 ("ば","ba"),("び","bi"),("ぶ","bu"),("べ","be"),("ぼ","bo"),
 ("ぱ","pa"),("ぴ","pi"),("ぷ","pu"),("ぺ","pe"),("ぽ","po"),
 ("ぁ","a"),("ぃ","i"),("ぅ","u"),("ぇ","e"),("ぉ","o"),
 ("ゃ","ya"),("ゅ","yu"),("ょ","yo"),("っ",""),
]:
    add(k, v)
for k, v in [("ー","-")]:
    add(k, v)

COMB = {"きゃ":"kya","きゅ":"kyu","きょ":"kyo","しゃ":"sha","しゅ":"shu","しょ":"sho",
        "ちゃ":"cha","ちゅ":"chu","ちょ":"cho","にゃ":"nya","にゅ":"nyu","にょ":"nyo",
        "ひゃ":"hya","ひゅ":"hyu","ひょ":"hyo","みゃ":"mya","みゅ":"myu","みょ":"myo",
        "りゃ":"rya","りゅ":"ryu","りょ":"ryo","じゃ":"ja","じゅ":"ju","じょ":"jo",
        "ぎゃ":"gya","ぎゅ":"gyu","ぎょ":"gyo","びゃ":"bya","びゅ":"byu","びょ":"byo",
        "ぴゃ":"pya","ぴゅ":"pyu","ぴょ":"pyo"}
PUNCT = {"。":".", "、":",", "！":"!", "？":"?", "「":'"', "」":'"', "　":" ", "・":" ", "…":"..."}

def KATAKANA_TO_HIRA(c):
    """片假名 → 平假名（U+30A1..U+30F6 减 0x60），用于读音转换里混进的片假名词（如 コップ）"""
    o = ord(c)
    if 0x30A1 <= o <= 0x30F6:
        return chr(o - 0x60)
    return c

def _raw(s):
    out = []
    i = 0
    while i < len(s):
        c = s[i]
        if c in ("っ", "ッ"):
            nxt = ""
            two = "".join(KATAKANA_TO_HIRA(x) for x in s[i+1:i+3])
            if two in COMB:
                nxt = COMB[two]
            elif i + 1 < len(s):
                nxt = KANA.get(KATAKANA_TO_HIRA(s[i+1]), "") or ""
            out.append(nxt[:1] if nxt else "")
            i += 1
            continue
        two = s[i:i+2]
        if two in COMB:
            out.append(COMB[two]); i += 2; continue
        if c in ("ー", "－"):
            v = out[-1] if out else ""
            vowels = "aeiou"
            last = v[-1] if v else ""
            if last in vowels:
                out.append(last)
            i += 1
            continue
        if c in PUNCT:
            out.append(PUNCT[c]); i += 1; continue
        k = KATAKANA_TO_HIRA(c)
        v = KANA.get(k)
        if v is None:
            out.append(c); i += 1; continue
        out.append(v); i += 1
    return "".join(out)

def romaji(s):
    r = _raw(s)
    while "  " in r:
        r = r.replace("  ", " ")
    r = r.replace(" ,", ",").replace(" .", ".").replace(" !", "!").replace(" ?", "?")
    r = r.replace("...", "…")
    r = r.replace(",", ", ").replace("!", "! ").replace("?", "? ")
    # 句点：只在句子中间补空格，句末不补
    r = r.replace(".", ". ")
    r = r.replace('"', " ")
    while "  " in r:
        r = r.replace("  ", " ")
    r = r.strip()
    if r:
        r = r[0].upper() + r[1:]
    return r

def q(s):
    return '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'

# 次回预告里的汉字 → 假名（儿童向大字正文不用汉字；这些词在 46 条预告里出现过）
PREVIEW_KANA = {
    "豆まき": "まめまき",
    "下校": "げこう",
    "上の": "うえの",
    "木の下": "きのした",
    "見える": "みえる",
    "校門": "こうもん",
    "山": "やま",
    "音": "おと",
    "夜": "よる",
}

OTHER_KANA = [e["kana"] for e in E]
OTHER_WORD = [(e["kana"], None, e["word"]) for e in E]
# 例词读音：从 Vocab.kt 抽取 lead -> kana
import re
v = open(os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Vocab.kt"), encoding="utf-8").read()
rows = dict((m[0], m[1]) for m in re.findall(r'w\("([^"]*)",\s*"([^"]*)"', v))

parts = []
parts.append('''package com.kana.app.core

/**
 * 「しんちゃんの かな だいぼうけん」（小新假名大冒险）番剧内容包（v0.8 · 商业版）。
 *
 * 设计依据（把「学假名」做成「看番」）：
 * - **番剧骨架**：季 / 集 / OP / 分镜 / 固定角色 / 连续剧情 / 次回预告 / 字幕条 —— 这是日本 TV アニメ
 *   让观众「想一直看下去」的结构，而不是 12 张卡片堆在一起；
 * - **叙事张力（narrative tension）**：每集 5 拍走「开场 → 发现 → 互动 → 转折 → 收尾」，第 3 拍必给
 *   一道互动题把观众拉进来，第 5 拍留悬念指向下一集（cliffhanger → 追更动机）；
 * - **可理解输入（i+1，Krashen）**：每集只教 1 个假名 + 1 个例词，5 句台词只围绕这一个词展开；
 * - **情景记忆（episodic memory，Tulving）**：字被钉在有画面、有情绪的剧情里，回忆时靠场景线索反查字形；
 * - **版权**：台词、分集剧情为**本项目原创**
 *   （只使用「校园清晨 / 雨天共伞 / 夏日祭 / 魔法变身」这类日常母题），不复刻任何具体番剧的台词或情节。
 *
 * 结构约定：一集 = 1 个字 + 1 个例词 + 5 拍台词 + 2 道互动题 + 1 句次回预告。
 */
enum class StageScene {
    SCHOOL, RAIN_STREET, SAKURA, KITCHEN, FESTIVAL, NIGHT_SKY, MAGIC, MOUNTAIN,
    RAMEN, ZOO, LIBRARY, PARK, SEA, STATION, ONSEN, ROOM, SNOW, FOREST, AIRPORT,
    PORT, SHOP, SHRINE,
}

enum class StageFx { PETALS, RAIN, FIREWORKS, MAGIC, STEAM, SPARKS, WIND, BUBBLE, FIREFLY, SNOWFX }

/** 番剧固定角色（10 人，跨集连续出场） */
data class AnimeChar(
    val id: String,
    /** 日文名（含读音） */
    val name: String,
    /** 假名读音，给 TTS 与字幕用 */
    val kana: String,
    /** 中文定位，给家长看 */
    val roleCn: String,
    /** 主题色（0xFFxxxxxx） */
    val color: Long,
)

data class TheaterLine(
    /** 带汉字的规范台词 */
    val jp: String,
    /** 朗读用假名（TTS 用这个，避免汉字误读） */
    val kana: String,
    val romaji: String,
    val cn: String,
)

/** 互动题：听音选字 / 剧中选词 */
data class TheaterQuiz(
    /** 「いまの 音は、どの 字？」 */
    val prompt: String,
    val promptCn: String,
    val options: List<String>,
    /** 正确项下标 */
    val answer: Int,
    val hint: String,
    val hintCn: String,
)

data class TheaterEpisode(
    val id: String,
    val no: Int,
    val title: String,
    val titleCn: String,
    val trope: String,
    /** 这一集教的假名 */
    val kana: String,
    /** 这一集的例词（VocabWord.id，即 lead 字） */
    val wordId: String,
    val scene: StageScene,
    val fx: StageFx,
    /** 5 拍台词 */
    val lines: List<TheaterLine>,
    /** 5 拍的小新表情：happy / think / cheer / surprise / shy */
    val moods: List<String>,
    val quiz: List<TheaterQuiz>,
    /** 「次回、○○」 */
    val preview: String,
    val previewCn: String,
) {
    /** 分镜：第 1 拍大远景、第 2 拍道具特写、第 3 拍角色特写（互动）、第 4 拍动作、第 5 拍收束 */
    val shots: List<String> get() = listOf("WIDE", "INSERT", "CLOSE", "ACTION", "CLOSE_OUT")
}

object Theater {

    /** 系列信息（OP 用） */
    const val SERIES_JP = "しんちゃんの かな だいぼうけん"
    const val SERIES_SHORT = "かな だいぼうけん"
    const val SERIES_CN = "小新假名大冒险"
    const val SEASON_JP = "第1季 · あいうえお から ん まで"
    const val SERIES_TAG = "全 46 話 · 1 話 40 秒 · 每集 1 字 + 1 词 + 2 道互动"

    /** 试看集数：第 1–8 话免费，第 9 话起需「小新会员」解锁（v0.8 付费墙） */
    const val FREE_EPISODES = 8

    val characters: List<AnimeChar> = listOf(
        AnimeChar("shin", "しんちゃん", "しんちゃん", "小新 · 主角", 0xFFE8483F),
        AnimeChar("shiro", "しろ", "しろ", "小白 · 伙伴", 0xFF6FA3CC),
        AnimeChar("kazama", "かずま", "かずま", "风间 · 同学", 0xFF3F7FC4),
        AnimeChar("nene", "ねね", "ねね", "妮妮 · 同学", 0xFFE9709F),
        AnimeChar("masao", "まさお", "まさお", "正男 · 同学", 0xFF3F9A63),
        AnimeChar("bochan", "ぼーちゃん", "ぼーちゃん", "阿呆 · 同学", 0xFFCC8A2E),
        AnimeChar("misae", "みさえ", "みさえ", "美冴 · 妈妈", 0xFFD9734E),
        AnimeChar("hiroshi", "ひろし", "ひろし", "广志 · 爸爸", 0xFF3F5F86),
        AnimeChar("himawari", "ひまわり", "ひまわり", "小葵 · 妹妹", 0xFFD99A2B),
        AnimeChar("yoshinaga", "よしなが先生", "よしながせんせい", "吉永老师", 0xFFB06CA8),
    )

    private fun line(jp: String, kana: String, romaji: String, cn: String) = TheaterLine(jp, kana, romaji, cn)

    private fun quiz(prompt: String, promptCn: String, options: List<String>, answer: Int,
                     hint: String, hintCn: String) = TheaterQuiz(prompt, promptCn, options, answer, hint, hintCn)

    val episodes: List<TheaterEpisode> = listOf(
''')

rnd = random.Random(20261222)
for idx, e in enumerate(E):
    no = idx + 1
    eid = "e%02d" % no
    kana = e["kana"]
    word = e["word"]
    # q1 options: correct + 3 others
    pool = [k for k in OTHER_KANA if k != kana]
    q1opts = [kana] + rnd.sample(pool, 3)
    rnd.shuffle(q1opts)
    a1 = q1opts.index(kana)
    # q2 options: correct word reading + 2 other words' readings
    wpool = [rows[w] for w in OTHER_KANA if w != word and w in rows and rows[w] != rows[word]]
    wpool = list(dict.fromkeys(wpool))
    cand = rnd.sample(wpool, 3)
    q2opts = [rows[word]] + cand
    rnd.shuffle(q2opts)
    a2 = q2opts.index(rows[word])

    parts.append("        TheaterEpisode(\n")
    parts.append("            %s, %d, %s, %s, %s,\n" % (q(eid), no, q(e["title"]), q(e["titlecn"]), q(e["trope"])))
    parts.append("            %s, %s, StageScene.%s, StageFx.%s,\n" % (q(kana), q(word), e["scene"], e["fx"]))
    parts.append("            listOf(\n")
    for (jp, kn, cn) in e["lines"]:
        parts.append("                line(%s, %s, %s, %s),\n" % (q(jp), q(kn), q(romaji(kn)), q(cn)))
    parts.append("            ),\n")
    parts.append("            listOf(%s),\n" % ", ".join(q(m) for m in e["moods"]))
    parts.append("            listOf(\n")
    parts.append("                quiz(%s, %s, listOf(%s), %d, %s, %s),\n" % (
        q("いまの 音は、どの 字？"), q("刚才读的是哪个字？"),
        ", ".join(q(o) for o in q1opts), a1, q("もう 一度 聞いて、字を さがそう。"), q("再听一次，找找这个字。")))
    parts.append("                quiz(%s, %s, listOf(%s), %d, %s, %s),\n" % (
        q("この 話の ことばは どれ？"), q("这一话学会的词是哪个？"),
        ", ".join(q(o) for o in q2opts), a2, q("台詞の 中を 思い出そう。"), q("回想一下台词里的那个词。")))
    parts.append("            ),\n")
    prev = e["preview"]
    for pre in ("次回、", "次回, ", "次回 "):
        if prev.startswith(pre):
            prev = prev[len(pre):]
    # 预告是给孩子直接读的大字，正文一律转成假名（片头标题仍保留「次回予告」标签里的汉字）
    for k, v in PREVIEW_KANA.items():
        prev = prev.replace(k, v)
    parts.append("            %s, %s,\n" % (q(prev), q("接着看下一集，看看会发生什么。")))
    parts.append("        ),\n")

parts.append('''    )

    val count: Int get() = episodes.size

    fun byId(id: String): TheaterEpisode? = episodes.firstOrNull { it.id == id }

    /** 这个字有没有专属剧集（学习流程里给「去看这一集」的入口） */
    fun forKana(ch: String): TheaterEpisode? = episodes.firstOrNull { it.kana == ch }

    fun byNo(no: Int): TheaterEpisode? = episodes.firstOrNull { it.no == no }

    /** 例词 */
    fun wordOf(ep: TheaterEpisode): VocabWord? = Vocab.byId(ep.wordId)

    /**
     * 台词里是否真的出现了这一集的例词 —— 这是「串联」成立的前提，
     * 单测逐集断言，防止以后改台词把链条改断。
     */
    fun chainOk(ep: TheaterEpisode): Boolean {
        val word = wordOf(ep) ?: return false
        if (!word.kana.contains(ep.kana) && !word.lead.contains(ep.kana)) return false
        // 台词里出现例词就算链条成立：先把空白与标点去掉，避免「みずを のむ」这类带空格写法判失败
        return plain(ep.lines.first().kana).contains(plain(word.kana))
    }

    /** 去掉空白与标点，只留假名/拉丁字符，用于「台词里是否真的出现了这个词」的判定 */
    fun plain(s: String): String = s.filter { it.isLetterOrDigit() }

    /** 音频 key：例词 */
    fun wordKey(word: VocabWord): String = "w:${word.id}"

    /** 音频 key：第 i 拍台词 */
    fun lineKey(ep: TheaterEpisode, i: Int): String = "l:${ep.id}:$i"
}
''')

os.makedirs(os.path.dirname(OUT), exist_ok=True)
open(OUT, "w", encoding="utf-8").write("".join(parts))
print("episodes", len(E), "->", OUT)
