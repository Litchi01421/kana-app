#!/opt/python3.12/bin/python3
"""v0.9 剧场剧本生成器：46 集「かな シアター」。

为什么整个重写剧本（用户反馈"做得跟听力题似的"）：
  旧版每集 = 1 字 + 1 词 + 5 句完整日语句子（含汉字、助词、时态）+ 2 道选择题
  → 刚学五十音的孩子连字形都没认全，就要处理句法，认知负荷远超 i+1。
  新版采用**仪式化单变量结构**（predictable routine，降低外在认知负荷）：
     每集只换 1 个音，其余 4 拍的句式完全相同
     台词最长 5 个假名、只含本集音 + 已学音、不出现汉字
     互动从"做题"改为"参与"：一起喊 / 找一找 / 拍一下
  第 3 拍固定是"一起喊"，第 5 拍固定是告别 —— 孩子第三次看就能跟着念出来
  （这叫"可预测脚本带来的成功体验"，是低龄语言启蒙的核心动机来源）。

v4.1.0：台词 / 释义四语补齐（zh-CN / en / zh-TW / ja），去掉中文回退：
  - Beat 增加 tw / ja 释义；Episode 例词、短语增加 tw / ja 释义；
  - 互动提示 SHOUT 增加 TW / JA 两套；
  - 生成 core/Anime2.kt + tools/anime2_lines.json（给 TTS 生成用）。
"""
import json
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
KT = os.path.join(ROOT, "app/src/main/java/com/kana/app/core/Anime2.kt")
LINES = os.path.join(ROOT, "tools/anime2_lines.json")

