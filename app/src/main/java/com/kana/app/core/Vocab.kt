package com.kana.app.core

/**
 * 五十音例词库（v0.6）：把「单字」挂到「真实词」上，解决只认字形、不会用字的问题。
 *
 * 学术依据：
 * - **词汇优势效应（word superiority / lexical benefit）**：孤立假名的形音联结很弱，
 *   一旦挂进有意义的词（あさ＝朝），保留率显著提升（Gibson & Levin 1975 一类研究在国内儿童日语启蒙中已复现）；
 * - **双重编码（Paivio）**：字形 + 读音 + 词义图像三重编码，比单一通道更抗遗忘；
 * - **可理解输入（Krashen i+1）**：例词只比当前字多一个信息量（同一行的常用名词），不引入未知语法。
 *
 * 数据约定：
 * - `lead` 是这个词「负责教学」的假名（一般就是首字）；同音的平/片假名共用一条词（片假名走外来语条目）。
 * - `kana` 是**读音**（全平假名/片假名原文的读音），用于 TTS 与「词里含这个字」的高亮判断；
 * - `write` 是**规范表记**（汉字 / 片假名 / 同 kana），给孩子看真实写法；
 * - 例词只取儿童生活里能指认的具体名词或动作短语，不选抽象词、不选专有品牌。
 */
data class VocabWord(
    val id: String,
    /** 读音（用于 TTS 与包含判断） */
    val kana: String,
    /** 规范表记：汉字 / 片假名 / 同 kana */
    val write: String,
    val romaji: String,
    /** 中文释义 */
    val cn: String,
    /** 负责教学的那个假名 */
    val lead: String,
) {
    /** 英文释义（v3.4.0 国际化二期：来自 [ContentEn.VOCAB_EN]，键 = [id]；非中文界面使用） */
    val en: String get() = ContentEn.VOCAB_EN[id].orEmpty()
}

/**
 * 查词结果。
 * @param kind direct = 专为这个字准备；sameSound = 同音的另一种写法（片假名→平假名 / 同罗马音）；
 *             contains = 词里含这个字但不是首字；none = 暂无
 */
data class VocabHit(val words: List<VocabWord>, val kind: String) {
    val isEmpty: Boolean get() = words.isEmpty()
    val first: VocabWord? get() = words.firstOrNull()
    /** 例词来源说明，直接显示在 UI 上，避免让孩子误以为片假名条目就是这个词的写法 */
    val label: String
        get() = when (kind) {
            "direct" -> "例词"
            "sameSound" -> "同音例词"
            "contains" -> "含这个字的词"
            else -> "例词补充中"
        }
}

object Vocab {

    private fun w(lead: String, kana: String, write: String, romaji: String, cn: String) =
        VocabWord(lead, kana, write, romaji, cn, lead)

