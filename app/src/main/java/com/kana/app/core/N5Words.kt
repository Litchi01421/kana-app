package com.kana.app.core

/**
 * N5 单词内容阶梯第一批（v3.7.0）。
 *
 * 全部离线内置：每条含书写形、假名读音、罗马音、中文/英文释义、类别与可选例句。
 * 内容面向儿童与零基础入门，选取 N5 级别常用词；假名与汉字对应、词义均为常用义项。
 *
 * 持久化不新建表：单词进度复用现有 `card_state` / `review_log`，cardId 前缀 `w:<wordId>:RECOG`，
 * 随现有备份序列化路径导出/导入（DB_VERSION=1 不变）。
 */
enum class WordCategory {
    FAMILY,
    FOOD,
    DRINK,
    TIME,
    ANIMAL,
    NATURE,
    PLACE,
    BODY,
    OBJECT,
    VERB,
    ADJECTIVE;

    /** 稳定顺序，供筛选 chips 与测试枚举使用 */
    companion object {
        val ordered: List<WordCategory> = entries
    }
}

data class N5Word(
    val id: String,
    val write: String,
    val kana: String,
    val romaji: String,
    val cn: String,
    val en: String,
    val category: WordCategory,
    val exKana: String? = null,
    val exCn: String? = null,
)

object N5Words {

    /** 单词卡 cardId 前缀：`w:<wordId>:RECOG` */
    const val PREFIX = "w:"