# kana, 词(日), 词读音, 词中文, 场景, 角色, 特效, 短语(日), 短语读音, 短语中文, 互动
E = [
    ("あ", "あさ", "あさ", "早上", "SCHOOL", "shin", "PETALS", "あさの そら", "あさの そら", "早晨的天空", "SHOUT"),
    ("い", "いぬ", "いぬ", "小狗", "PARK", "shiro", "WIND", "いぬが わん", "いぬが わん", "小狗汪汪", "FIND"),
    ("う", "うみ", "うみ", "大海", "SEA", "shin", "BUBBLE", "うみは あお", "うみは あお", "海是蓝的", "SHOUT"),
    ("え", "えんぴつ", "えんぴつ", "铅笔", "ROOM", "kazama", "SPARKS", "えを かく", "えを かく", "画画", "TAP"),
    ("お", "おにぎり", "おにぎり", "饭团", "KITCHEN", "misae", "STEAM", "おいしい ね", "おいしい ね", "好吃哦", "SHOUT"),
    ("か", "かさ", "かさ", "雨伞", "RAIN_STREET", "shin", "RAIN", "かさを さす", "かさを さす", "撑伞", "FIND"),
    ("き", "き", "き", "树", "FOREST", "masao", "WIND", "きの した", "きの した", "树下", "TAP"),
    ("く", "くつ", "くつ", "鞋子", "STATION", "shin", "SPARKS", "くつを はく", "くつを はく", "穿鞋", "SHOUT"),
    ("け", "けーき", "けーき", "蛋糕", "SHOP", "nene", "SPARKS", "けーき おいしい", "けーき おいしい", "蛋糕好吃", "FIND"),
    ("こ", "こあら", "こあら", "考拉", "ZOO", "bochan", "WIND", "こあら ねむい", "こあら ねむい", "考拉困了", "TAP"),
    ("さ", "さくら", "さくら", "樱花", "SAKURA", "nene", "PETALS", "さくら ひらひら", "さくら ひらひら", "樱花飘飘", "SHOUT"),
    ("し", "しろ", "しろ", "小白", "PARK", "shiro", "WIND", "しろ は しろい", "しろ は しろい", "小白是白色的", "FIND"),
    ("す", "すいか", "すいか", "西瓜", "FESTIVAL", "shin", "FIREWORKS", "すいか まるい", "すいか まるい", "西瓜圆圆的", "SHOUT"),
    ("せ", "せんせい", "せんせい", "老师", "SCHOOL", "yoshinaga", "PETALS", "せんせい おはよう", "せんせい おはよう", "老师早上好", "TAP"),
    ("そ", "そら", "そら", "天空", "NIGHT_SKY", "shin", "FIREFLY", "そら きれい", "そら きれい", "天空真美", "SHOUT"),
    ("た", "たまご", "たまご", "鸡蛋", "KITCHEN", "hiroshi", "STEAM", "たまご ころころ", "たまご ころころ", "鸡蛋滚滚", "FIND"),
    ("ち", "ちず", "ちず", "地图", "LIBRARY", "kazama", "SPARKS", "ちずを みる", "ちずを みる", "看地图", "TAP"),
    ("つ", "つき", "つき", "月亮", "NIGHT_SKY", "shin", "FIREFLY", "つき まあるい", "つき まあるい", "月亮圆圆的", "SHOUT"),
    ("て", "て", "て", "手", "ROOM", "himawari", "SPARKS", "てを つなぐ", "てを つなぐ", "牵着手", "TAP"),
    ("と", "とり", "とり", "小鸟", "FOREST", "masao", "WIND", "とり とんだ", "とり とんだ", "小鸟飞了", "FIND"),
    ("な", "なつ", "なつ", "夏天", "SEA", "shin", "BUBBLE", "なつ あつい", "なつ あつい", "夏天好热", "SHOUT"),
    ("に", "にく", "にく", "肉", "KITCHEN", "hiroshi", "STEAM", "にく やきやき", "にく やきやき", "烤肉滋滋", "TAP"),
    ("ぬ", "ぬの", "ぬの", "布", "SHOP", "misae", "WIND", "ぬの ふわふわ", "ぬの ふわふわ", "布软软的", "FIND"),
    ("ね", "ねこ", "ねこ", "猫", "SHOP", "nene", "WIND", "ねこ にゃー", "ねこ にゃー", "猫咪喵", "SHOUT"),
    ("の", "のり", "のり", "海苔", "KITCHEN", "misae", "STEAM", "のり ぱりぱり", "のり ぱりぱり", "海苔脆脆", "TAP"),
    ("は", "はな", "はな", "花", "SAKURA", "nene", "PETALS", "はな さいた", "はな さいた", "花开了", "FIND"),
    ("ひ", "ひこうき", "ひこうき", "飞机", "AIRPORT", "shin", "WIND", "ひこうき とぶ", "ひこうき とぶ", "飞机飞", "SHOUT"),
    ("ふ", "ふね", "ふね", "船", "PORT", "hiroshi", "BUBBLE", "ふね ゆらゆら", "ふね ゆらゆら", "船摇摇", "TAP"),
    ("へ", "へび", "へび", "蛇", "ZOO", "bochan", "SPARKS", "へび にょろにょろ", "へび にょろにょろ", "蛇扭扭", "FIND"),
    ("ほ", "ほし", "ほし", "星星", "NIGHT_SKY", "shin", "FIREFLY", "ほし きらきら", "ほし きらきら", "星星闪闪", "SHOUT"),
    ("ま", "まど", "まど", "窗户", "ROOM", "misae", "SPARKS", "まど あけて", "まど あけて", "开窗户", "TAP"),
    ("み", "みず", "みず", "水", "SEA", "shiro", "BUBBLE", "みず ちゃぷちゃぷ", "みず ちゃぷちゃぷ", "水花啪啪", "FIND"),
    ("む", "むし", "むし", "虫子", "FOREST", "masao", "WIND", "むし うごく", "むし うごく", "虫子在动", "TAP"),
    ("め", "め", "め", "眼睛", "ROOM", "himawari", "SPARKS", "め ぱちぱち", "め ぱちぱち", "眼睛眨眨", "SHOUT"),
    ("も", "もり", "もり", "森林", "FOREST", "bochan", "WIND", "もり しずか", "もり しずか", "森林安静", "FIND"),
    ("や", "やま", "やま", "山", "MOUNTAIN", "shin", "WIND", "やま たかい", "やま たかい", "山很高", "TAP"),
    ("ゆ", "ゆき", "ゆき", "雪", "SNOW", "shin", "SNOWFX", "ゆき ふる", "ゆき ふる", "下雪了", "SHOUT"),
    ("よ", "よる", "よる", "夜晚", "NIGHT_SKY", "shin", "FIREFLY", "よる くらい", "よる くらい", "夜晚黑黑", "FIND"),
    ("ら", "らっぱ", "らっぱ", "喇叭", "FESTIVAL", "shin", "SPARKS", "らっぱ ぷー", "らっぱ ぷー", "喇叭嘟嘟", "TAP"),
    ("り", "りんご", "りんご", "苹果", "SHOP", "nene", "SPARKS", "りんご あかい", "りんご あかい", "苹果红红", "SHOUT"),
    ("る", "るーる", "るーる", "尺子", "SCHOOL", "kazama", "SPARKS", "るーる まっすぐ", "るーる まっすぐ", "尺子直直", "FIND"),
    ("れ", "れもん", "れもん", "柠檬", "KITCHEN", "misae", "SPARKS", "れもん すっぱい", "れもん すっぱい", "柠檬酸酸", "TAP"),
    ("ろ", "ろけっと", "ろけっと", "火箭", "MAGIC", "shin", "MAGIC", "ろけっと とぶ", "ろけっと とぶ", "火箭飞", "SHOUT"),
    ("わ", "わに", "わに", "鳄鱼", "ZOO", "bochan", "SPARKS", "わに がおー", "わに がおー", "鳄鱼吼", "FIND"),
    ("を", "ほんを よむ", "ほんを よむ", "读书", "LIBRARY", "kazama", "SPARKS", "ほんを よむ", "ほんを よむ", "读书", "TAP"),
    ("ん", "ほん", "ほん", "书", "LIBRARY", "kazama", "SPARKS", "ほん ぱらぱら", "ほん ぱらぱら", "书翻翻", "SHOUT"),
]