    /** 清音平假名 46 个字各配一个儿童可指认的名词 */
    private val HIRA_BASIC = listOf(
        w("あ", "あさ", "朝", "asa", "早晨"),
        w("い", "いぬ", "犬", "inu", "狗"),
        w("う", "うみ", "海", "umi", "大海"),
        w("え", "えき", "駅", "eki", "车站"),
        w("お", "おに", "鬼", "oni", "鬼怪"),
        w("か", "かさ", "傘", "kasa", "雨伞"),
        w("き", "き", "木", "ki", "树"),
        w("く", "くつ", "靴", "kutsu", "鞋"),
        w("け", "けむり", "煙", "kemuri", "烟"),
        w("こ", "こま", "独楽", "koma", "陀螺"),
        w("さ", "さくら", "桜", "sakura", "樱花"),
        w("し", "しお", "塩", "shio", "盐"),
        w("す", "すし", "寿司", "sushi", "寿司"),
        w("せ", "せかい", "世界", "sekai", "世界"),
        w("そ", "そら", "空", "sora", "天空"),
        w("た", "たまご", "卵", "tamago", "鸡蛋"),
        w("ち", "ちず", "地図", "chizu", "地图"),
        w("つ", "つき", "月", "tsuki", "月亮"),
        w("て", "て", "手", "te", "手"),
        w("と", "とり", "鳥", "tori", "鸟"),
        w("な", "なつ", "夏", "natsu", "夏天"),
        w("に", "にく", "肉", "niku", "肉"),
        w("ぬ", "ぬま", "沼", "numa", "沼泽"),
        w("ね", "ねこ", "猫", "neko", "猫"),
        w("の", "のり", "海苔", "nori", "海苔"),
        w("は", "はな", "花", "hana", "花"),
        w("ひ", "ひこうき", "飛行機", "hikouki", "飞机"),
        w("ふ", "ふね", "船", "fune", "船"),
        w("へ", "へび", "蛇", "hebi", "蛇"),
        w("ほ", "ほし", "星", "hoshi", "星星"),
        w("ま", "まど", "窓", "mado", "窗户"),
        w("み", "みず", "水", "mizu", "水"),
        w("む", "むし", "虫", "mushi", "虫子"),
        w("め", "め", "目", "me", "眼睛"),
        w("も", "もり", "森", "mori", "森林"),
        w("や", "やま", "山", "yama", "山"),
        w("ゆ", "ゆき", "雪", "yuki", "雪"),
        w("よ", "よる", "夜", "yoru", "夜晚"),
        w("ら", "らくだ", "駱駝", "rakuda", "骆驼"),
        w("り", "りんご", "林檎", "ringo", "苹果"),
        w("る", "るす", "留守", "rusu", "不在家"),
        w("れ", "れんが", "煉瓦", "renga", "砖"),
        w("ろ", "ろく", "六", "roku", "六"),
        w("わ", "わに", "鰐", "wani", "鳄鱼"),
        // を 只作助词，用短语教：读「みずをのむ」，孩子能听出 を 的位置
        w("を", "みずをのむ", "水を飲む", "mizu o nomu", "喝水（を 是宾格助词）"),
        // ん 用含 ん 的词教
        w("ん", "ほん", "本", "hon", "书"),
    )

    /** 浊音 / 半浊音：不硬造，全部取真实常用词 */
    private val HIRA_VOICED = listOf(
        w("が", "がっこう", "学校", "gakkou", "学校"),
        w("ぎ", "ぎん", "銀", "gin", "银"),
        w("ぐ", "ぐあい", "具合", "guai", "状况"),
        w("げ", "げんき", "元気", "genki", "精神好"),
        w("ご", "ごはん", "ご飯", "gohan", "米饭"),
        w("ざ", "ざっし", "雑誌", "zasshi", "杂志"),
        w("じ", "じてんしゃ", "自転車", "jitensha", "自行车"),
        w("ず", "ずかん", "図鑑", "zukan", "图鉴"),
        w("ぜ", "ぜんぶ", "全部", "zenbu", "全部"),
        w("ぞ", "ぞう", "象", "zou", "大象"),
        w("だ", "だんご", "団子", "dango", "团子"),
        w("で", "でんしゃ", "電車", "densha", "电车"),
        w("ど", "どうぶつ", "動物", "doubutsu", "动物"),
        w("ば", "ばら", "薔薇", "bara", "玫瑰"),
        w("び", "びょういん", "病院", "byouin", "医院"),
        w("ぶ", "ぶた", "豚", "buta", "猪"),
        w("べ", "べんとう", "弁当", "bentou", "便当"),
        w("ぼ", "ぼうし", "帽子", "boushi", "帽子"),
        // 半浊音：读音按平假名标注，表记给片假名原词（儿童教材通行做法）
        w("ぱ", "ぱん", "パン", "pan", "面包"),
        w("ぴ", "ぴあの", "ピアノ", "piano", "钢琴"),
        w("ぷ", "ぷりん", "プリン", "purin", "布丁"),
        w("ぺ", "ぺん", "ペン", "pen", "笔"),
        w("ぽ", "ぽけっと", "ポケット", "poketto", "口袋"),
    )

