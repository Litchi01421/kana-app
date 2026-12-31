package com.kana.app.core

/**
 * N5 短句内容阶梯（v3.8.0）。
 *
 * 全部离线内置：每句含书写形（含汉字）、假名全读、罗马音、中文/英文释义与关联 N5 词 id。
 * 句子选取 N5 级别常用表达，尽量呼应 N5 单词表；假名与汉字对应正确、面向儿童入门。
 *
 * 进度不新建表：复用现有 `card_state` / `review_log`，cardId 前缀 `s:<sentenceId>:RECOG`，
 * 随现有备份序列化路径导出/导入（DB_VERSION=1、Backup.SCHEMA=1 不变）。
 */
data class N5Sentence(
    val id: String,
    val write: String,
    val kana: String,
    val romaji: String,
    val cn: String,
    val en: String,
    /** 关联的 N5 单词 id（[N5Words]），可为空 */
    val words: List<String> = emptyList(),
)

object N5Sentences {

    /** 短句卡 cardId 前缀：`s:<sentenceId>:RECOG` */
    const val PREFIX = "s:"

    /** 本批 N5 短句（25 句），id 与顺序稳定，可被测试与备份依赖。 */
    val all: List<N5Sentence> = listOf(
        N5Sentence("s01", "私は学校へ行きます", "わたしはがっこうへいきます", "watashi wa gakkou e ikimasu", "我去学校", "I go to school", listOf("w45", "w62")),
        N5Sentence("s02", "りんごを食べます", "りんごをたべます", "ringo o tabemasu", "我吃苹果", "I eat an apple", listOf("w13", "w58")),
        N5Sentence("s03", "水を飲みます", "みずをのみます", "mizu o nomimasu", "我喝水", "I drink water", listOf("w19", "w59")),
        N5Sentence("s04", "猫がいます", "ねこがいます", "neko ga imasu", "有一只猫", "There is a cat", listOf("w33")),
        N5Sentence("s05", "犬と遊びます", "いぬとあそびます", "inu to asobimasu", "和狗一起玩", "I play with the dog", listOf("w32")),
        N5Sentence("s06", "明日は山へ行きます", "あしたはやまへいきます", "ashita wa yama e ikimasu", "明天去山里", "Tomorrow I go to the mountain", listOf("w23", "w38")),
        N5Sentence("s07", "お茶を飲みます", "おちゃをのみます", "ocha o nomimasu", "喝茶", "I drink tea", listOf("w20", "w59")),
        N5Sentence("s08", "本を読みます", "ほんをよみます", "hon o yomimasu", "读书", "I read a book", listOf("w54", "w63")),
        N5Sentence("s09", "友達と話します", "ともだちとはなします", "tomodachi to hanashimasu", "和朋友说话", "I speak with a friend", listOf("w08", "w65")),
        N5Sentence("s10", "海が好きです", "うみがすきです", "umi ga suki desu", "我喜欢海", "I like the sea", listOf("w40")),
        N5Sentence("s11", "新しい車です", "あたらしいくるまです", "atarashii kuruma desu", "是新车", "It's a new car", listOf("w53", "w70")),
        N5Sentence("s12", "小さい猫です", "ちいさいねこです", "chiisai neko desu", "是小猫", "It's a small cat", listOf("w33", "w68")),
        N5Sentence("s13", "大きい山です", "おおきいやまです", "ookii yama desu", "是大山", "A big mountain", listOf("w38", "w67")),
        N5Sentence("s14", "家族と家にいます", "かぞくといえにいます", "kazoku to ie ni imasu", "和家人在家", "I stay home with my family", listOf("w01", "w44")),
        N5Sentence("s15", "夜は寝ます", "よるはねます", "yoru wa nemasu", "晚上睡觉", "I sleep at night", listOf("w27")),
        N5Sentence("s16", "鳥が飛んでいます", "とりがとんでいます", "tori ga tonde imasu", "鸟在飞", "A bird is flying", listOf("w34")),
        N5Sentence("s17", "赤い花です", "あかいはなです", "akai hana desu", "是红花", "A red flower", listOf("w43", "w72")),
        N5Sentence("s18", "学校の先生です", "がっこうのせんせいです", "gakkou no sensei desu", "是学校老师", "A school teacher", listOf("w45", "w09")),
        N5Sentence("s19", "ご飯を食べます", "ごはんをたべます", "gohan o tabemasu", "吃米饭", "I eat rice", listOf("w11", "w58")),
        N5Sentence("s20", "子供が歩いています", "こどもがあるいています", "kodomo ga aruite imasu", "孩子在走路", "A child is walking", listOf("w10", "w66")),
        // 第二批（v4.4.0）
        N5Sentence("s21", "珈琲を飲みます", "こーひーをのみます", "kouhii o nomimasu", "喝咖啡", "I drink coffee", listOf("w73", "w59")),
        N5Sentence("s22", "公園へ行きます", "こうえんへいきます", "kouen e ikimasu", "去公园", "I go to the park", listOf("w74", "w62")),
        N5Sentence("s23", "雨が降っています", "あめがふっています", "ame ga futte imasu", "正在下雨", "It is raining", listOf("w78")),
        N5Sentence("s24", "白い傘です", "しろいかさです", "shiroi kasa desu", "是白伞", "It's a white umbrella", listOf("w80", "w76")),
        N5Sentence("s25", "魚を買います", "さかなをかいます", "sakana o kaimasu", "买鱼", "I buy fish", listOf("w14", "w79")),
    )

    private val byId: Map<String, N5Sentence> = all.associateBy { it.id }

    fun byId(id: String): N5Sentence? = byId[id]

    /** 短句卡 cardId：`s:<sentenceId>:RECOG` */
    fun cardId(sentence: N5Sentence): String = "${PREFIX}${sentence.id}:RECOG"

    /** 由 cardId 反查短句；非短句卡返回 null */
    fun sentenceForCardId(cardId: String): N5Sentence? {
        if (!cardId.startsWith(PREFIX)) return null
        val sid = cardId.substringAfter(PREFIX).substringBeforeLast(':')
        return byId[sid]
    }
}