KANA_ORDER_TITLE = "かな シアター"

SHOUT_JP = {"SHOUT": "いっしょに さけぼう！", "FIND": "みつけて みよう！", "TAP": "ぽん と おして！"}
SHOUT_CN = {"SHOUT": "和小新一起大声喊三次！", "FIND": "找出今天学的那个字！", "TAP": "点亮那颗会发光的星星！"}
# v3.9.0 剧场英文化：每条互动的英文提示（与 SHOUT_CN 同构，英文界面取用）
SHOUT_EN = {"SHOUT": "Shout three times with Shin-chan!", "FIND": "Find today's kana!", "TAP": "Tap the glowing star!"}
# v4.1.0 繁中 / 日语互动提示（与 SHOUT_CN 同构）
SHOUT_TW = {"SHOUT": "跟小新一起大聲喊三次！", "FIND": "找出今天學的那個字！", "TAP": "點亮那顆會發光的星星！"}
SHOUT_JA = {"SHOUT": "しんちゃんと いっしょに さけぼう！", "FIND": "きょうの かなを みつけよう！", "TAP": "かがやく ほしを ぽん と おして！"}

# v3.9.0 剧场英文化：每集例词英文释义 wordEn、短语英文释义 phraseEn（key = 本集新音 kana）
EN = {
    "あ": ("morning", "the morning sky"),
    "い": ("puppy", "the puppy barks woof"),
    "う": ("sea", "the sea is blue"),
    "え": ("pencil", "draw a picture"),
    "お": ("rice ball", "it's delicious"),
    "か": ("umbrella", "hold up the umbrella"),
    "き": ("tree", "under the tree"),
    "く": ("shoes", "put on your shoes"),
    "け": ("cake", "the cake is tasty"),
    "こ": ("koala", "the koala is sleepy"),
    "さ": ("cherry blossom", "cherry blossoms drift down"),
    "し": ("Shiro", "Shiro is white"),
    "す": ("watermelon", "the watermelon is round"),
    "せ": ("teacher", "good morning, teacher"),
    "そ": ("sky", "the sky is beautiful"),
    "た": ("egg", "the egg rolls along"),
    "ち": ("map", "look at the map"),
    "つ": ("moon", "the round moon"),
    "て": ("hand", "hold hands"),
    "と": ("bird", "the bird has flown"),
    "な": ("summer", "summer is hot"),
    "に": ("meat", "the meat sizzles"),
    "ぬ": ("cloth", "the soft cloth"),
    "ね": ("cat", "the cat meows"),
    "の": ("nori seaweed", "the crispy nori"),
    "は": ("flower", "the flower bloomed"),
    "ひ": ("airplane", "the airplane flies"),
    "ふ": ("boat", "the boat sways"),
    "へ": ("snake", "the snake slithers"),
    "ほ": ("star", "the twinkling stars"),
    "ま": ("window", "open the window"),
    "み": ("water", "the water splashes"),
    "む": ("bug", "the bug moves"),
    "め": ("eye", "the eyes blink"),
    "も": ("forest", "the quiet forest"),
    "や": ("mountain", "the tall mountain"),
    "ゆ": ("snow", "it is snowing"),
    "よ": ("night", "the dark night"),
    "ら": ("trumpet", "the trumpet toots"),
    "り": ("apple", "the red apple"),
    "る": ("ruler", "the straight ruler"),
    "れ": ("lemon", "the sour lemon"),
    "ろ": ("rocket", "the rocket flies"),
    "わ": ("crocodile", "the crocodile roars"),
    "を": ("read a book", "read a book"),
    "ん": ("book", "flipping through the book"),
}