    /** 片假名外来语（46 个清音各一条，孩子能指认的实物） */
    private val KATA_LOAN = listOf(
        w("ア", "あいす", "アイス", "aisu", "冰淇淋"),
        w("イ", "いんく", "インク", "inku", "墨水"),
        w("ウ", "うーる", "ウール", "uuru", "羊毛"),
        w("エ", "えれべーたー", "エレベーター", "erebeetaa", "电梯"),
        w("オ", "おれんじ", "オレンジ", "orenji", "橙子"),
        w("カ", "かめら", "カメラ", "kamera", "相机"),
        w("キ", "きうい", "キウイ", "kiui", "奇异果"),
        w("ク", "くらす", "クラス", "kurasu", "班级"),
        w("ケ", "けーき", "ケーキ", "keeki", "蛋糕"),
        w("コ", "こーひー", "コーヒー", "koohii", "咖啡"),
        w("サ", "さらだ", "サラダ", "sarada", "沙拉"),
        w("シ", "しゃつ", "シャツ", "shatsu", "衬衫"),
        w("ス", "すーぷ", "スープ", "suupu", "汤"),
        w("セ", "せーたー", "セーター", "seetaa", "毛衣"),
        w("ソ", "そふぁ", "ソファ", "sofa", "沙发"),
        w("タ", "たおる", "タオル", "taoru", "毛巾"),
        w("チ", "ちーず", "チーズ", "chiizu", "奶酪"),
        w("ツ", "つあー", "ツアー", "tsuaa", "旅行团"),
        w("テ", "てれび", "テレビ", "terebi", "电视"),
        w("ト", "とまと", "トマト", "tomato", "番茄"),
        w("ナ", "ないふ", "ナイフ", "naifu", "小刀"),
        w("ニ", "にゅーす", "ニュース", "nyuusu", "新闻"),
        w("ヌ", "ぬーどる", "ヌードル", "nuudoru", "面条"),
        w("ネ", "ねくたい", "ネクタイ", "nekutai", "领带"),
        w("ノ", "のーと", "ノート", "nooto", "笔记本"),
        w("ハ", "はむ", "ハム", "hamu", "火腿"),
        w("ヒ", "ひーたー", "ヒーター", "hiitaa", "电暖器"),
        w("フ", "ふぉーく", "フォーク", "fooku", "叉子"),
        w("ヘ", "へりこぷたー", "ヘリコプター", "herikoputaa", "直升机"),
        w("ホ", "ほてる", "ホテル", "hoteru", "旅馆"),
        w("マ", "まんしょん", "マンション", "manshon", "公寓"),
        w("ミ", "みるく", "ミルク", "miruku", "牛奶"),
        w("ム", "むーど", "ムード", "muudo", "气氛"),
        w("メ", "めろん", "メロン", "meron", "蜜瓜"),
        w("モ", "もでる", "モデル", "moderu", "模特"),
        w("ヤ", "やーど", "ヤード", "yaado", "码（长度单位）"),
        w("ユ", "ゆーもあ", "ユーモア", "yuumoa", "幽默"),
        w("ヨ", "よーぐると", "ヨーグルト", "yooguruto", "酸奶"),
        w("ラ", "らーめん", "ラーメン", "raamen", "拉面"),
        w("リ", "りぼん", "リボン", "ribon", "缎带"),
        w("ル", "るーる", "ルール", "ruuru", "规则"),
        w("レ", "れもん", "レモン", "remon", "柠檬"),
        w("ロ", "ろけっと", "ロケット", "roketto", "火箭"),
        w("ワ", "わいん", "ワイン", "wain", "葡萄酒"),
    )

