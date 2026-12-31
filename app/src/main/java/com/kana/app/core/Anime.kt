package com.kana.app.core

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

    /** 全 46 话对所有人免费开放：v1.0 开源版起已移除一切试看 / 会员 / 付费限制（无内购、无广告、无账号）。 */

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
        TheaterEpisode(
            "e01", 1, "あさの 校門で", "清晨的校门口", "校园 · 相遇",
            "あ", "あ", StageScene.SCHOOL, StageFx.PETALS,
            listOf(
                line("おはよう！あさの 光、まぶしいね。", "おはよう！あさの ひかり、まぶしいね。", "Ohayou! asano hikari, mabushiine.", "早上好！早晨的阳光好刺眼。"),
                line("あさごはん、ちゃんと 食べた？", "あさごはん、ちゃんと たべた？", "Asagohan, chanto tabeta?", "早饭好好吃了吗？"),
                line("うん！たまごやき、ふたつ 食べたよ。", "うん！たまごやき、ふたつ たべたよ。", "Un! tamagoyaki, futatsu tabetayo.", "嗯！吃了两个鸡蛋卷。"),
                line("じゃあ、いっしょに 行こう！", "じゃあ、いっしょに いこう！", "Jaa, isshoni ikou!", "那一起走吧！"),
                line("きょうも、いい 一日に なりますように。", "きょうも、いい いちにちに なりますように。", "Kyoumo, ii ichinichini narimasuyouni.", "愿今天也是美好的一天。"),
            ),
            listOf("happy", "think", "cheer", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("せ", "あ", "き", "む"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("はな", "あさ", "くつ", "ろく"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "いぬの しっぽ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e02", 2, "こうえんで あった いぬ", "公园里遇到的小狗", "动物 · 勇气",
            "い", "い", StageScene.PARK, StageFx.PETALS,
            listOf(
                line("あれ？いぬが こっちを 見てる。", "あれ？いぬが こっちを みてる。", "Are? inuga kocchio miteru.", "咦？小狗正看着这边。"),
                line("しっぽ、ぶんぶん ふってるよ！", "しっぽ、ぶんぶん ふってるよ！", "Shippo, bunbun futteruyo!", "尾巴摇得好快！"),
                line("さわっても、だいじょうぶかな？", "さわっても、だいじょうぶかな？", "Sawattemo, daijoubukana?", "可以摸它吗？"),
                line("ゆっくり、手を だしてごらん。", "ゆっくり、てを だしてごらん。", "Yukkuri, teo dashitegoran.", "慢慢把手伸出去试试。"),
                line("なでたら、うれしそう！また 来ようね。", "なでたら、うれしそう！また こようね。", "Nadetara, ureshisou! mata koyoune.", "一摸它就好开心！下次再来吧。"),
            ),
            listOf("think", "surprise", "think", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("み", "わ", "た", "い"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("るす", "たまご", "いぬ", "くつ"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "はじめての うみ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e03", 3, "はじめての うみ", "第一次看海", "海 · 惊叹",
            "う", "う", StageScene.SEA, StageFx.BUBBLE,
            listOf(
                line("わあ…うみだ！どこまでも 青い。", "わあ…うみだ！どこまでも あおい。", "Waa…umida! dokomademo aoi.", "哇……是大海！蓝到天边。"),
                line("しおの におい、する？", "しおの におい、する？", "Shiono nioi, suru?", "闻到海的味道了吗？"),
                line("うみの 水、しょっぱいんだって。", "うみの みず、しょっぱいんだって。", "Umino mizu, shoppaindatte.", "听说海水是咸的。"),
                line("なめてみる？…やっぱり やめとく。", "なめてみる？…やっぱり やめとく。", "Nametemiru? …yappari yametoku.", "要尝一下吗？……还是算了。"),
                line("かいがら、ひろおう！おみやげに しよう。", "かいがら、ひろおう！おみやげに しよう。", "Kaigara, hiroou! omiyageni shiyou.", "来捡贝壳吧！带回去当礼物。"),
            ),
            listOf("cheer", "surprise", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ろ", "う", "に", "み"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("かさ", "れんが", "いぬ", "うみ"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "えきの ホームで。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e04", 4, "えきの ホームで", "车站月台上", "车站 · 找路",
            "え", "え", StageScene.STATION, StageFx.WIND,
            listOf(
                line("えきは、人が いっぱい。まよっちゃう。", "えきは、ひとが いっぱい。まよっちゃう。", "Ekiha, hitoga ippai. mayocchau.", "车站人好多，要迷路了。"),
                line("この でんしゃ、えきに とまる？", "この でんしゃ、えきに とまる？", "Kono densha, ekini tomaru?", "这趟车在这个站停吗？"),
                line("あっ、でんしゃが 来た！", "あっ、でんしゃが きた！", "A, denshaga kita!", "啊，车来了！"),
                line("かけないで、ならんで のろうね。", "かけないで、ならんで のろうね。", "Kakenaide, narande noroune.", "别跑，排队上车哦。"),
                line("まどから、しらない 町が 見える。", "まどから、しらない まちが みえる。", "Madokara, shiranai machiga mieru.", "从车窗看见陌生的小镇。"),
            ),
            listOf("think", "think", "surprise", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("め", "よ", "け", "え"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ゆき", "えき", "め", "みず"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "おにの まめまき。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e05", 5, "おにの 豆まき", "鬼的撒豆节", "节分 · 勇敢",
            "お", "お", StageScene.SHRINE, StageFx.SPARKS,
            listOf(
                line("おには そと！ふくは うち！", "おには そと！ふくは うち！", "Oniha soto! fukuha uchi!", "鬼出去！福进来！"),
                line("おにが 来た！まめを なげて！", "おにが きた！まめを なげて！", "Oniga kita! mameo nagete!", "鬼来了！撒豆子！"),
                line("いたっ！…まめ、いたいよ。", "いたっ！…まめ、いたいよ。", "Ita! …mame, itaiyo.", "好痛！……豆子好疼。"),
                line("ごめんね、おにさん。おまめ、あげる。", "ごめんね、おにさん。おまめ、あげる。", "Gomenne, onisan. omame, ageru.", "对不起，鬼先生。给你豆子。"),
                line("おにも、なかよく なれそうだね。", "おにも、なかよく なれそうだね。", "Onimo, nakayoku naresoudane.", "好像能和鬼做朋友了。"),
            ),
            listOf("surprise", "shy", "cheer", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("は", "お", "せ", "を"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("うみ", "かさ", "しお", "おに"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "あめの げこう。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e06", 6, "あめの 下校", "雨天的放学路", "雨天 · 共伞",
            "か", "か", StageScene.RAIN_STREET, StageFx.RAIN,
            listOf(
                line("あめだ！かさ、持ってきた？", "あめだ！かさ、もってきた？", "Ameda! kasa, mottekita?", "下雨了！带伞了吗？"),
                line("かさを ひろげて、さあ 帰ろう。", "かさを ひろげて、さあ かえろう。", "Kasao hirogete, saa kaerou.", "撑开伞，我们回家吧。"),
                line("かさの 中は、ちいさな へやみたい。", "かさの なかは、ちいさな へやみたい。", "Kasano nakaha, chiisana heyamitai.", "伞下像一间小屋。"),
                line("みずたまり、とびこえられる？", "みずたまり、とびこえられる？", "Mizutamari, tobikoerareru?", "水洼跳得过去吗？"),
                line("しっぱいした！…でも、たのしい。", "しっぱいした！…でも、たのしい。", "Shippaishita! …demo, tanoshii.", "失败了！……但很好玩。"),
            ),
            listOf("think", "think", "happy", "cheer", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("す", "も", "か", "み"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("め", "うみ", "かさ", "いぬ"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "きの うえの ひみつ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e07", 7, "きの 上の ひみつ", "树上的秘密", "森林 · 秘密基地",
            "き", "き", StageScene.FOREST, StageFx.PETALS,
            listOf(
                line("この き、ぼくより ずっと 大きい。", "この き、ぼくより ずっと おおきい。", "Kono ki, bokuyori zutto ookii.", "这棵树比我大得多。"),
                line("きの 上に、ひみつの きちが あるよ。", "きの うえに、ひみつの きちが あるよ。", "Kino ueni, himitsuno kichiga aruyo.", "树上有个秘密基地。"),
                line("のぼれる？…ちょっと こわい。", "のぼれる？…ちょっと こわい。", "Noboreru? …chotto kowai.", "爬得上去吗？……有点怕。"),
                line("ゆっくり、いちだん ずつ いこう。", "ゆっくり、いちだん ずつ いこう。", "Yukkuri, ichidan zutsu ikou.", "慢慢来，一层一层上。"),
                line("見て！町が ちいさく 見える！", "みて！まちが ちいさく みえる！", "Mite! machiga chiisaku mieru!", "看！小镇变得好小！"),
            ),
            listOf("think", "cheer", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("さ", "ひ", "ま", "き"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("かさ", "せかい", "はな", "き"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "あたらしい くつ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e08", 8, "あたらしい くつ", "新鞋子", "生活 · 长大",
            "く", "く", StageScene.ROOM, StageFx.SPARKS,
            listOf(
                line("あたらしい くつ、はいてみた。", "あたらしい くつ、はいてみた。", "Atarashii kutsu, haitemita.", "穿上了新鞋子。"),
                line("ちょっと 大きい？…すぐ あうよ。", "ちょっと おおきい？…すぐ あうよ。", "Chotto ookii? …sugu auyo.", "有点大？……很快就会合脚。"),
                line("くつを はくと、あるきたく なるね。", "くつを はくと、あるきたく なるね。", "Kutsuo hakuto, arukitaku narune.", "穿上鞋就想走路了。"),
                line("かかとが いたい…ちょっと やすもう。", "かかとが いたい…ちょっと やすもう。", "Kakatoga itai…chotto yasumou.", "脚跟疼……休息一下。"),
                line("あしたは、はやく はいて 出よう。", "あしたは、はやく はいて でよう。", "Ashitaha, hayaku haite deyou.", "明天早点穿上出门。"),
            ),
            listOf("cheer", "shy", "think", "think", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("す", "は", "く", "わ"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ろく", "くつ", "て", "こま"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "けむりの やま。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e09", 9, "けむりの 山", "冒烟的山", "温泉 · 惊奇",
            "け", "け", StageScene.ONSEN, StageFx.STEAM,
            listOf(
                line("山から、けむりが 出てる！", "やまから、けむりが でてる！", "Yamakara, kemuriga deteru!", "山上冒烟了！"),
                line("けむりの 正体は、おゆだよ。", "けむりの しょうたいは、おゆだよ。", "Kemurino shoutaiha, oyudayo.", "那烟其实是热水。"),
                line("おんせん、あったかい！", "おんせん、あったかい！", "Onsen, attakai!", "温泉好暖和！"),
                line("ゆに はいると、からだが ぽかぽか。", "ゆに はいると、からだが ぽかぽか。", "Yuni hairuto, karadaga pokapoka.", "泡进去全身暖烘烘。"),
                line("あがったら、よく 水を のもうね。", "あがったら、よく みずを のもうね。", "Agattara, yoku mizuo nomoune.", "泡完记得多喝水。"),
            ),
            listOf("surprise", "think", "happy", "cheer", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("た", "け", "こ", "そ"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("けむり", "ぬま", "ちず", "ほん"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "こまの しょうぶ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e10", 10, "こまの しょうぶ", "陀螺比赛", "游戏 · 胜负",
            "こ", "こ", StageScene.PARK, StageFx.SPARKS,
            listOf(
                line("この こま、よく まわるよ！", "この こま、よく まわるよ！", "Kono koma, yoku mawaruyo!", "这个陀螺转得真稳！"),
                line("こまを まわすの、むずかしい。", "こまを まわすの、むずかしい。", "Komao mawasuno, muzukashii.", "陀螺好难转起来。"),
                line("ひもの まきかた、おしえて！", "ひもの まきかた、おしえて！", "Himono makikata, oshiete!", "教我怎么绕绳吧！"),
                line("まわった！まわった！", "まわった！まわった！", "Mawatta! mawatta!", "转起来了！转起来了！"),
                line("こまは、まわるほど たのしいね。", "こまは、まわるほど たのしいね。", "Komaha, mawaruhodo tanoshiine.", "陀螺越转越好玩。"),
            ),
            listOf("cheer", "think", "cheer", "surprise", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("の", "こ", "て", "ち"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ほし", "へび", "こま", "にく"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "さくらの きのした。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e11", 11, "さくらの 木の下", "樱花树下", "春 · 樱花",
            "さ", "さ", StageScene.SAKURA, StageFx.PETALS,
            listOf(
                line("さくらが まいおちる…きれいだね。", "さくらが まいおちる…きれいだね。", "Sakuraga maiochiru…kireidane.", "樱花纷纷飘落……真美。"),
                line("はなびら、つかまえた！", "はなびら、つかまえた！", "Hanabira, tsukamaeta!", "抓到花瓣了！"),
                line("さくらの 下で、おべんとう 食べよう。", "さくらの したで、おべんとう たべよう。", "Sakurano shitade, obentou tabeyou.", "在樱花树下吃便当吧。"),
                line("はなびらが、おべんとうに のった！", "はなびらが、おべんとうに のった！", "Hanabiraga, obentouni notta!", "花瓣掉进便当里了！"),
                line("らいねんも、ここで 会おうね。", "らいねんも、ここで あおうね。", "Rainenmo, kokode aoune.", "明年也在这里见吧。"),
            ),
            listOf("think", "cheer", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("お", "け", "て", "さ"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("おに", "えき", "へび", "さくら"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "しおの かげん。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e12", 12, "しおの かげん", "盐的分量", "厨房 · 小心翼翼",
            "し", "し", StageScene.KITCHEN, StageFx.STEAM,
            listOf(
                line("しおを いれる 前に、あじみ しよう。", "しおを いれる まえに、あじみ しよう。", "Shioo ireru maeni, ajimi shiyou.", "放盐之前先尝味道。"),
                line("しお、ちょっとだけ 入れてみる？", "しお、ちょっとだけ いれてみる？", "Shio, chottodake iretemiru?", "盐只放一点点试试？"),
                line("わ！いれすぎた！", "わ！いれすぎた！", "Wa! iresugita!", "哇！放太多了！"),
                line("みずを たして、うすめて みよう。", "みずを たして、うすめて みよう。", "Mizuo tashite, usumete miyou.", "加水稀释看看。"),
                line("しおは、すこしずつ。おぼえたね。", "しおは、すこしずつ。おぼえたね。", "Shioha, sukoshizutsu. oboetane.", "盐要一点点加。记住了。"),
            ),
            listOf("think", "think", "surprise", "shy", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ほ", "や", "し", "そ"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("しお", "そら", "め", "ぬま"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "くるくる すし。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e13", 13, "くるくる すし", "回转寿司", "美食 · 惊喜",
            "す", "す", StageScene.SHOP, StageFx.SPARKS,
            listOf(
                line("すしが くるくる まわってる！", "すしが くるくる まわってる！", "Sushiga kurukuru mawatteru!", "寿司在转圈圈！"),
                line("あの いろの すし、なにかな？", "あの いろの すし、なにかな？", "Ano irono sushi, nanikana?", "那个颜色的寿司是什么？"),
                line("たまごの すし、すき！", "たまごの すし、すき！", "Tamagono sushi, suki!", "我喜欢鸡蛋寿司！"),
                line("とる ときは、まわりを 見てから。", "とる ときは、まわりを みてから。", "Toru tokiha, mawario mitekara.", "拿之前先看看周围。"),
                line("ごちそうさま！また 来よう。", "ごちそうさま！また こよう。", "Gochisousama! mata koyou.", "多谢款待！下次再来。"),
            ),
            listOf("cheer", "surprise", "think", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("す", "よ", "ほ", "ん"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("せかい", "ふね", "すし", "かさ"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ちいさな せかい。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e14", 14, "ちいさな せかい", "小小的世界", "地球仪 · 想象",
            "せ", "せ", StageScene.LIBRARY, StageFx.MAGIC,
            listOf(
                line("これが、せかいの ちず？", "これが、せかいの ちず？", "Korega, sekaino chizu?", "这是世界地图？"),
                line("せかいは、こんなに ひろいんだ。", "せかいは、こんなに ひろいんだ。", "Sekaiha, konnani hiroinda.", "世界这么大呀。"),
                line("ここが ぼくの いるところ！", "ここが ぼくの いるところ！", "Kokoga bokuno irutokoro!", "这里就是我所在的地方！"),
                line("いつか、せかいを 見てみたいな。", "いつか、せかいを みてみたいな。", "Itsuka, sekaio mitemitaina.", "总有一天想去看看世界。"),
                line("ちずを 見るの、だいすき。", "ちずを みるの、だいすき。", "Chizuo miruno, daisuki.", "我好喜欢看地图。"),
            ),
            listOf("think", "cheer", "surprise", "happy", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("け", "に", "え", "せ"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("あさ", "せかい", "すし", "むし"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "そらの うえ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e15", 15, "そらの うえ", "天空之上", "仰望 · 辽阔",
            "そ", "そ", StageScene.MOUNTAIN, StageFx.WIND,
            listOf(
                line("そらが、どこまでも ひろい！", "そらが、どこまでも ひろい！", "Soraga, dokomademo hiroi!", "天空一望无际！"),
                line("あの 雲、ひつじに 見える？", "あの くも、ひつじに みえる？", "Ano kumo, hitsujini mieru?", "那朵云看起来像羊吗？"),
                line("そらを とぶ ひこうき、ちいさいね。", "そらを とぶ ひこうき、ちいさいね。", "Sorao tobu hikouki, chiisaine.", "天上飞的飞机好小。"),
                line("おおきく しんこきゅう。すう、はあ。", "おおきく しんこきゅう。すう、はあ。", "Ookiku shinkokyuu. suu, haa.", "深呼吸。吸，呼。"),
                line("そらを 見ると、こころが ひろくなる。", "そらを みると、こころが ひろくなる。", "Sorao miruto, kokoroga hirokunaru.", "看天空，心也变宽了。"),
            ),
            listOf("cheer", "think", "happy", "cheer", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("そ", "あ", "ゆ", "よ"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("そら", "さくら", "くつ", "つき"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "たまごの やきかた。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e16", 16, "たまごの やきかた", "鸡蛋的煎法", "早餐 · 亲子",
            "た", "た", StageScene.KITCHEN, StageFx.STEAM,
            listOf(
                line("たまご、わるの じょうずに なった？", "たまご、わるの じょうずに なった？", "Tamago, waruno jouzuni natta?", "打蛋变熟练了吗？"),
                line("からが 入っちゃった…とろう。", "からが はいっちゃった…とろう。", "Karaga haicchatta…torou.", "蛋壳掉进去了……挑出来。"),
                line("ふわふわに やく コツ、ある？", "ふわふわに やく コツ、ある？", "Fuwafuwani yaku kotsu, aru?", "煎得松软有诀窍吗？"),
                line("ふたを すると、ふっくら なるよ。", "ふたを すると、ふっくら なるよ。", "Futao suruto, fukkura naruyo.", "盖上盖子就会膨松。"),
                line("いただきます！おいしい！", "いただきます！おいしい！", "Itadakimasu! oishii!", "我开动啦！好好吃！"),
            ),
            listOf("cheer", "think", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ほ", "た", "り", "あ"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("たまご", "とり", "わに", "うみ"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "たからの ちず。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e17", 17, "たからの ちず", "藏宝地图", "冒险 · 好奇",
            "ち", "ち", StageScene.FOREST, StageFx.SPARKS,
            listOf(
                line("この ちず、たからの ありば が のってる！", "この ちず、たからの ありば が のってる！", "Kono chizu, takarano ariba ga notteru!", "这张地图标着宝藏的位置！"),
                line("ちずを もって、たんけん しよう。", "ちずを もって、たんけん しよう。", "Chizuo motte, tanken shiyou.", "带上地图去探险吧。"),
                line("きの かげ、とおりに すすもう。", "きの かげ、とおりに すすもう。", "Kino kage, toorini susumou.", "沿着树影的方向走。"),
                line("あっ！大きな いわが ある。", "あっ！おおきな いわが ある。", "A! ookina iwaga aru.", "啊！有块大石头。"),
                line("ちずどおりだ！この 下に なにか あるよ。", "ちずどおりだ！この したに なにか あるよ。", "Chizudoorida! kono shitani nanika aruyo.", "和地图一样！下面有东西。"),
            ),
            listOf("think", "cheer", "think", "surprise", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ち", "ん", "む", "ね"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("はな", "ちず", "みず", "まど"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "つきの よる。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e18", 18, "つきの よる", "月夜", "夜 · 团圆",
            "つ", "つ", StageScene.NIGHT_SKY, StageFx.FIREFLY,
            listOf(
                line("つきが まんまる！おだんご みたい。", "つきが まんまる！おだんご みたい。", "Tsukiga manmaru! odango mitai.", "月亮圆圆的！像团子。"),
                line("つきの 光で、道が 見えるね。", "つきの ひかりで、みちが みえるね。", "Tsukino hikaride, michiga mierune.", "月光照亮了路。"),
                line("おつきさま、ついて くるみたい。", "おつきさま、ついて くるみたい。", "Otsukisama, tsuite kurumitai.", "月亮好像在跟着我们。"),
                line("つきの うさぎ、見つけた？", "つきの うさぎ、みつけた？", "Tsukino usagi, mitsuketa?", "找到月兔了吗？"),
                line("おうちに 帰ろ。また あした 見よう。", "おうちに かえろ。また あした みよう。", "Ouchini kaero. mata ashita miyou.", "回家吧，明天再看。"),
            ),
            listOf("cheer", "think", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("つ", "に", "な", "て"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("へび", "にく", "つき", "はな"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "てを つないで。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e19", 19, "てを つないで", "牵着手", "马路 · 安全",
            "て", "て", StageScene.RAIN_STREET, StageFx.WIND,
            listOf(
                line("みちを わたる とき、てを つなごう。", "みちを わたる とき、てを つなごう。", "Michio wataru toki, teo tsunagou.", "过马路时要牵手。"),
                line("みぎ、ひだり、みぎ。よく 見て。", "みぎ、ひだり、みぎ。よく みて。", "Migi, hidari, migi. yoku mite.", "右、左、右。要看清。"),
                line("てを つなぐと、あったかいね。", "てを つなぐと、あったかいね。", "Teo tsunaguto, attakaine.", "牵着手好暖和。"),
                line("あおでも、すぐ わたらない。", "あおでも、すぐ わたらない。", "Aodemo, sugu wataranai.", "绿灯也要确认再走。"),
                line("てを つなぐと、こわくない。", "てを つなぐと、こわくない。", "Teo tsunaguto, kowakunai.", "牵着手就不怕了。"),
            ),
            listOf("think", "think", "happy", "cheer", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("て", "み", "ふ", "ち"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("め", "て", "ちず", "もり"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "とりの こえ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e20", 20, "とりの こえ", "鸟的歌声", "晨间 · 倾听",
            "と", "と", StageScene.PARK, StageFx.PETALS,
            listOf(
                line("とりの こえで、目が さめた。", "とりの こえで、めが さめた。", "Torino koede, mega sameta.", "被鸟叫声叫醒了。"),
                line("なんて ないてるの？", "なんて ないてるの？", "Nante naiteruno?", "它在叫什么呢？"),
                line("とりが 木の えだに とまった！", "とりが きの えだに とまった！", "Toriga kino edani tomatta!", "鸟停在树枝上了！"),
                line("しずかに、見て みよう。", "しずかに、みて みよう。", "Shizukani, mite miyou.", "安静地看着吧。"),
                line("とりは、うたを うたってるのかな。", "とりは、うたを うたってるのかな。", "Toriha, utao utatterunokana.", "鸟是在唱歌吗？"),
            ),
            listOf("happy", "think", "surprise", "cheer", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("と", "ら", "よ", "て"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("なつ", "むし", "とり", "ろく"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "なつの おまつり。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e21", 21, "なつの おまつり", "夏日祭", "祭典 · 热闹",
            "な", "な", StageScene.FESTIVAL, StageFx.SPARKS,
            listOf(
                line("なつまつり、はじまった！", "なつまつり、はじまった！", "Natsumatsuri, hajimatta!", "夏日祭开始了！"),
                line("ゆかた、にあう？", "ゆかた、にあう？", "Yukata, niau?", "浴衣合适吗？"),
                line("りんごあめ、おいしい！", "りんごあめ、おいしい！", "Ringoame, oishii!", "苹果糖真好吃！"),
                line("わ！おめんが いっぱい。", "わ！おめんが いっぱい。", "Wa! omenga ippai.", "哇！好多面具。"),
                line("なつは、たのしい ことで いっぱい。", "なつは、たのしい ことで いっぱい。", "Natsuha, tanoshii kotode ippai.", "夏天全是开心的事。"),
            ),
            listOf("cheer", "shy", "happy", "surprise", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ぬ", "の", "ほ", "な"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ふね", "たまご", "なつ", "やま"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "にくを めぐって。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e22", 22, "にくを めぐって", "肉的争夺", "野餐 · 分享",
            "に", "に", StageScene.PARK, StageFx.PETALS,
            listOf(
                line("にく、やけた！いい におい。", "にく、やけた！いい におい。", "Niku, yaketa! ii nioi.", "肉烤好了！好香。"),
                line("あっ！いぬが にくを 見てる。", "あっ！いぬが にくを みてる。", "A! inuga nikuo miteru.", "啊！小狗盯着肉。"),
                line("にくは、やいてから たべようね。", "にくは、やいてから たべようね。", "Nikuha, yaitekara tabeyoune.", "肉要烤熟再吃。"),
                line("はんぶんこ したら、うれしいね。", "はんぶんこ したら、うれしいね。", "Hanbunko shitara, ureshiine.", "分一半大家都开心。"),
                line("にくも、なかよく たべると おいしい。", "にくも、なかよく たべると おいしい。", "Nikumo, nakayoku taberuto oishii.", "和和气气吃肉更香。"),
            ),
            listOf("cheer", "surprise", "think", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("に", "せ", "や", "た"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("たまご", "みず", "もり", "にく"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ぬまの さき。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e23", 23, "ぬまの さき", "沼泽那边", "探险 · 谨慎",
            "ぬ", "ぬ", StageScene.FOREST, StageFx.BUBBLE,
            listOf(
                line("ぬまは、ぐちゃぐちゃ してる。", "ぬまは、ぐちゃぐちゃ してる。", "Numaha, guchagucha shiteru.", "沼泽软塌塌的。"),
                line("ぬまに 足を いれないで。", "ぬまに あしを いれないで。", "Numani ashio irenaide.", "别把脚伸进沼泽。"),
                line("かえるが、ぬまから 出た！", "かえるが、ぬまから でた！", "Kaeruga, numakara deta!", "青蛙从沼泽里跳出来！"),
                line("ぬまの さきに、ひろい 野原が あるよ。", "ぬまの さきに、ひろい のはらが あるよ。", "Numano sakini, hiroi noharaga aruyo.", "沼泽那边有片开阔的原野。"),
                line("こわい ところも、みんなで 行けば たのしい。", "こわい ところも、みんなで いけば たのしい。", "Kowai tokoromo, minnade ikeba tanoshii.", "可怕的地方，大家一起就变好玩。"),
            ),
            listOf("think", "think", "surprise", "cheer", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ぬ", "に", "り", "か"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("くつ", "へび", "ぬま", "るす"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ねこの ばしょ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e24", 24, "ねこの ばしょ", "猫的位置", "猫 · 温柔",
            "ね", "ね", StageScene.ROOM, StageFx.MAGIC,
            listOf(
                line("ねこは、いつも おなじ ばしょで ねてる。", "ねこは、いつも おなじ ばしょで ねてる。", "Nekoha, itsumo onaji bashode neteru.", "猫总在同一个地方睡。"),
                line("ねこの となり、あったかい。", "ねこの となり、あったかい。", "Nekono tonari, attakai.", "猫旁边好暖和。"),
                line("ねこに さわると、ゴロゴロ いう。", "ねこに さわると、ゴロゴロ いう。", "Nekoni sawaruto, gorogoro iu.", "摸猫它会咕噜咕噜。"),
                line("ねこは しずかで、いちばん いい 友だち。", "ねこは しずかで、いちばん いい ともだち。", "Nekoha shizukade, ichiban ii tomodachi.", "猫安静，是最好的朋友。"),
                line("ね、また いっしょに すわろう。", "ね、また いっしょに すわろう。", "Ne, mata isshoni suwarou.", "嘿，下次再一起坐吧。"),
            ),
            listOf("think", "happy", "think", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ね", "み", "ち", "か"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("まど", "えき", "りんご", "ねこ"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "のりで おにぎり。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e25", 25, "のりで おにぎり", "海苔饭团", "手作 · 认真",
            "の", "の", StageScene.KITCHEN, StageFx.STEAM,
            listOf(
                line("のりで ごはんを まいてみよう。", "のりで ごはんを まいてみよう。", "Noride gohano maitemiyou.", "用海苔把饭包起来。"),
                line("かたち、うまく ならない…", "かたち、うまく ならない…", "Katachi, umaku naranai…", "形状做不好……"),
                line("のりが やぶれた！", "のりが やぶれた！", "Noriga yabureta!", "海苔破了！"),
                line("ゆっくり、やさしく まけば いい。", "ゆっくり、やさしく まけば いい。", "Yukkuri, yasashiku makeba ii.", "慢慢温柔地包就好。"),
                line("できた！のりの おにぎり、じまん！", "できた！のりの おにぎり、じまん！", "Dekita! norino onigiri, jiman!", "做好了！海苔饭团我最骄傲。"),
            ),
            listOf("cheer", "think", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("に", "ぬ", "き", "の"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ろく", "つき", "たまご", "のり"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "はなを あげる。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e26", 26, "はなを あげる", "送花", "花店 · 体贴",
            "は", "は", StageScene.SHOP, StageFx.PETALS,
            listOf(
                line("はな、きれいに さいてるね。", "はな、きれいに さいてるね。", "Hana, kireini saiterune.", "花开得真好看。"),
                line("だれに あげようかな？", "だれに あげようかな？", "Dareni ageyoukana?", "要送给谁呢？"),
                line("はなを えらぶ とき、においも たしかめる。", "はなを えらぶ とき、においも たしかめる。", "Hanao erabu toki, nioimo tashikameru.", "选花时也闻闻香味。"),
                line("ありがとう…って、ありがとう。", "ありがとう…って、ありがとう。", "Arigatou…tte, arigatou.", "谢谢……这句谢谢是回你的。"),
                line("はなを あげると、こっちも あったかくなる。", "はなを あげると、こっちも あったかくなる。", "Hanao ageruto, kocchimo attakakunaru.", "送花给别人，自己也暖暖的。"),
            ),
            listOf("cheer", "think", "happy", "shy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("を", "あ", "は", "つ"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ゆき", "はな", "のり", "せかい"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ひこうきの おと。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e27", 27, "ひこうきの 音", "飞机的声音", "机场 · 向往",
            "ひ", "ひ", StageScene.AIRPORT, StageFx.WIND,
            listOf(
                line("ひこうきの 音、すごいね。", "ひこうきの おと、すごいね。", "Hikoukino oto, sugoine.", "飞机的声音好大。"),
                line("ひこうきが そらに のぼった！", "ひこうきが そらに のぼった！", "Hikoukiga sorani nobotta!", "飞机升空了！"),
                line("ひこうきは、どこへ 行くのかな。", "ひこうきは、どこへ いくのかな。", "Hikoukiha, dokohe ikunokana.", "飞机要飞去哪里呢。"),
                line("ずっと むこうの 国まで 行くんだよ。", "ずっと むこうの くにまで いくんだよ。", "Zutto mukouno kunimade ikundayo.", "要飞到很远很远的国家。"),
                line("いつか、ひこうきで 出かける 日を ねがう。", "いつか、ひこうきで でかける ひを ねがう。", "Itsuka, hikoukide dekakeru hio negau.", "盼着坐飞机出门的那一天。"),
            ),
            listOf("surprise", "cheer", "think", "happy", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("れ", "ひ", "た", "み"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("りんご", "たまご", "こま", "ひこうき"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ふねの うえで。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e28", 28, "ふねの うえで", "船上", "港口 · 起伏",
            "ふ", "ふ", StageScene.PORT, StageFx.BUBBLE,
            listOf(
                line("ふねに のったら、ゆらゆら する。", "ふねに のったら、ゆらゆら する。", "Funeni nottara, yurayura suru.", "上了船摇摇晃晃。"),
                line("ふねの かぜ、きもちいい！", "ふねの かぜ、きもちいい！", "Funeno kaze, kimochiii!", "船上的风好舒服！"),
                line("かもめが、ふねを おいかけて くる。", "かもめが、ふねを おいかけて くる。", "Kamomega, funeo oikakete kuru.", "海鸥追着船飞。"),
                line("ふねの うえは、下が こわい…でも たのしい。", "ふねの うえは、したが こわい…でも たのしい。", "Funeno ueha, shitaga kowai…demo tanoshii.", "船上往下看有点怕，但好玩。"),
                line("ふねが とまったら、また たんけん だ。", "ふねが とまったら、また たんけん だ。", "Funega tomattara, mata tanken da.", "靠岸又是新的探险。"),
            ),
            listOf("cheer", "think", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ふ", "ひ", "な", "ま"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("やま", "そら", "ふね", "むし"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "へびの へや。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e29", 29, "へびの へや", "蛇的房间", "动物园 · 好奇",
            "へ", "へ", StageScene.ZOO, StageFx.SPARKS,
            listOf(
                line("へびが とぐろを まいてる…", "へびが とぐろを まいてる…", "Hebiga toguroo maiteru…", "蛇盘成一团……"),
                line("へびの からだ、ながいね。", "へびの からだ、ながいね。", "Hebino karada, nagaine.", "蛇的身体好长。"),
                line("へびは ようい に 動く。", "へびは ようい に うごく。", "Hebiha youi ni ugoku.", "蛇动起来很安静。"),
                line("もっと ちかくで 見たいな…でも こわい。", "もっと ちかくで みたいな…でも こわい。", "Motto chikakude mitaina…demo kowai.", "想再靠近看……但有点怕。"),
                line("へびも、こわがってるのかもね。", "へびも、こわがってるのかもね。", "Hebimo, kowagatterunokamone.", "蛇可能也怕我们。"),
            ),
            listOf("surprise", "think", "think", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("む", "て", "へ", "や"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("へび", "ほん", "せかい", "いぬ"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ほしの みえる よる。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e30", 30, "ほしの 見える 夜", "看得见星星的夜", "观星 · 数数",
            "ほ", "ほ", StageScene.NIGHT_SKY, StageFx.FIREFLY,
            listOf(
                line("ほしが、こんなに たくさん！", "ほしが、こんなに たくさん！", "Hoshiga, konnani takusan!", "星星这么多！"),
                line("ひとつ、ふたつ…かぞえきれない。", "ひとつ、ふたつ…かぞえきれない。", "Hitotsu, futatsu…kazoekirenai.", "一颗、两颗……数不完。"),
                line("ほしが またたく 音、きこえる？", "ほしが またたく おと、きこえる？", "Hoshiga matataku oto, kikoeru?", "听得见星星闪烁的声音吗？"),
                line("ほしに なまえを つけたいな。", "ほしに なまえを つけたいな。", "Hoshini namaeo tsuketaina.", "想给星星起名字。"),
                line("ほしは、あしたも まってて くれる。", "ほしは、あしたも まってて くれる。", "Hoshiha, ashitamo mattete kureru.", "星星明天也会等着我们。"),
            ),
            listOf("cheer", "think", "happy", "cheer", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ほ", "て", "ま", "ろ"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("みず", "こま", "ほし", "せかい"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "まどの むこう。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e31", 31, "まどの むこう", "窗户的另一边", "魔法 · 想象",
            "ま", "ま", StageScene.MAGIC, StageFx.MAGIC,
            listOf(
                line("まどから、ふしぎな 光が 見える。", "まどから、ふしぎな ひかりが みえる。", "Madokara, fushigina hikariga mieru.", "从窗户里能看见奇怪的光。"),
                line("まどを あけたら、ちがう 世界！", "まどを あけたら、ちがう せかい！", "Madoo aketara, chigau sekai!", "打开窗户是另一个世界！"),
                line("まほうの じゅもん、となえよう。", "まほうの じゅもん、となえよう。", "Mahouno jumon, tonaeyou.", "念出魔法咒语吧。"),
                line("きらきら！へんしん するよ。", "きらきら！へんしん するよ。", "Kirakira! henshin suruyo.", "闪闪发光！要变身了。"),
                line("まどは、いつも ゆめへ つづいてる。", "まどは、いつも ゆめへ つづいてる。", "Madoha, itsumo yumehe tsuzuiteru.", "窗总是通向梦。"),
            ),
            listOf("think", "cheer", "surprise", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("て", "ま", "む", "つ"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("けむり", "まど", "みずをのむ", "め"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "みずの おと。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e32", 32, "みずの 音", "水的声音", "日常 · 感激",
            "み", "み", StageScene.KITCHEN, StageFx.STEAM,
            listOf(
                line("みずの 音、しずかで いいね。", "みずの おと、しずかで いいね。", "Mizuno oto, shizukade iine.", "水声安静舒服。"),
                line("みずを のむと、ほっと する。", "みずを のむと、ほっと する。", "Mizuo nomuto, hotto suru.", "喝水让人松一口气。"),
                line("はなにも、みずを あげよう。", "はなにも、みずを あげよう。", "Hananimo, mizuo ageyou.", "也给花浇点水。"),
                line("みずは、どこから 来るの？", "みずは、どこから くるの？", "Mizuha, dokokara kuruno?", "水是从哪里来的？"),
                line("みずの あじを たしかめると、おいしい？", "みずの あじを たしかめると、おいしい？", "Mizuno ajio tashikameruto, oishii?", "尝过水的味道才好喝吗？"),
            ),
            listOf("think", "cheer", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("と", "え", "を", "み"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("みず", "るす", "あさ", "さくら"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "むしの ふしぎ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e33", 33, "むしの ふしぎ", "虫子的神奇", "自然 · 观察",
            "む", "む", StageScene.FOREST, StageFx.SPARKS,
            listOf(
                line("むしが はっぱの うえに いる！", "むしが はっぱの うえに いる！", "Mushiga happano ueni iru!", "虫子趴在叶子上！"),
                line("むしは どこを あるくのかな。", "むしは どこを あるくのかな。", "Mushiha dokoo arukunokana.", "虫子要走到哪里去。"),
                line("むしを つかまえたい…でも やさしく。", "むしを つかまえたい…でも やさしく。", "Mushio tsukamaetai…demo yasashiku.", "想抓虫子……但要温柔。"),
                line("むしが とんだ！おいかけよう。", "むしが とんだ！おいかけよう。", "Mushiga tonda! oikakeyou.", "虫子飞了！追上去。"),
                line("むしは、ちいさくても すごいね。", "むしは、ちいさくても すごいね。", "Mushiha, chiisakutemo sugoine.", "虫子虽小也很厉害。"),
            ),
            listOf("cheer", "surprise", "think", "happy", "think"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("あ", "む", "と", "せ"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("つき", "むし", "りんご", "えき"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "めの たいそう。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e34", 34, "めの たいそう", "眼睛体操", "护眼 · 习惯",
            "め", "め", StageScene.ROOM, StageFx.MAGIC,
            listOf(
                line("つかれた ときは、めを やすめよう。", "つかれた ときは、めを やすめよう。", "Tsukareta tokiha, meo yasumeyou.", "累了就让眼睛休息。"),
                line("めを とじて、すうっと いきを。", "めを とじて、すうっと いきを。", "Meo tojite, suutto ikio.", "闭上眼睛深深呼吸。"),
                line("めを あけると、まわりが 明るい！", "めを あけると、まわりが あかるい！", "Meo akeruto, mawariga akarui!", "睁开眼周围亮亮的！"),
                line("みぎ、ひだり、うえ、した。", "みぎ、ひだり、うえ、した。", "Migi, hidari, ue, shita.", "右、左、上、下。"),
                line("めは だいじ。たいせつに しよう。", "めは だいじ。たいせつに しよう。", "Meha daiji. taisetsuni shiyou.", "眼睛很重要，要好好保护。"),
            ),
            listOf("think", "cheer", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("む", "の", "ね", "め"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("かさ", "へび", "いぬ", "め"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "もりの なかで。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e35", 35, "もりの なかで", "森林里", "森林 · 方向感",
            "も", "も", StageScene.FOREST, StageFx.WIND,
            listOf(
                line("もりの なか、道が わからない。", "もりの なか、みちが わからない。", "Morino naka, michiga wakaranai.", "森林里分不清路。"),
                line("木が たくさん、まわりが おなじに 見える。", "きが たくさん、まわりが おなじに みえる。", "Kiga takusan, mawariga onajini mieru.", "树太多，四周看起来都一样。"),
                line("あっ！さっきの 木だ！", "あっ！さっきの きだ！", "A! sakkino kida!", "啊！是刚才那棵树！"),
                line("しるしを つけて おいて、よかった。", "しるしを つけて おいて、よかった。", "Shirushio tsukete oite, yokatta.", "做了记号太好了。"),
                line("もりは ひろい。でも こわくない。", "もりは ひろい。でも こわくない。", "Moriha hiroi. demo kowakunai.", "森林很大，但不可怕。"),
            ),
            listOf("think", "think", "surprise", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("も", "つ", "わ", "ら"), 0, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("よる", "もり", "みずをのむ", "あさ"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "やまの てっぺん。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e36", 36, "やまの てっぺん", "山顶", "远足 · 坚持",
            "や", "や", StageScene.MOUNTAIN, StageFx.WIND,
            listOf(
                line("やまの うえまで、あと 少し！", "やまの うえまで、あと すこし！", "Yamano uemade, ato sukoshi!", "到山顶只差一点了！"),
                line("ふう…つかれた。すこし やすもう。", "ふう…つかれた。すこし やすもう。", "Fuu…tsukareta. sukoshi yasumou.", "呼……好累，休息一下。"),
                line("やまの うえで、おにぎり 食べよう。", "やまの うえで、おにぎり たべよう。", "Yamano uede, onigiri tabeyou.", "到山顶吃饭团吧。"),
                line("とどいた！やまの てっぺん！", "とどいた！やまの てっぺん！", "Todoita! yamano teppen!", "到了！山顶！"),
                line("がんばれば、やまも のぼれるね。", "がんばれば、やまも のぼれるね。", "Ganbareba, yamamo noborerune.", "努力的话山也能爬上去。"),
            ),
            listOf("cheer", "think", "think", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("い", "け", "あ", "や"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("やま", "らくだ", "あさ", "ほん"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "はじめての ゆき。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e37", 37, "はじめての ゆき", "初雪", "雪 · 兴奋",
            "ゆ", "ゆ", StageScene.SNOW, StageFx.SNOWFX,
            listOf(
                line("ゆきだ！ゆきが ふってる！", "ゆきだ！ゆきが ふってる！", "Yukida! yukiga futteru!", "下雪了！雪在飘！"),
                line("ゆきを 手で うけとめてみた。", "ゆきを てで うけとめてみた。", "Yukio tede uketometemita.", "用手接雪花看看。"),
                line("すぐ とけちゃった…つめたい。", "すぐ とけちゃった…つめたい。", "Sugu tokechatta…tsumetai.", "马上就融了……好凉。"),
                line("ゆきだるま、つくれる？", "ゆきだるま、つくれる？", "Yukidaruma, tsukureru?", "能堆雪人吗？"),
                line("ゆきの 日は、しろい 世界だね。", "ゆきの ひは、しろい せかいだね。", "Yukino hiha, shiroi sekaidane.", "下雪天是白色的世界。"),
            ),
            listOf("surprise", "cheer", "happy", "shy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("つ", "た", "め", "ゆ"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ゆき", "せかい", "て", "ろく"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "よるの さんぽ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e38", 38, "よるの さんぽ", "夜晚散步", "夜 · 安心",
            "よ", "よ", StageScene.NIGHT_SKY, StageFx.FIREFLY,
            listOf(
                line("よるの さんぽ、ちょっと どきどき。", "よるの さんぽ、ちょっと どきどき。", "Yoruno sanpo, chotto dokidoki.", "夜路散步有点心跳。"),
                line("よるは しずかで、こえが ひびく。", "よるは しずかで、こえが ひびく。", "Yoruha shizukade, koega hibiku.", "夜里很静，声音会回响。"),
                line("ほたるが ひかってる！", "ほたるが ひかってる！", "Hotaruga hikatteru!", "萤火虫在发光！"),
                line("よるの 空気、つめたいね。", "よるの くうき、つめたいね。", "Yoruno kuuki, tsumetaine.", "夜里的空气好凉。"),
                line("よるも、あかるい 心で あるこう。", "よるも、あかるい こころで あるこう。", "Yorumo, akarui kokorode arukou.", "夜里也带着明亮的心走。"),
            ),
            listOf("think", "cheer", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("ら", "わ", "よ", "れ"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("よる", "め", "つき", "ちず"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "らくだの せなか。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e39", 39, "らくだの せなか", "骆驼的背上", "动物园 · 高度",
            "ら", "ら", StageScene.ZOO, StageFx.SPARKS,
            listOf(
                line("らくだの せなか、ぼこぼこ！", "らくだの せなか、ぼこぼこ！", "Rakudano senaka, bokoboko!", "骆驼的背上凹凸不平！"),
                line("らくだは、さばくで あるくのが とくい。", "らくだは、さばくで あるくのが とくい。", "Rakudaha, sabakude arukunoga tokui.", "骆驼擅长在沙漠走。"),
                line("らくだに のせて もらえる？", "らくだに のせて もらえる？", "Rakudani nosete moraeru?", "能让骆驼载我吗？"),
                line("たかい！らくだの 目、やさしい。", "たかい！らくだの め、やさしい。", "Takai! rakudano me, yasashii.", "好高！骆驼的眼睛很温柔。"),
                line("らくだは、ゆっくり あるくね。", "らくだは、ゆっくり あるくね。", "Rakudaha, yukkuri arukune.", "骆驼走得好慢。"),
            ),
            listOf("cheer", "surprise", "think", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("な", "く", "の", "ら"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("えき", "らくだ", "ほん", "こま"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "りんごを わける。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e40", 40, "りんごを わける", "分苹果", "分享 · 公平",
            "り", "り", StageScene.KITCHEN, StageFx.SPARKS,
            listOf(
                line("りんごが ひとつ だけ。", "りんごが ひとつ だけ。", "Ringoga hitotsu dake.", "只有一个苹果。"),
                line("りんごを はんぶんこ しよう。", "りんごを はんぶんこ しよう。", "Ringoo hanbunko shiyou.", "把苹果分一半吧。"),
                line("りんごは、かわを むくと たべやすい。", "りんごは、かわを むくと たべやすい。", "Ringoha, kawao mukuto tabeyasui.", "削皮更好吃。"),
                line("おおきい ほう、あげるね。", "おおきい ほう、あげるね。", "Ookii hou, agerune.", "大的那半给你。"),
                line("りんごは、わけると あまい。", "りんごは、わけると あまい。", "Ringoha, wakeruto amai.", "苹果分着吃更甜。"),
            ),
            listOf("cheer", "think", "happy", "cheer", "happy"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("あ", "ゆ", "と", "り"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("れんが", "りんご", "くつ", "やま"), 1, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "るすの いえ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e41", 41, "るすの いえ", "主人不在家", "邻里 · 体贴",
            "る", "る", StageScene.SHOP, StageFx.MAGIC,
            listOf(
                line("おとなりは、るすの ようだ。", "おとなりは、るすの ようだ。", "Otonariha, rusuno youda.", "隔壁好像没人在家。"),
                line("るすの とき、どう すれば いい？", "るすの とき、どう すれば いい？", "Rusuno toki, dou sureba ii?", "不在家时该怎么办？"),
                line("メモを おいて おこう。", "メモを おいて おこう。", "Memoo oite okou.", "留张便条吧。"),
                line("「るすの あいだ、おみずを あげました」", "「るすの あいだ、おみずを あげました」", "Rusuno aida, omizuo agemashita", "“您不在时我给您浇了水。”"),
                line("るすでも、だれかが 気づいて くれる。", "るすでも、だれかが きづいて くれる。", "Rusudemo, darekaga kizuite kureru.", "就算不在，也有人惦记着。"),
            ),
            listOf("think", "think", "happy", "cheer", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("き", "に", "し", "る"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("とり", "たまご", "やま", "るす"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "れんがの かべ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e42", 42, "れんがの かべ", "砖墙", "建造 · 耐心",
            "れ", "れ", StageScene.STATION, StageFx.WIND,
            listOf(
                line("れんがの かべ、ずっと つづいてる。", "れんがの かべ、ずっと つづいてる。", "Rengano kabe, zutto tsuzuiteru.", "砖墙一直延伸。"),
                line("れんがを ひとつずつ、のせていく。", "れんがを ひとつずつ、のせていく。", "Rengao hitotsuzutsu, noseteiku.", "一块一块往上码。"),
                line("れんがは、おもい！", "れんがは、おもい！", "Rengaha, omoi!", "砖好重！"),
                line("ゆっくり のせれば、かべは くずれない。", "ゆっくり のせれば、かべは くずれない。", "Yukkuri nosereba, kabeha kuzurenai.", "慢慢放墙就不倒。"),
                line("れんがを つみかさねて、いえを つくる。", "れんがを つみかさねて、いえを つくる。", "Rengao tsumikasanete, ieo tsukuru.", "砖一层层堆成房子。"),
            ),
            listOf("think", "cheer", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("へ", "れ", "ふ", "み"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("あさ", "はな", "ゆき", "れんが"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ろくの こねこ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e43", 43, "ろくの こねこ", "六只小猫", "数数 · 照顾",
            "ろ", "ろ", StageScene.ROOM, StageFx.PETALS,
            listOf(
                line("こねこが、ろく ひき いる！", "こねこが、ろく ひき いる！", "Konekoga, roku hiki iru!", "有六只小猫！"),
                line("いち、に、さん、し、ご、ろく。", "いち、に、さん、し、ご、ろく。", "Ichi, ni, san, shi, go, roku.", "一、二、三、四、五、六。"),
                line("ろく ひき みんな、おなか すいてる？", "ろく ひき みんな、おなか すいてる？", "Roku hiki minna, onaka suiteru?", "六只都饿了吗？"),
                line("ミルクを わけて あげよう。", "ミルクを わけて あげよう。", "Mirukuo wakete ageyou.", "分点牛奶给它们。"),
                line("ろく ひき そろって、ねた。かわいい！", "ろく ひき そろって、ねた。かわいい！", "Roku hiki sorotte, neta. kawaii!", "六只一起睡着，好可爱！"),
            ),
            listOf("surprise", "cheer", "think", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("い", "む", "へ", "ろ"), 3, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ゆき", "のり", "ろく", "すし"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "わにの まえで。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e44", 44, "わにの まえで", "在鳄鱼面前", "动物园 · 又怕又好奇",
            "わ", "わ", StageScene.ZOO, StageFx.SPARKS,
            listOf(
                line("わにが こっちを 見てる…", "わにが こっちを みてる…", "Waniga kocchio miteru…", "鳄鱼正朝这边看……"),
                line("わにの くち、おおきいね！", "わにの くち、おおきいね！", "Wanino kuchi, ookiine!", "鳄鱼的嘴巴好大！"),
                line("だいじょうぶ、おりの なかだよ。", "だいじょうぶ、おりの なかだよ。", "Daijoubu, orino nakadayo.", "没事，它在笼子里。"),
                line("わにが うごいた！こわい！", "わにが うごいた！こわい！", "Waniga ugoita! kowai!", "鳄鱼动了！好可怕！"),
                line("わにも、おひるね したいんだね。", "わにも、おひるね したいんだね。", "Wanimo, ohirune shitaindane.", "鳄鱼也想睡午觉吧。"),
            ),
            listOf("think", "think", "happy", "surprise", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("そ", "ゆ", "わ", "い"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ひこうき", "はな", "わに", "あさ"), 2, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "みずを のむ。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e45", 45, "みずを のむ", "喝水", "助词 · 动作",
            "を", "を", StageScene.KITCHEN, StageFx.BUBBLE,
            listOf(
                line("「みずを のむ」って、どういう こと？", "「みずを のむ」って、どういう こと？", "Mizuo nomu tte, douiu koto?", "“喝水”是什么意思？"),
                line("みずを コップに 入れて、のむ。", "みずを コップに いれて、のむ。", "Mizuo koppuni irete, nomu.", "把水倒进杯子再喝。"),
                line("「を」は、うごきの めあてを しめす。", "「を」は、うごきの めあてを しめす。", "O ha, ugokino meateo shimesu.", "「を」表示动作的对象。"),
                line("ごくごく…おいしい！", "ごくごく…おいしい！", "Gokugoku…oishii!", "咕嘟咕嘟……好喝！"),
                line("みずを のむ と、げんきが 出る。", "みずを のむ と、げんきが でる。", "Mizuo nomu to, genkiga deru.", "喝水就有精神了。"),
            ),
            listOf("think", "cheer", "happy", "think", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("に", "な", "を", "た"), 2, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("のり", "らくだ", "れんが", "みずをのむ"), 3, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "ほんの なか。", "接着看下一集，看看会发生什么。",
        ),
        TheaterEpisode(
            "e46", 46, "ほんの なか", "书里", "图书馆 · 另一个世界",
            "ん", "ん", StageScene.LIBRARY, StageFx.SPARKS,
            listOf(
                line("この ほん、すごい はっけん！", "この ほん、すごい はっけん！", "Kono hon, sugoi hakken!", "这本书是重大发现！"),
                line("ほんの なかは、べつの 世界。", "ほんの なかは、べつの せかい。", "Honno nakaha, betsuno sekai.", "书里是另一个世界。"),
                line("しーっ、しずかに 読もう。", "しーっ、しずかに よもう。", "Shii, shizukani yomou.", "嘘——安静地读。"),
                line("ほんを 読むと、いっぱい 人が 出てくる。", "ほんを よむと、いっぱい ひとが でてくる。", "Hono yomuto, ippai hitoga detekuru.", "读书会遇见好多人。"),
                line("ほんは、いつでも あたらしい 友だち。", "ほんは、いつでも あたらしい ともだち。", "Honha, itsudemo atarashii tomodachi.", "书永远是新的朋友。"),
            ),
            listOf("cheer", "think", "surprise", "happy", "cheer"),
            listOf(
                quiz("いまの 音は、どの 字？", "刚才读的是哪个字？", listOf("め", "ん", "の", "た"), 1, "もう 一度 聞いて、字を さがそう。", "再听一次，找找这个字。"),
                quiz("この 話の ことばは どれ？", "这一话学会的词是哪个？", listOf("ほん", "にく", "め", "て"), 0, "台詞の 中を 思い出そう。", "回想一下台词里的那个词。"),
            ),
            "また あさの こうもんで。", "接着看下一集，看看会发生什么。",
        ),
    )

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