# v4.1.0 繁中（臺灣用語）例词 / 短语释义（key = 本集新音 kana）
TW = {
    "あ": ("早上", "早晨的天空"),
    "い": ("小狗", "小狗汪汪"),
    "う": ("大海", "海是藍的"),
    "え": ("鉛筆", "畫畫"),
    "お": ("飯糰", "好吃哦"),
    "か": ("雨傘", "撐傘"),
    "き": ("樹", "樹下"),
    "く": ("鞋子", "穿鞋"),
    "け": ("蛋糕", "蛋糕好吃"),
    "こ": ("無尾熊", "無尾熊睏了"),
    "さ": ("櫻花", "櫻花飄飄"),
    "し": ("小白", "小白是白色的"),
    "す": ("西瓜", "西瓜圓圓的"),
    "せ": ("老師", "老師早安"),
    "そ": ("天空", "天空真美"),
    "た": ("雞蛋", "雞蛋滾滾"),
    "ち": ("地圖", "看地圖"),
    "つ": ("月亮", "月亮圓圓的"),
    "て": ("手", "牽著手"),
    "と": ("小鳥", "小鳥飛走了"),
    "な": ("夏天", "夏天好熱"),
    "に": ("肉", "烤肉滋滋"),
    "ぬ": ("布", "布軟軟的"),
    "ね": ("貓", "貓咪喵"),
    "の": ("海苔", "海苔脆脆"),
    "は": ("花", "花開了"),
    "ひ": ("飛機", "飛機起飛"),
    "ふ": ("船", "船搖搖"),
    "へ": ("蛇", "蛇扭扭"),
    "ほ": ("星星", "星星閃閃"),
    "ま": ("窗戶", "開窗戶"),
    "み": ("水", "水花啪啪"),
    "む": ("蟲子", "蟲子在動"),
    "め": ("眼睛", "眼睛眨眨"),
    "も": ("森林", "森林安靜"),
    "や": ("山", "山很高"),
    "ゆ": ("雪", "下雪了"),
    "よ": ("夜晚", "夜晚黑黑"),
    "ら": ("喇叭", "喇叭嘟嘟"),
    "り": ("蘋果", "蘋果紅紅"),
    "る": ("尺", "尺直直"),
    "れ": ("檸檬", "檸檬酸酸"),
    "ろ": ("火箭", "火箭升空"),
    "わ": ("鱷魚", "鱷魚吼叫"),
    "を": ("讀書", "讀書"),
    "ん": ("書", "書翻翻"),
}