    /** 本批 N5 单词（80 个），id 与顺序稳定，可被测试与备份依赖。 */
    val all: List<N5Word> = listOf(
        // 家庭 / 人物
        N5Word("w01", "家族", "かぞく", "kazoku", "家族", "family", WordCategory.FAMILY, "かぞくです", "这是我的家人"),
        N5Word("w02", "父", "ちち", "chichi", "父亲", "father", WordCategory.FAMILY),
        N5Word("w03", "母", "はは", "haha", "母亲", "mother", WordCategory.FAMILY),
        N5Word("w04", "兄", "あに", "ani", "哥哥", "older brother", WordCategory.FAMILY),
        N5Word("w05", "姉", "あね", "ane", "姐姐", "older sister", WordCategory.FAMILY),
        N5Word("w06", "弟", "おとうと", "otouto", "弟弟", "younger brother", WordCategory.FAMILY),
        N5Word("w07", "妹", "いもうと", "imouto", "妹妹", "younger sister", WordCategory.FAMILY),
        N5Word("w08", "友達", "ともだち", "tomodachi", "朋友", "friend", WordCategory.FAMILY, "ともだちとあそぶ", "和朋友一起玩"),
        N5Word("w09", "先生", "せんせい", "sensei", "老师", "teacher", WordCategory.FAMILY),
        N5Word("w10", "子供", "こども", "kodomo", "孩子", "child", WordCategory.FAMILY),

        // 食物
        N5Word("w11", "ご飯", "ごはん", "gohan", "米饭", "rice", WordCategory.FOOD, "ごはんをたべる", "吃米饭"),
        N5Word("w12", "パン", "ぱん", "pan", "面包", "bread", WordCategory.FOOD),
        N5Word("w13", "りんご", "りんご", "ringo", "苹果", "apple", WordCategory.FOOD),
        N5Word("w14", "魚", "さかな", "sakana", "鱼", "fish", WordCategory.FOOD),
        N5Word("w15", "肉", "にく", "niku", "肉", "meat", WordCategory.FOOD),
        N5Word("w16", "卵", "たまご", "tamago", "鸡蛋", "egg", WordCategory.FOOD),
        N5Word("w17", "野菜", "やさい", "yasai", "蔬菜", "vegetable", WordCategory.FOOD),
        N5Word("w18", "果物", "くだもの", "kudamono", "水果", "fruit", WordCategory.FOOD),

        // 饮品
        N5Word("w19", "水", "みず", "mizu", "水", "water", WordCategory.DRINK, "みずをのむ", "喝水"),
        N5Word("w20", "お茶", "おちゃ", "ocha", "茶", "tea", WordCategory.DRINK),
        N5Word("w21", "牛乳", "ぎゅうにゅう", "gyuunyuu", "牛奶", "milk", WordCategory.DRINK),

        // 时间
        N5Word("w22", "今日", "きょう", "kyou", "今天", "today", WordCategory.TIME),
        N5Word("w23", "明日", "あした", "ashita", "明天", "tomorrow", WordCategory.TIME),
        N5Word("w24", "昨日", "きのう", "kinou", "昨天", "yesterday", WordCategory.TIME),
        N5Word("w25", "朝", "あさ", "asa", "早晨", "morning", WordCategory.TIME),
        N5Word("w26", "昼", "ひる", "hiru", "中午", "noon", WordCategory.TIME),
        N5Word("w27", "夜", "よる", "yoru", "晚上", "night", WordCategory.TIME),
        N5Word("w28", "今", "いま", "ima", "现在", "now", WordCategory.TIME),
        N5Word("w29", "月", "つき", "tsuki", "月", "month", WordCategory.TIME),
        N5Word("w30", "週", "しゅう", "shuu", "星期", "week", WordCategory.TIME),
        N5Word("w31", "年", "とし", "toshi", "年", "year", WordCategory.TIME),

        // 动物
        N5Word("w32", "犬", "いぬ", "inu", "狗", "dog", WordCategory.ANIMAL),
        N5Word("w33", "猫", "ねこ", "neko", "猫", "cat", WordCategory.ANIMAL),
        N5Word("w34", "鳥", "とり", "tori", "鸟", "bird", WordCategory.ANIMAL),
        N5Word("w35", "馬", "うま", "uma", "马", "horse", WordCategory.ANIMAL),
        N5Word("w36", "兎", "うさぎ", "usagi", "兔子", "rabbit", WordCategory.ANIMAL),
        N5Word("w37", "虫", "むし", "mushi", "虫", "insect", WordCategory.ANIMAL),

        // 自然
        N5Word("w38", "山", "やま", "yama", "山", "mountain", WordCategory.NATURE),
        N5Word("w39", "川", "かわ", "kawa", "河", "river", WordCategory.NATURE),
        N5Word("w40", "海", "うみ", "umi", "海", "sea", WordCategory.NATURE),
        N5Word("w41", "空", "そら", "sora", "天空", "sky", WordCategory.NATURE),
        N5Word("w42", "木", "き", "ki", "树", "tree", WordCategory.NATURE),
        N5Word("w43", "花", "はな", "hana", "花", "flower", WordCategory.NATURE),

        // 地点
        N5Word("w44", "家", "いえ", "ie", "家", "house", WordCategory.PLACE),
        N5Word("w45", "学校", "がっこう", "gakkou", "学校", "school", WordCategory.PLACE),
        N5Word("w46", "店", "みせ", "mise", "店", "shop", WordCategory.PLACE),
        N5Word("w47", "駅", "えき", "eki", "车站", "station", WordCategory.PLACE),

        // 身体
        N5Word("w48", "目", "め", "me", "眼睛", "eye", WordCategory.BODY),
        N5Word("w49", "耳", "みみ", "mimi", "耳朵", "ear", WordCategory.BODY),
        N5Word("w50", "手", "て", "te", "手", "hand", WordCategory.BODY),
        N5Word("w51", "足", "あし", "ashi", "脚", "leg", WordCategory.BODY),
        N5Word("w52", "口", "くち", "kuchi", "嘴", "mouth", WordCategory.BODY),

        // 物品
        N5Word("w53", "車", "くるま", "kuruma", "车", "car", WordCategory.OBJECT),
        N5Word("w54", "本", "ほん", "hon", "书", "book", WordCategory.OBJECT),
        N5Word("w55", "机", "つくえ", "tsukue", "桌子", "desk", WordCategory.OBJECT),
        N5Word("w56", "椅子", "いす", "isu", "椅子", "chair", WordCategory.OBJECT),
        N5Word("w57", "時計", "とけい", "tokei", "钟表", "clock", WordCategory.OBJECT),

        // 动词
        N5Word("w58", "食べる", "たべる", "taberu", "吃", "to eat", WordCategory.VERB),
        N5Word("w59", "飲む", "のむ", "nomu", "喝", "to drink", WordCategory.VERB),
        N5Word("w60", "見る", "みる", "miru", "看", "to see", WordCategory.VERB),
        N5Word("w61", "聞く", "きく", "kiku", "听", "to listen", WordCategory.VERB),
        N5Word("w62", "行く", "いく", "iku", "去", "to go", WordCategory.VERB),
        N5Word("w63", "読む", "よむ", "yomu", "读", "to read", WordCategory.VERB),
        N5Word("w64", "書く", "かく", "kaku", "写", "to write", WordCategory.VERB),
        N5Word("w65", "話す", "はなす", "hanasu", "说", "to speak", WordCategory.VERB),
        N5Word("w66", "歩く", "あるく", "aruku", "走", "to walk", WordCategory.VERB),

        // 形容词
        N5Word("w67", "大きい", "おおきい", "ookii", "大的", "big", WordCategory.ADJECTIVE),
        N5Word("w68", "小さい", "ちいさい", "chiisai", "小的", "small", WordCategory.ADJECTIVE),
        N5Word("w69", "高い", "たかい", "takai", "高的", "tall", WordCategory.ADJECTIVE),
        N5Word("w70", "新しい", "あたらしい", "atarashii", "新的", "new", WordCategory.ADJECTIVE),
        N5Word("w71", "楽しい", "たのしい", "tanoshii", "快乐的", "fun", WordCategory.ADJECTIVE),
        N5Word("w72", "赤い", "あかい", "akai", "红色的", "red", WordCategory.ADJECTIVE),

        // 第二批（v4.4.0）：现有 11 类补充
        N5Word("w73", "珈琲", "こーひー", "kouhii", "咖啡", "coffee", WordCategory.DRINK),
        N5Word("w74", "公園", "こうえん", "kouen", "公园", "park", WordCategory.PLACE),
        N5Word("w75", "顔", "かお", "kao", "脸", "face", WordCategory.BODY),
        N5Word("w76", "傘", "かさ", "kasa", "伞", "umbrella", WordCategory.OBJECT),
        N5Word("w77", "熊", "くま", "kuma", "熊", "bear", WordCategory.ANIMAL),
        N5Word("w78", "雨", "あめ", "ame", "雨", "rain", WordCategory.NATURE),
        N5Word("w79", "買う", "かう", "kau", "买", "to buy", WordCategory.VERB),
        N5Word("w80", "白い", "しろい", "shiroi", "白色的", "white", WordCategory.ADJECTIVE),
    )

    private val byId: Map<String, N5Word> = all.associateBy { it.id }

    fun byId(id: String): N5Word? = byId[id]

    fun byCategory(category: WordCategory): List<N5Word> = all.filter { it.category == category }

    /** 单词卡 cardId：`w:<wordId>:RECOG` */
    fun cardId(word: N5Word): String = "${PREFIX}${word.id}:RECOG"

    /** 由 cardId 反查单词；非单词卡返回 null */
    fun wordForCardId(cardId: String): N5Word? {
        if (!cardId.startsWith(PREFIX)) return null
        val wordId = cardId.substringAfter(PREFIX).substringBeforeLast(':')
        return byId[wordId]
    }
}