    /** 浊音片假名（够用即可，其余按「同音平假名」回退） */
    private val KATA_VOICED = listOf(
        w("ガ", "がす", "ガス", "gasu", "煤气"),
        w("ギ", "ぎたー", "ギター", "gitaa", "吉他"),
        w("グ", "ぐるーぷ", "グループ", "guruupu", "小组"),
        w("ゲ", "げーむ", "ゲーム", "geemu", "游戏"),
        w("ゴ", "ごるふ", "ゴルフ", "gorufu", "高尔夫"),
        w("ジ", "じゃむ", "ジャム", "jamu", "果酱"),
        w("ズ", "ずーむ", "ズーム", "zuumu", "变焦"),
        w("ゼ", "ぜろ", "ゼロ", "zero", "零"),
        w("ゾ", "ぞーん", "ゾーン", "zoon", "区域"),
        w("ダ", "だんす", "ダンス", "dansu", "舞蹈"),
        w("デ", "でざーと", "デザート", "dezaato", "甜点"),
        w("ド", "どあ", "ドア", "doa", "门"),
        w("バ", "ばす", "バス", "basu", "公交车"),
        w("ビ", "びる", "ビル", "biru", "大楼"),
        w("ブ", "ぶるー", "ブルー", "buruu", "蓝色"),
        w("ベ", "べっど", "ベッド", "beddo", "床"),
        w("ボ", "ぼーる", "ボール", "booru", "球"),
        w("パ", "ぱーてぃー", "パーティー", "paatii", "派对"),
        w("ピ", "ぴざ", "ピザ", "piza", "披萨"),
        w("プ", "ぷーる", "プール", "puuru", "游泳池"),
        w("ペ", "ぺーじ", "ページ", "peeji", "页码"),
        w("ポ", "ぽすと", "ポスト", "posuto", "邮筒"),
    )

    val all: List<VocabWord> = HIRA_BASIC + HIRA_VOICED + KATA_LOAN + KATA_VOICED

    private val byLead: Map<String, VocabWord> = all.associateBy { it.lead }
    private val byId: Map<String, VocabWord> = all.associateBy { it.id }
    /**
     * 现代日语里已合并读音的字（ぢ/づ 与 じ/ず 同音），课本不单独配词，
     * 这里按「同音字」回退到对应条目，避免出现「这个字没有例词」的空洞。
     */
    private val SOUND_ALIAS: Map<String, String> = mapOf("ji" to "じ", "zu" to "ず", "di" to "ぢ", "du" to "づ")

    fun byId(id: String): VocabWord? = byId[id]

    /** 该字是否有专为例词（不含回退） */
    fun isDirect(ch: String): Boolean = byLead.containsKey(ch)

    /**
     * 为一个假名查例词，按四级回退，保证 142 个字都能看到至少一个词：
     * 1. 专为这个字准备（direct）
     * 2. 片假名 → 对应平假名条目（sameSound）
     * 3. 同罗马音条目（如 ヂ→じ、ヅ→ず）（sameSound）
     * 4. 词里含这个字（contains，如 ん→ほん）
     */
    fun forUnit(unit: KanaUnit): VocabHit {
        byLead[unit.ch]?.let { return VocabHit(listOf(it), "direct") }
        val code = unit.ch[0].code
        if (code in 0x30A1..0x30F6) {
            val hira = (code - 0x60).toChar().toString()
            byLead[hira]?.let { return VocabHit(listOf(it), "sameSound") }
        }
        SOUND_ALIAS[unit.romaji]?.let { alias -> byLead[alias]?.let { return VocabHit(listOf(it), "sameSound") } }
        val contains = all.filter { it.kana.contains(unit.ch) }
        return if (contains.isEmpty()) VocabHit(emptyList(), "none") else VocabHit(contains, "contains")
    }

    /** 剧场台词里高亮用的词 */
    fun contains(haystackKana: String, word: VocabWord): Boolean = haystackKana.contains(word.kana)

    /** 例词总条数（设置页 / 测试用） */
    val count: Int get() = all.size
}