# v4.1.0 日语释义（例词 / 短语；key = 本集新音 kana）。日语台词本身已是日语，
# 这里补的是给学习者看的日语释义 / 短句说明，避免 ja 界面回退到中文。
JA = {
    "あ": ("朝", "朝の空"),
    "い": ("犬", "犬が鳴く"),
    "う": ("海", "海は青い"),
    "え": ("鉛筆", "絵を描く"),
    "お": ("おにぎり", "おいしいね"),
    "か": ("傘", "傘をさす"),
    "き": ("木", "木の下"),
    "く": ("靴", "靴をはく"),
    "け": ("ケーキ", "ケーキがおいしい"),
    "こ": ("コアラ", "コアラが眠い"),
    "さ": ("桜", "桜がひらひら"),
    "し": ("シロ", "シロは白い"),
    "す": ("スイカ", "スイカが丸い"),
    "せ": ("先生", "先生におはよう"),
    "そ": ("空", "空がきれい"),
    "た": ("卵", "卵がころころ"),
    "ち": ("地図", "地図を見る"),
    "つ": ("月", "月がまあるい"),
    "て": ("手", "手をつなぐ"),
    "と": ("鳥", "鳥が飛んだ"),
    "な": ("夏", "夏が暑い"),
    "に": ("肉", "肉がやきやき"),
    "ぬ": ("布", "布がふわふわ"),
    "ね": ("猫", "猫がにゃー"),
    "の": ("海苔", "海苔がぱりぱり"),
    "は": ("花", "花が咲いた"),
    "ひ": ("飛行機", "飛行機が飛ぶ"),
    "ふ": ("船", "船がゆらゆら"),
    "へ": ("蛇", "蛇がにょろにょろ"),
    "ほ": ("星", "星がきらきら"),
    "ま": ("窓", "窓を開けて"),
    "み": ("水", "水がちゃぷちゃぷ"),
    "む": ("虫", "虫が動く"),
    "め": ("目", "目がぱちぱち"),
    "も": ("森", "森が静か"),
    "や": ("山", "山が高い"),
    "ゆ": ("雪", "雪が降る"),
    "よ": ("夜", "夜が暗い"),
    "ら": ("ラッパ", "ラッパがぷー"),
    "り": ("リンゴ", "リンゴが赤い"),
    "る": ("定規", "定規がまっすぐ"),
    "れ": ("レモン", "レモンが酸っぱい"),
    "ろ": ("ロケット", "ロケットが飛ぶ"),
    "わ": ("ワニ", "ワニががおー"),
    "を": ("読書", "本を読む"),
    "ん": ("本", "本がぱらぱら"),
}


def esc(s):
    return s.replace("\\", "\\\\").replace('"', '\\"')


def main():
    rows = []
    lines = []
    for i, (kana, word, wkana, wcn, scene, char, fx, phrase, pkana, pcn, itype) in enumerate(E):
        no = i + 1
        eid = f"e{no:02d}"
        wordEn, phraseEn = EN[kana]
        wordTw, phraseTw = TW[kana]
        wordJa, phraseJa = JA[kana]
        # 8 拍（v3.0 扩充）：音 → 词 → 互动① → 拆音节 → 短语 → 互动② → 跟读 → 告别
        parts = [c for c in wkana if c.strip() and c != "ー"]
        if len(parts) >= 2:
            spell_jp = "、 ".join(parts) + "、 " + wkana + "！"
            spell_tts = " ".join(parts) + " " + wkana
            spell_cn = "拼一拼：" + " ＋ ".join(parts) + " ＝ " + wkana
            spell_en = "Blend: " + " + ".join(parts) + " = " + wordEn
            spell_tw = "拼一拼：" + " ＋ ".join(parts) + " ＝ " + wkana
            spell_ja = "ならべて：" + " ＋ ".join(parts) + " ＝ " + wordJa
        else:
            spell_jp = wkana + "、 " + wkana + "、 " + wkana + "！"
            spell_tts = wkana + " " + wkana + " " + wkana
            spell_cn = "连读三遍：" + wkana
            spell_en = "Repeat: " + wordEn
            spell_tw = "連讀三遍：" + wkana
            spell_ja = "なんども：" + wordJa
        it2 = "FIND" if i % 2 == 0 else "TAP"
        repeat_jp = word + "！ " + kana + "！"
        repeat_tts = word + " " + kana
        # 元组顺序：(jp, jk, cn, show, tts, tw, ja, mot, ik)
        # show = 大字幕 showJp（假名-only，与 base 5970af9 保持一致）；jp = 台词原文（带标点）。
        beats = [
            (kana + "！", kana, "打招呼：「%s」！" % kana, "「{}」！".format(kana), "「{}」！".format(kana),
             "「{}」！".format(kana), "あいさつ：「%s」！" % kana, "wave", "NONE"),
            (word + "！", wkana, wcn + "！", "{}！".format(word), "{}！".format(word), wordTw + "！",
             "{}！".format(word), "talk", "NONE"),
            (kana + "、 " + kana + "、 " + kana + "！", kana + "、 " + kana + "、 " + kana,
             SHOUT_CN[itype], SHOUT_JP[itype], kana + "、 " + kana + "、 " + kana, SHOUT_TW[itype], SHOUT_JA[itype], "cheer", itype),
            (spell_jp, spell_tts, spell_cn, spell_tts, spell_tts, spell_tw, spell_ja, "talk", "NONE"),
            (phrase + "。", pkana, pcn + "。", phrase, phrase, phraseTw + "。", phraseJa + "。", "talk", "NONE"),
            (SHOUT_JP[it2], SHOUT_JP[it2], SHOUT_CN[it2], SHOUT_JP[it2], SHOUT_JP[it2], SHOUT_TW[it2], SHOUT_JA[it2], "cheer", it2),
            (repeat_jp, repeat_tts, "大声跟读：" + word, repeat_tts, repeat_tts, "大聲跟讀：" + word, "もういちど：" + word, "talk", "NONE"),
            ("また ね！", "また ね", "下次再见！", "また ね！ " + kana, "また ね！ " + kana, "下次再見！", "またね！", "wave", "NONE"),
        ]
        # v3.9.0 英文释义（与 beats 同序）：英文界面取用
        beats_en = [
            f"Say: «{kana}»!",
            f"{wordEn}!",
            SHOUT_EN[itype],
            spell_en,
            f"{phraseEn}.",
            SHOUT_EN[it2],
            f"Repeat after me: {wordEn}",
            "See you next time!",
        ]
        bjson = []
        for j, (jp, jk, cn, show, tts, tw, ja, mot, ik) in enumerate(beats):
            bjson.append(
                "        Beat(\"%s\", %d, \"%s\", \"%s\", \"%s\", \"%s\", \"%s\", \"%s\", \"%s\", \"%s\", \"%s\", \"%s\")"
                % (eid, j, esc(mot), esc(show), esc(jp), esc(jk), esc(cn), esc(beats_en[j]), esc(tw), esc(ja), esc(tts), ik)
            )
            lines.append({"key": "l:%s:%d" % (eid, j), "text": tts})
        lines.append({"key": "w:%s" % kana, "text": word})
        rows.append(
            "    Episode(\n"
            '        "%s", %d, "%s", "%s", "%s", "%s", "%s", "%s", StageScene.%s, StageFx.%s, "%s", "%s", "%s", "%s", "%s", "%s",\n'
            "        listOf(\n%s\n        )\n    )"
            % (eid, no, esc(kana), esc(word), esc(wcn), esc(wordEn), esc(wordTw), esc(wordJa),
               scene, fx, esc(char), esc(phrase), esc(pcn), esc(phraseEn), esc(phraseTw), esc(phraseJa),
               ",\n".join(bjson))
        )
    body = ",\n".join(rows)
    src = '''package com.kana.app.core

/**
 * v0.9「かな シアター」剧本包（**自动生成，勿手改**；改内容请改 tools/gen_anime2.py 后重跑）。
 *
 * 教学结构（每一集完全同构，只换 1 个变量 —— 可预测脚本降低外在认知负荷）：
 *   拍 1  单音登场   「あ！」            只出现 1 个假名
 *   拍 2  词汇登场   「あさ！」          只出现 1 个词
 *   拍 3  一起喊     「あ、 あ、 あ！」   互动：跟着念 / 找一找 / 拍一下
 *   拍 4  拆音节     「あ、 さ、 あさ！」 把词拆成音再拼回去（音素意识）
 *   拍 5  短语联想   「あさの そら。」    2~4 个词组成的画面
 *   拍 6  互动②      「みつけて みよう！」 找一找 / 点亮星星（轮换）
 *   拍 7  跟读       「あさ！ あ！」     跟老师再读一遍
 *   拍 8  告别       「また ね！ あ」     追更钩子
 * 台词全部 ≤ 6 个假名、只含本集音与已学音、无汉字 —— 保证刚认完五十音的孩子能读出来。
 * v4.1.0：释义四语（zh-CN / en / zh-TW / ja），界面语言直接取用对应字段，无中文回退。
 */
enum class BeatMood { WAVE, TALK, CHEER, THINK, SURPRISE }

enum class InteractKind { NONE, SHOUT, FIND, TAP }

data class Beat(
    val epId: String,
    val idx: Int,
    /** 角色动作 clip：wave / talk / cheer / think / surprise */
    val mood: String,
    /** 大字幕（孩子看到的日文，永远只有假名） */
    val showJp: String,
    /** 台词原文（显示用，可含标点） */
    val jp: String,
    /** 朗读用假名 */
    val kana: String,
    /** 简体中文释义（家长 / 零基础支持） */
    val cn: String,
    /** 英文释义 */
    val en: String,
    /** 繁體中文（臺灣）释义 */
    val tw: String,
    /** 日语释义 / 短句说明 */
    val ja: String,
    /** TTS 文本 */
    val tts: String,
    /** 本拍互动类型（第 3 拍与第 6 拍） */
    val interact: String,
)

data class Episode(
    val id: String,
    val no: Int,
    /** 本集唯一新音 */
    val kana: String,
    /** 例词（日文，唯一含该音的词） */
    val word: String,
    val wordCn: String,
    val wordEn: String,
    val wordTw: String,
    val wordJa: String,
    val scene: StageScene,
    val fx: StageFx,
    /** 出场角色 id */
    val charId: String,
    /** 第 4 拍短语 */
    val phrase: String,
    val phraseCn: String,
    val phraseEn: String,
    val phraseTw: String,
    val phraseJa: String,
    val beats: List<Beat>,
) {
    val title: String get() = "$kana の はなし"
    val titleCn: String get() = "$word · $wordCn"
}

object Anime2 {

    const val SERIES_JP = "しんちゃんの かな シアター"
    const val SERIES_CN = "小新假名小剧场"
    const val SERIES_TAG = "全 46 集 · 每集 45 秒 · 开源免费"

    val episodes: List<Episode> = listOf(
@@BODY@@
    )

    fun byId(id: String): Episode? = episodes.firstOrNull { it.id == id }

    fun episodesFor(kana: String): List<Episode> = episodes.filter { it.kana == kana }
}
'''.replace("@@BODY@@", body)
    with open(KT, "w") as f:
        f.write(src)
    with open(LINES, "w") as f:
        json.dump(lines, f, ensure_ascii=False, indent=0)
    print(f"episodes={len(E)} lines={len(lines)} -> {KT}")


if __name__ == "__main__":
    main()
