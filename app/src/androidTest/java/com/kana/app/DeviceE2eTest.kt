package com.kana.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.kana.app.core.AppInfo
import com.kana.app.core.Backup
import com.kana.app.core.CardState
import com.kana.app.core.CrashLog
import com.kana.app.core.KanaUnit
import com.kana.app.core.KanjiUnit
import com.kana.app.core.N5Sentences
import com.kana.app.core.N5Words
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.data.BackupIo
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.KanjiRepository
import com.kana.app.data.Repo
import com.kana.app.data.PackStore
import com.kana.app.data.Speaker
import com.kana.app.ui.KanaMotion
import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真机 E2E（Redmi Note 8 Pro / Android 11 / 1080×2340@440dpi）。
 *
 * 与 Robolectric 版的差别：这里是真实 GPU 渲染、真实触摸注入、真实系统 TTS 与真实
 * launcher 资源解析，用于补上「软件光栅 + 空 TTS」无法覆盖的那一段。
 *
 * 运行前提：设备已授权 USB 调试；`adb install` 主包与 test 包后
 * `adb shell am instrument -w com.kana.app.debug.test/androidx.test.runner.AndroidJUnitRunner`
 */
@RunWith(AndroidJUnit4::class)
class DeviceE2eTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val units: List<KanaUnit> get() = ContentRepository.load(ctx)
    private val kanaChars: Set<String> by lazy { units.map { it.ch }.toSet() }
    private val kanji: List<KanjiUnit> get() = KanjiRepository.load(ctx)

    private fun repo() = Repo(KanaDb(ctx))

    /**
     * 角色（KanaActor）是无限帧动画：动效开启时 Compose 主时钟永不 idle，`waitForIdle()` 会一直阻塞。
     * 用例默认先把「减少动画」与同意标记落库，并把进程内 [KanaMotion.reduceMotion] 置真（规则拉起的
     * Activity 可能在本方法前已完成首帧，落库要等重建才会被 AppRoot 读到，因此同时改内存态立即停动画）。
     * 这里**不要**在 @Before 里调用 scenario.recreate()：Activity 虽已由规则拉起，但在 MIUI 上重建会把
     * 新 Activity 顶到后台、始终不 resumed。唯一要验证动效开关本身的 device_13 另行冻结 [compose.mainClock]。
     */
    @Before
    fun settleWithMotionReduced() {
        repo().setSetting("reduce_motion", "1")
        repo().setSetting("consent_v1", "1")
        KanaMotion.reduceMotion = true
        compose.waitForIdle()
        val onConsent = compose.onAllNodesWithTag("consentAgree").fetchSemanticsNodes().isNotEmpty()
        if (onConsent) {
            compose.onNodeWithTag("consentCheck").performClick()
            compose.onNodeWithTag("consentAgree").performClick()
            compose.waitForIdle()
        }
    }

    @After
    fun restoreMotionPref() {
        repo().setSetting("reduce_motion", "1")
        repo().setSetting("consent_v1", "1")
        repo().setSetting("language", "system")
        KanaMotion.reduceMotion = true
        compose.mainClock.autoAdvance = true
    }

    private fun resetAndRestart() {
        repo().resetAll()
        // 告知页已由 @Before / device_11 覆盖，这里保持已同意状态，避免其它用例卡在闸门
        repo().setSetting("consent_v1", "1")
        repo().setSetting("reduce_motion", "1")
        // resetAll 不清 settings：上一个失败用例（如 device_20 切到 English）可能把 language 留在 en，
        // 残留语言会让下一个用例在非系统语言上下文里重建，故每个用例都回到系统语言，避免用例间污染。
        repo().setSetting("language", "system")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
    }

    private fun matcherStartingWith(prefix: String) = SemanticsMatcher("startWith:$prefix") { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(prefix) } == true
    }

    private fun matcherExact(text: String) = SemanticsMatcher("exact:$text") { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    private fun learnedText(): String? = compose.onAllNodes(matcherStartingWith("已学"))
        .fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun currentKanaChar(): String? = compose.onAllNodes(
        SemanticsMatcher("kana") { n ->
            n.config.getOrNull(SemanticsProperties.Text)
                ?.any { it.text.length == 1 && kanaChars.contains(it.text) } == true
        },
    ).fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun existsText(text: String): Boolean =
        compose.onAllNodes(matcherExact(text)).fetchSemanticsNodes().isNotEmpty()

    /** 读节点（未合并树，含子节点）的可见文字 */
    private fun nodeText(tag: String): String {
        val root = runCatching { compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode() }.getOrNull()
            ?: error("找不到节点 $tag")
        fun collect(n: SemanticsNode): List<String> {
            val own = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
            return own + n.children.flatMap { collect(it) }
        }
        return collect(root).joinToString("")
    }

    private fun currentWriteChar(): String? {
        val n = compose.onAllNodes(matcherStartingWith("描写「"), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull() ?: return null
        val t = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: return null
        return t.removePrefix("描写「").removeSuffix("」")
    }

    private fun nextCard() {
        val last = compose.onAllNodes(matcherExact("完成本节"), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        compose.onNodeWithText(if (last) "完成本节" else "继续").performClick()
        compose.waitForIdle()
    }

    private fun drawGuide(unit: KanaUnit, reverseFirst: Boolean = false) {
        val node = compose.onNodeWithTag("write-canvas")
        val size = node.fetchSemanticsNode().size
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val s = minOf(w, h) / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f
        unit.strokes.forEachIndexed { idx, stroke ->
            val pts = stroke.map { Offset(ox + it.x * s, oy + it.y * s) }
            var sampled = pts.chunked((pts.size / 24).coerceAtLeast(1)).map { it.first() } + pts.last()
            // 第一笔反向画：笔数与引导一致（逐笔指错仅在笔数一致时给出），方向反向触发非 GOOD 提示
            if (reverseFirst && idx == 0) sampled = sampled.reversed()
            node.performTouchInput {
                down(sampled.first())
                sampled.drop(1).forEach { moveTo(it) }
                up()
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("已画 ${unit.strokes.size} 笔").assertIsDisplayed()
    }

    // ---------- 用例 ----------

    @Test
    fun device_01_home_renders_with_142_denominator() {
        compose.onNodeWithText("小新假名大冒险").assertIsDisplayed()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        assert(learnedText()?.contains("/142") == true) { "分母不是字数：${learnedText()}" }
        listOf("五十音图", "学习报告", "书写练习", "小游戏乐园", "小新假名大冒险", "家长设置").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun device_02_full_session_with_real_handwriting_ge_75() {
        resetAndRestart()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()

        var cards = 0
        var correct = 0
        var bestScore = -1
        while (cards < 40) {
            compose.waitForIdle()
            if (compose.onAllNodes(matcherExact("本节完成")).fetchSemanticsNodes().isNotEmpty()) break

            val writeCh = currentWriteChar()
            if (writeCh != null) {
                val unit = units.first { it.ch == writeCh }
                drawGuide(unit)
                compose.onNodeWithText("完成描写").performClick()
                compose.waitForIdle()
                val scoreText = compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes()
                    .firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text.orEmpty()
                Regex("评分 (\\d+) 分").find(scoreText)?.groupValues?.get(1)?.toInt()?.let {
                    if (it > bestScore) bestScore = it
                }
                cards++
                nextCard()
                continue
            }

            val ch = currentKanaChar()
            if (ch != null) {
                val unit = units.first { it.ch == ch }
                compose.onNodeWithText(unit.romaji, useUnmergedTree = true).performClick()
                compose.waitForIdle()
                if (compose.onAllNodes(matcherExact("过关！")).fetchSemanticsNodes().isNotEmpty()) correct++
                cards++
                nextCard()
                continue
            }
            break
        }

        assert(cards >= 4) { "真机会话卡数异常：$cards" }
        assert(bestScore >= 75) { "真机沿标准笔迹手绘得分 $bestScore < 75（触摸注入与坐标换算需复核）" }
        compose.onNodeWithText("本节完成").assertIsDisplayed()
        compose.onNodeWithText("回到首页").performClick()
        compose.waitForIdle()
        assert(learnedText()?.contains("已学 0/142") == false) { "真机进度未增长：${learnedText()}" }
        println("DEVICE session cards=$cards correct=$correct bestWriteScore=$bestScore")
    }

    @Test
    fun device_03_chart_stats_settings_navigation() {
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("平假名").assertIsDisplayed()
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ア").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("学习报告").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("记忆保持预测").assertIsDisplayed()
        compose.onNodeWithText("按行进度（清音 46）").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("6 个").performScrollTo().performClick()
        compose.waitForIdle()
        assert(repo().getSetting("new_limit", "") == "6") { "真机设置未落库" }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    @Test
    fun device_04_icon_and_pack_resources_resolve() {
        val res = ctx.resources
        val pkg = ctx.packageName
        val iconId = res.getIdentifier("ic_launcher", "mipmap", pkg)
        assert(iconId != 0) { "真机解析不到 ic_launcher" }
        val fg = res.getIdentifier("ic_launcher_foreground", "mipmap", pkg)
        val bg = res.getIdentifier("ic_launcher_background", "color", pkg)
        assert(fg != 0 && bg != 0) { "adaptive 图标层在真机上缺失" }
        assert(res.getColor(bg, null) == 0xFFFFD75E.toInt()) { "adaptive 背景色不是小新主题暖黄 #FFD75E" }
        val drawable = res.getDrawable(iconId, null)
        println("DEVICE icon intrinsic=${drawable.intrinsicWidth}x${drawable.intrinsicHeight} density=${res.displayMetrics.density}")

        val pack = ContentRepository.load(ctx)
        assert(pack.size == 142) { "真机内容包单元数 ${pack.size}" }
        assert(pack.sumOf { it.strokes.size } == 419) { "真机笔画总数异常" }
    }

    /** v0.5：内置 142 条离线日语发音（assets/tts 下 142 个 ogg）——真机 SoundPool 必须全部解码成功且发音命中 bundled */
    @Test
    fun device_05_bundled_tts_loads_all_142_and_speaks_offline() {
        val speaker = Speaker(ctx)
        assert(speaker.available) { "内置发音索引存在时 available 必须为 true" }
        assert(speaker.bundledCount == 142) { "内置发音条数 ${speaker.bundledCount} != 142" }
        assert(speaker.usingBundled) { "未走内置 SoundPool 路径" }
        val deadline = System.currentTimeMillis() + 20_000
        while (speaker.loadedCount < 142 && speaker.loadFailureCount == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(150)
        }
        println("DEVICE tts available=${speaker.available} bundled=${speaker.bundledCount} loaded=${speaker.loadedCount} failed=${speaker.loadFailureCount} usingBundled=${speaker.usingBundled}")
        assert(speaker.loadFailureCount == 0) { "SoundPool 解码失败 ${speaker.loadFailureCount} 条（Opus/ogg 兼容性问题）" }
        assert(speaker.loadedCount >= 142) { "SoundPool 仅加载 ${speaker.loadedCount}/142 条（20s 超时）" }

        speaker.speak("あ")
        assert(speaker.lastSource == "bundled") { "speak(あ) 未命中内置发音：${speaker.lastSource}" }
        // NFD 分解的 か + 浊点 应归一为 NFC 的 が 并命中内置资源
        val nfdGa = Normalizer.normalize("が", Normalizer.Form.NFD)
        assert(nfdGa.length > 1) { "NFD 分解异常：$nfdGa" }
        speaker.speak(nfdGa)
        assert(speaker.lastSource == "bundled") { "NFD 文本未归一命中内置发音：${speaker.lastSource}" }
        speaker.speak("こんにちは")
        assert(speaker.lastSource != "bundled") { "非假名字段不应误命中单字资源" }
        // v0.6：扩展索引（例词 / 台词）为懒加载，命中即视为内置发音可用
        assert(speaker.extraCount >= 150) { "扩展发音索引 ${speaker.extraCount} 条，应 >=150" }
        speaker.speakWord("あ")
        assert(speaker.lastSource == "bundled") { "例词发音未命中内置（懒加载）：${speaker.lastSource}" }
        speaker.speakLine("e01", 0)
        assert(speaker.lastSource == "bundled") { "台词发音未命中内置（懒加载）：${speaker.lastSource}" }
        Thread.sleep(300)
        speaker.shutdown()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    /** v0.4 用户直指缺陷：首页「书写练习」必须直达可书写界面，真机上真实手指笔迹能写、能评分 */
    @Test
    fun device_07_write_dojo_from_home_real_handwriting() {
        resetAndRestart()
        compose.onNodeWithText("书写练习").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("书写道场").assertIsDisplayed()
        val ch = currentWriteChar() ?: error("进入书写道场后找不到「描写「X」」标题")
        val unit = units.first { it.ch == ch }
        compose.onNodeWithText("完成").assertExists()
        drawGuide(unit)
        compose.onNodeWithText("完成").performClick()
        compose.waitForIdle()
        val scoreText = compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes()
            .firstOrNull()?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text.orEmpty()
        val score = Regex("评分 (\\d+) 分").find(scoreText)?.groupValues?.get(1)?.toInt()
            ?: error("完成评分后没有评分文案：$scoreText")
        assert(score >= 75) { "真机书写道场手绘「$ch」得分 $score < 75：$scoreText" }
        assert(compose.onAllNodes(matcherExact("太棒了！")).fetchSemanticsNodes().isNotEmpty()) { "通过时应显示「太棒了！」" }
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        println("DEVICE writeDojo char=$ch score=$score text=$scoreText")
    }

    /** 语义树自检：所有可点击节点高度 >= 44dp（Material 最小触达为 48dp，留 4dp 容差给描边） */
    @Test
    fun device_06_clickable_targets_are_large_enough() {
        val density = ctx.resources.displayMetrics.density
        fun check(screen: String) {
            compose.waitForIdle()
            val clickables = compose.onAllNodes(
                SemanticsMatcher("clickable") { it.config.contains(SemanticsActions.OnClick) },
            ).fetchSemanticsNodes()
            assert(clickables.isNotEmpty()) { "$screen 没有可点击节点" }
            val tooSmall = clickables.filter { it.size.height / density < 44f }
            assert(tooSmall.isEmpty()) {
                "$screen 存在小于 44dp 的点击区：${tooSmall.map { it.size.height / density }}"
            }
            println("DEVICE [$screen] clickable nodes=${clickables.size} minHeightDp=${clickables.minOf { it.size.height / density }}")
        }
        check("首页")
        // 书写道场：v0.4 新增页面同样按儿童手指触达下限守护（含 48dp 返回钮、假名选择条、重写/完成）
        compose.onNodeWithText("书写练习").performScrollTo().performClick()
        check("书写道场")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        // 五十音图：平/片假名分段同样守护
        compose.onNodeWithText("五十音图").performScrollTo().performClick()
        check("五十音图")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // v0.5 小游戏乐园 hub 与三款游戏：地洞/牌面/方块同样要满足儿童触达下限
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        check("小游戏乐园")
        compose.onNodeWithText("小新打地鼠").performClick()
        check("小新打地鼠")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("记忆翻牌").performClick()
        check("记忆翻牌")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("假名消消乐").performClick()
        check("假名消消乐")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // v1.0 蜡笔小新小剧场：目录格子与播放页控制同样要够大（44dp+）
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        check("剧场目录")
        compose.onNodeWithTag("ep_e01").performClick()
        check("剧场-第1拍")
        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    /** v0.5 小游戏乐园真机全流程：首页入口 → hub → 打地鼠 8 题全对 3 星 → 结算落库 → 翻牌/消消乐可玩可退 */
    @Test
    fun device_08_games_hub_mole_memory_match() {
        resetAndRestart()
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("玩一玩，记得更牢！小游戏不计入今日任务，放心玩～").assertIsDisplayed()

        // 1) 打地鼠：全对通关（3 星）
        compose.onNodeWithText("小新打地鼠").performClick()
        compose.waitForIdle()
        val unitByCh = units.associateBy { it.ch }
        var guard = 0
        var answered = 0
        while (!existsText("全对通关！") && !existsText("通关！") && guard++ < 30) {
            val tags = compose.onAllNodes(
                SemanticsMatcher("moleTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("mole-option-") == true },
            ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            assert(tags.size == 4) { "打地鼠地洞数 ${tags.size} != 4" }
            val chars = tags.map { it.removePrefix("mole-option-") }
            val romajis = chars.map { unitByCh[it]?.romaji ?: error("未知字 $it") }
            val shown = romajis.filter { compose.onAllNodes(matcherExact(it)).fetchSemanticsNodes().isNotEmpty() }
            assert(shown.size == 1) { "题面罗马音匹配异常：$romajis -> $shown" }
            val answerCh = chars[romajis.indexOf(shown.first())]
            compose.onNodeWithTag("mole-option-$answerCh").performClick()
            compose.waitForIdle()
            answered++
        }
        assert(answered == 8) { "打地鼠应作答 8 题，实际 $answered" }
        compose.onNodeWithText("全对通关！").assertIsDisplayed()
        assert(repo().getSetting("game_best_mole", "0") == "3") { "打地鼠最高星未落库：${repo().getSetting("game_best_mole", "?")}" }
        assert(repo().todayStats() == Pair(0, 0)) { "小游戏不应写入今日复习统计：${repo().todayStats()}" }
        compose.onNodeWithText("返回乐园").performClick()
        compose.waitForIdle()
        println("DEVICE games mole answered=$answered best=${repo().getSetting("game_best_mole", "?")}")

        // 2) 记忆翻牌：翻两张（先点一张确保能翻面）
        compose.onNodeWithText("记忆翻牌").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("memory-card-0").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("memory-card-1").performClick()
        compose.waitForIdle()
        val t0 = nodeText("memory-card-0")
        val t1 = nodeText("memory-card-1")
        assert(t0.isNotEmpty() && t1.isNotEmpty()) { "记忆翻牌翻面失败：[$t0] [$t1]" }
        println("DEVICE games memory flipped=[$t0] [$t1]")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 3) 假名消消乐：点中一对平/片假名并消除
        compose.onNodeWithText("假名消消乐").performClick()
        compose.waitForIdle()
        val tileTags = compose.onAllNodes(
            SemanticsMatcher("matchTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("match-tile-") == true },
        ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        assert(tileTags.size == 16) { "消消乐棋盘 ${tileTags.size} != 16" }
        val hiraTag = tileTags.first { it.last().code in 0x3040..0x309F && tileTags.any { k -> k.last().code == it.last().code + 0x60 } }
        val kataTag = tileTags.first { it.last().code == hiraTag.last().code + 0x60 }
        compose.onNodeWithTag(hiraTag).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(kataTag).performClick()
        compose.waitForIdle()
        assert(nodeText(hiraTag) == "✿" && nodeText(kataTag) == "✿") { "消消乐未消除：${hiraTag}->${nodeText(hiraTag)}, ${kataTag}->${nodeText(kataTag)}" }
        println("DEVICE games match cleared ${hiraTag.last()}+${kataTag.last()}")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    /**
     * v1.0 小剧场真机全链路（开源版 · 矢量角色 · 中文优先字幕）：
     * 目录 46 格全免费 → 第 1 集 5 拍推进（手动模式）→ SHOUT 互动 → 结束页 → theater_done 落库。
     *
     * v1.0 改了播放器：单一播放协程 + Channel 推进节拍，「下一句」按钮文本固定（不再用 contentDescription「下一拍」），
     * 结束页文案改中文（「太棒了！」「下一集」），目录格子用 testTag `ep_eNN` 定位。
     */
    @Test
    fun device_09_theater_chain_kana_word_line_animation() {
        repo().setSetting("theater_autoplay", "0")   // 手动推进，避免真机配音时长导致测试节奏不可控
        repo().setSetting("theater_done", "")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()

        // 1) 目录：46 集、进度 0/46、全部免费、无会员字样
        compose.onNodeWithText("全 46 集", substring = true).assertExists()
        compose.onNodeWithText("已看 0/46").assertExists()
        compose.onNodeWithText("蜡笔小新 · 假名小剧场").assertExists()
        compose.onNodeWithText("全部免费").assertExists()
        assert(compose.onAllNodesWithText("会员", substring = true).fetchSemanticsNodes().isEmpty()) {
            "开源版目录不应出现会员字样"
        }

        // 2) 进第 1 集（あ · あさ）
        val ep = com.kana.app.core.Anime2.episodes[0]
        compose.onNodeWithTag("ep_${ep.id}").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("第 1 集「${ep.kana}」").assertExists()

        // 3) 推进到第 3 拍（SHOUT 一起喊）——每拍点「下一句」，等互动面板出现
        repeat(2) {
            compose.onNodeWithText("下一句").performClick()
            compose.waitForIdle()
        }
        compose.waitUntil(timeoutMillis = 8000) {
            compose.onAllNodesWithContentDescription("一起喊 1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("一起喊 1").performClick()
        compose.waitForIdle()

        // 4) 第 4 拍拆音节 → 第 5 拍短语 → 第 6 拍互动②（ep01 为 FIND 选音）
        repeat(3) {
            compose.onNodeWithText("下一句").performClick()
            compose.waitForIdle()
        }
        compose.waitUntil(timeoutMillis = 8000) {
            compose.onAllNodesWithContentDescription("选音 あ").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("选音 あ").performClick()
        compose.waitForIdle()

        // 5) 第 7 拍跟读 → 第 8 拍告别 → 结束页
        repeat(3) {
            compose.onNodeWithText("下一句").performClick()
            compose.waitForIdle()
        }
        compose.waitUntil(timeoutMillis = 10000) {
            compose.onAllNodesWithText("太棒了", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("下一集").assertExists()

        // 5) 落库：theater_done 记录本集
        val done = repo().getSetting("theater_done", "")
        assert(done.contains(ep.id)) { "看完后 theater_done 未落库：[$done]" }
        println("DEVICE v1.0 theater e01 done=$done beats=${ep.beats.size}")

        // 6) 回目录看到已看进度，再退出
        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已看 1/46").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    /** v0.6 用户直指缺陷：「自动发音开关完全无效」——真机上必须真的出声，关掉后不得自动播，但手动 🔊 仍在 */
    @Test
    fun device_10_auto_speak_really_plays_and_toggle_works() {
        // 1) 开启：进入学习会话必须自动播放当前字
        repo().setSetting("speak", "true")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 4000) { compose.activity.audioForTest.lastRequested != null }
        val req = compose.activity.audioForTest.lastRequested
        assert(req != null && compose.activity.audioForTest.isBundled(req)) { "自动发音未读到假名：$req" }
        assert(compose.activity.audioForTest.lastSource == "bundled") {
            "自动发音未走内置资源：${compose.activity.audioForTest.lastSource}"
        }
        println("DEVICE autospeak on requested=$req source=${compose.activity.audioForTest.lastSource}")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 2) 关闭：不得自动播（1.5s 内不应有新的 speak 请求），但卡片上的 🔊 必须仍在且可点
        repo().setSetting("speak", "false")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        Thread.sleep(1500)
        val offReq = compose.activity.audioForTest.lastRequested
        assert(offReq == null) { "关闭自动发音后仍自动播放：$offReq" }
        compose.onNodeWithContentDescription("发音").assertExists()
        compose.onNodeWithContentDescription("发音").performClick()
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 3000) { compose.activity.audioForTest.lastRequested != null }
        assert(compose.activity.audioForTest.lastSource == "bundled") { "手动 🔊 未发声：${compose.activity.audioForTest.lastSource}" }
        println("DEVICE autospeak off manual=${compose.activity.audioForTest.lastRequested}")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        repo().setSetting("speak", "true")
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    /** v1.0 开源版合规：首启告知闸门 → 小剧场 46 集全免费（第 46 集直开）→ 家长报告（需验证）真机全链路 */
    @Test
    fun device_11_open_source_consent_free_theater_and_parent_report() {
        repo().resetAll()
        // 模拟全新安装：清空学习数据不会撤回同意，这里显式把同意标记复位
        repo().setSetting("consent_v1", "0")
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        // 1) 告知页：未勾选不能开始（recreate 后等新窗口完成首帧布局再断言）
        compose.waitUntil(timeoutMillis = 6000) {
            compose.onAllNodesWithText("儿童个人信息保护提示").fetchSemanticsNodes()
                .any { it.boundsInWindow.height > 0f && it.boundsInWindow.width > 0f }
        }
        compose.onNodeWithTag("consentAgree").assertExists().assertIsNotEnabled()
        compose.onNodeWithTag("consentCheck").performScrollTo().performClick()
        compose.onNodeWithTag("consentAgree").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        org.junit.Assert.assertEquals("同意后应落库 consent_v1", "1", repo().getSetting("consent_v1", "0"))

        // 2) 小剧场：全部免费、无会员/解锁字样
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("全部免费").assertExists()
        assert(compose.onAllNodesWithText("会员", substring = true).fetchSemanticsNodes().isEmpty()) {
            "开源版目录不应出现会员字样"
        }
        assert(compose.onAllNodesWithText("解锁", substring = true).fetchSemanticsNodes().isEmpty()) {
            "开源版目录不应出现解锁字样"
        }

        // 3) 家长设置 → 只有「开源免费」说明卡，没有会员入口
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsOpenSource").performScrollTo().assertExists()
        assert(compose.onAllNodesWithText("小新会员").fetchSemanticsNodes().isEmpty()) { "不应再有会员入口" }
        compose.onNodeWithTag("settingsOpenSource").performScrollTo().performClick()
        compose.waitForIdle()

        // 4) 家长报告（需家长验证），显示真实小剧场进度
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()
        val q2 = nodeText("parentQuestion")
        val m2 = Regex("(\\d+)\\s*×\\s*(\\d+)").find(q2) ?: error("家长报告题面异常：$q2")
        compose.onNodeWithTag("parentAnswer").performTextInput((m2.groupValues[1].toInt() * m2.groupValues[2].toInt()).toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("学习总览").assertExists()
        compose.onNodeWithText("全部 46 集免费", substring = true).assertExists()
        assert(compose.onAllNodesWithText("当前方案", substring = true).fetchSemanticsNodes().isEmpty()) { "报告不应出现会员方案" }
        println("DEVICE v1.0 open-source gate+free theater+parentReport done")

        // 清理：恢复干净数据供其它用例使用（保留已同意标记，避免后续用例停在告知页）
        repo().resetAll()
        repo().setSetting("consent_v1", "1")
    }

    // ------------------------------------------------------------------ v3.2.0 新功能真机验收

    @Test
    fun device_12_backup_export_import_merge_replace_and_error_paths() {
        resetAndRestart()
        val now = 1_800_000_000_000L
        val r = repo()
        r.setSetting("reduce_motion", "1")
        r.setSetting("new_limit", "4")
        r.setSetting("bgm", "0")
        r.setSetting("theater_done", "e01")
        r.upsert(CardState("h3042:RECOG", 3.25, 18.5, now + 86_400_000L, 5, 1, 3, now - 5_000L))
        r.logReview("h3042:RECOG", "RECOG", true, 3, at = now - 5_000L)
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        // 1) 导出：真机上走与 SAF 回调相同的 Backup.encode(repo.exportBackup())
        var json = ""
        compose.runOnUiThread { json = compose.activity.backupHooks.exportText?.invoke().orEmpty() }
        compose.waitForIdle()
        assertTrue("导出内容不是 schema 2：${json.take(120)}", json.contains("\"schema\": 2"))
        val decoded = Backup.decode(json)
        assertEquals(listOf("h3042:RECOG"), decoded.cards.map { it.cardId })
        assertEquals(5, decoded.cards.single().reps)
        assertEquals(1, decoded.reviews.size)
        assertEquals("4", decoded.settings["new_limit"])
        assertEquals("0", decoded.settings["bgm"])
        assertEquals("e01", decoded.settings["theater_done"])
        assertFalse("备份绝不能带监护人同意标记", json.contains("consent_v1"))

        // 2) 真机 SAF 读写：经 MediaStore Downloads 的 content:// URI 写入再读回（Android 10+ 免权限）
        val resolver = ctx.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "kana-backup-e2e.json")
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/json")
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/")
        }
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        assertTrue("无法在 Downloads 创建测试文件", uri != null)
        try {
            BackupIo.write(ctx, uri!!, json)
            val readBack = BackupIo.read(ctx, uri)
            assertEquals("SAF 写入再读回应逐字一致", json, readBack)
            assertEquals(decoded, Backup.decode(readBack))
        } finally {
            runCatching { resolver.delete(uri!!, null, null) }
        }

        // 3) 模拟换新设备：本机只有另一张更旧的卡 + 不同设置
        r.resetAll()
        r.setSetting("consent_v1", "1")
        r.setSetting("new_limit", "6")
        r.setSetting("bgm", "1")
        r.setSetting("theater_done", "")
        r.setSetting("reduce_motion", "1")
        r.upsert(CardState("h3051:RECOG", 2.0, 2.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        // 4) 家长设置 → 备份卡（入口存在、按钮触达高度 ≥ 44dp）
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsBackup").performScrollTo().assertIsDisplayed()
        val hExport = compose.onNodeWithTag("backupExport").fetchSemanticsNode().size.height
        val hImport = compose.onNodeWithTag("backupImport").fetchSemanticsNode().size.height
        assertTrue("备份按钮触达高度不足：export=$hExport import=$hImport", hExport >= 44 && hImport >= 44)

        // 5) 等价于系统选好文件 → 二次确认框 → 合并导入
        compose.runOnUiThread { compose.activity.backupHooks.importText?.invoke(json, "kana-backup-e2e.json") }
        compose.waitForIdle()
        compose.onNodeWithTag("backupImportDialog").assertExists()
        compose.onNodeWithText("合并导入").assertExists()
        compose.onNodeWithText("覆盖导入").assertExists()
        compose.onNodeWithTag("backupMerge").performClick()
        compose.waitForIdle()
        assertEquals(5, repo().states()["h3042:RECOG"]!!.reps)
        assertEquals(2, repo().states().size)
        assertEquals("合并导入不能改家长设置", "6", repo().getSetting("new_limit", ""))
        compose.onNodeWithTag("backupMessage").performScrollTo()
        assertTrue("合并结果文案异常：${nodeText("backupMessage")}", nodeText("backupMessage").contains("已合并导入"))

        // 6) 再导入一次，这次选覆盖
        compose.runOnUiThread { compose.activity.backupHooks.importText?.invoke(json, "kana-backup-e2e.json") }
        compose.waitForIdle()
        compose.onNodeWithTag("backupReplace").performClick()
        compose.waitForIdle()
        assertEquals(setOf("h3042:RECOG"), repo().states().keys)
        assertEquals("4", repo().getSetting("new_limit", ""))
        assertEquals("1", repo().getSetting("consent_v1", ""))
        assertTrue("覆盖结果文案异常：${nodeText("backupMessage")}", nodeText("backupMessage").contains("已覆盖导入"))

        // 7) 更新版本的文件 → 错误弹窗明确提示升级，数据不动
        compose.runOnUiThread {
            compose.activity.backupHooks.importText?.invoke("{\"app\":\"kana-app\",\"schema\":99,\"data\":{}}", "future.json")
        }
        compose.waitForIdle()
        compose.onNodeWithTag("backupErrorDialog").assertExists()
        assertTrue("错误提示应含升级提示：${nodeText("backupErrorDialog")}", nodeText("backupErrorDialog").contains("升级"))
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backupErrorDialog").assertDoesNotExist()
        assertEquals(setOf("h3042:RECOG"), repo().states().keys)

        println("DEVICE v3.2.0 backup export/saf-io/merge/replace/error done")
        repo().resetAll()
        repo().setSetting("consent_v1", "1")
    }

    @Test
    fun device_13_confusable_cards_and_reduce_motion_toggle() {
        resetAndRestart()
        // 动效开启时角色无限动画会让 Compose 主时钟永不 idle、waitForIdle 阻塞；故导航/看图/剧场段
        // 全程保持「减少动画」(calm)。开关双向落库、内存态同步与「重启保持减少动画」在设置段内验证，
        // 不在动效开启态重建 Activity 或回首页导航。

        // 1) 五十音图 → 易混假名对比卡（平假名）
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusableEntry").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_h_nu_me").assertExists()
        compose.onNodeWithTag("confusable_h_ne_re_wa").assertExists()
        val nuText = nodeText("confusable_h_nu_me")
        assertTrue("ぬ/め 组应显示两个字与要点：$nuText", nuText.contains("ぬ") && nuText.contains("め") && nuText.contains("圈"))
        val tileH = compose.onNodeWithTag("compare_ぬ").fetchSemanticsNode().size.height
        assertTrue("对比字块触达高度应 ≥ 44dp：$tileH", tileH >= 44)
        compose.onNodeWithTag("compare_ぬ").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_h_nu_me").assertDoesNotExist()

        // 2) 片假名：シ/ツ、ソ/ン 对比 + 选字详情里的「易混：」提示 + 「写一写」仍可点
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_k_shi_tsu").assertExists()
        compose.onNodeWithTag("confusable_k_so_n").assertExists()
        val shiText = nodeText("confusable_k_shi_tsu")
        assertTrue("シ/ツ 组应显示区分要点：$shiText", shiText.contains("シ") && shiText.contains("ツ") && shiText.contains("长撇"))
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ツ").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("detailConfusableHint").assertExists()
        assertTrue("详情弹窗应显示「易混：シ」提示", nodeText("detailConfusableHint").contains("易混：シ"))
        compose.onNodeWithText("写一写").assertIsDisplayed()
        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 3) 家长设置 → 减少动画开关：初始为开启（calm），切换即落库并立刻同步内存态
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("reduceMotionSwitch").performScrollTo().assertIsOn()
        assertEquals("1", repo().getSetting("reduce_motion", "0"))
        assertTrue(KanaMotion.reduceMotion)
        assertFalse(KanaMotion.enabled)
        assertTrue(KanaMotion.calm)

        // 关掉减少动画 → 动效开启（仅在设置页内断言落库与内存态，不离开本页、不重建，避免无限动画阻塞）
        compose.onNodeWithTag("reduceMotionSwitch").performClick()
        compose.waitForIdle()
        assertEquals("0", repo().getSetting("reduce_motion", "1"))
        assertFalse(KanaMotion.reduceMotion)
        assertTrue(KanaMotion.enabled)

        // 重新打开减少动画 → 回到 calm
        compose.onNodeWithTag("reduceMotionSwitch").performClick()
        compose.waitForIdle()
        assertEquals("1", repo().getSetting("reduce_motion", "0"))
        assertTrue(KanaMotion.reduceMotion)
        assertTrue(KanaMotion.calm)

        // 4) 冷启动后保持：重建 Activity 仍为「减少动画」（calm 态重建，无无限动画阻塞）
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        assertTrue("重启后应保持减少动画", KanaMotion.reduceMotion)
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("reduceMotionSwitch").performScrollTo().assertIsOn()

        // 5) 减少动画下小剧场照样能开演与手动推进（静止镜头路径不崩）
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ep_e01").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("开演").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("「あ」！").assertExists()
        compose.onNodeWithText("下一句").assertExists()
        compose.onNodeWithText("下一句").performClick()
        compose.waitForIdle()
        // 剧场内退出钮的语义是「退出剧场」（见 device_06）；退出后回目录，再点目录页的「返回」回首页
        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        println("DEVICE v3.2.0 confusable compare cards + reduce motion done")
        repo().resetAll()
        repo().setSetting("reduce_motion", "1")
        repo().setSetting("consent_v1", "1")
    }

    // ------------------------------------------------------------------ v3.6.0 新功能真机验收

    /** 家长设置 → 过监护人验证 → 进入家长报告（device_16/17 复用） */
    private fun openParentReportThroughGate() {
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()
        val q = nodeText("parentQuestion")
        val m = Regex("(\\d+)\\s*×\\s*(\\d+)").find(q) ?: error("家长报告题面异常：$q")
        compose.onNodeWithTag("parentAnswer").performTextInput((m.groupValues[1].toInt() * m.groupValues[2].toInt()).toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()
    }

    /** v3.6.0 书写逐笔指错：故意画一笔跑偏的线，完成后提示面板必须出现「第 N 笔…」并可重写 */
    @Test
    fun device_14_write_stroke_hint_flags_wrong_stroke() {
        resetAndRestart()
        compose.onNodeWithText("书写练习").performScrollTo().performClick()
        compose.waitForIdle()
        val ch = currentWriteChar() ?: error("进入书写道场后找不到「描写「X」」标题")
        val unit = units.first { it.ch == ch }

        // 逐笔指错只在「用户笔数 == 引导笔数」时给出（缺笔/多笔笔序号不可靠，产品规则）：
        // 沿引导线描完所有笔画，但第一笔反向画，使该笔方向反向 → 产出非 GOOD 的逐笔提示。
        drawGuide(unit, reverseFirst = true)
        compose.onNodeWithText("完成").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("stroke-hints").assertIsDisplayed()
        val hints = nodeText("stroke-hints")
        assertTrue("指错面板应给出「第 N 笔…」提示，实际：$hints", hints.contains("第"))
        println("DEVICE v3.6.0 write stroke hints=[$hints]")
    }

    /** v3.6.0 听辨卡：已认读过的字进今日会话 → audio-card 出现 → 发音按钮不崩 → 点正确选项推进 */
    @Test
    fun device_15_audio_card_plays_and_advances_on_correct_pick() {
        resetAndRestart()
        val r = repo()
        val target = units.first { it.ch == "あ" }
        val now = System.currentTimeMillis()
        r.upsert(
            CardState(cardIdOf(target.id, Skill.RECOG), 4.0, 5.0, now + 86_400_000L, reps = 3, lapses = 0, lastRating = 3, lastReviewedAt = now - 3_600_000L),
        )
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()

        // 推进基础卡，直到听辨卡出现；认读卡点罗马音，书写卡沿标准笔迹画完
        var onAudio = false
        var guard = 0
        while (guard++ < 30) {
            compose.waitForIdle()
            if (compose.onAllNodesWithTag("audio-card").fetchSemanticsNodes().isNotEmpty()) {
                onAudio = true
                break
            }
            val writeCh = currentWriteChar()
            if (writeCh != null) {
                // 已作答的反馈面板仍保留「描写「X」」标题；先确认不是已答状态再落笔，避免重复画同一卡
                if (compose.onAllNodes(matcherExact("过关！")).fetchSemanticsNodes().isEmpty()) {
                    drawGuide(units.first { it.ch == writeCh })
                    // 会话书写卡的提交按钮是「完成描写」（trace_finish），不是独立道场的「完成」
                    compose.onNodeWithText("完成描写").performClick()
                }
            } else {
                val ch = currentKanaChar() ?: break
                if (compose.onAllNodes(matcherExact("过关！")).fetchSemanticsNodes().isEmpty()) {
                    compose.onNodeWithText(units.first { it.ch == ch }.romaji, useUnmergedTree = true).performClick()
                }
            }
            compose.waitForIdle()
            nextCard()
        }
        assertTrue("会话应走到听辨（audio-card）卡", onAudio)

        compose.onNodeWithTag("audio-card").assertIsDisplayed()
        // 发音按钮点按不崩（内置发音）
        compose.onNodeWithContentDescription("发音").performClick()
        compose.waitForIdle()
        // 点正确选项推进到「过关！」
        compose.onNodeWithTag("audio-option-${target.id}").performClick()
        compose.waitForIdle()
        assertTrue("答对听辨卡应出现「过关！」", compose.onAllNodesWithText("过关！").fetchSemanticsNodes().isNotEmpty())
        println("DEVICE v3.6.0 audio card target=${target.ch} advanced")
    }

    /** v3.6.0 错题定向复现：昨天错 + lapses≥3 进专项会话，作答后 FSRS 卡片状态 / 流水不变（persistFsrs=false） */
    @Test
    fun device_16_wrong_drill_session_does_not_touch_fsrs() {
        resetAndRestart()
        val r = repo()
        val target = units.first { it.ch == "あ" }
        val cid = cardIdOf(target.id, Skill.RECOG)
        val yesterday = System.currentTimeMillis() - 26L * 3_600_000
        r.upsert(
            CardState(cid, 4.0, 5.0, System.currentTimeMillis() + 5L * 24 * 3_600_000, reps = 3, lapses = 3, lastRating = 2, lastReviewedAt = yesterday),
        )
        r.logReview(cid, "RECOG", false, 2, at = yesterday)
        val statesBefore = r.states()
        val reviewsBefore = r.exportBackup().reviews.size
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        openParentReportThroughGate()
        compose.onNodeWithTag("wrongDrillBtn").performClick()
        compose.waitForIdle()

        // 专项会话第一张即昨天错的认读卡：答对后不落 FSRS / 流水
        compose.onNodeWithText(target.romaji, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertTrue("错题专项应答对后出现「过关！」", compose.onAllNodesWithText("过关！").fetchSemanticsNodes().isNotEmpty())
        assertEquals("专项会话不应改动卡片状态", statesBefore, r.states())
        assertEquals("专项会话不应新增 review_log", reviewsBefore, r.exportBackup().reviews.size)
        assertTrue("专项会话应留 drill 事件痕", r.totalEvents() >= 1)
        println("DEVICE v3.6.0 wrong drill cards=${statesBefore.size} events=${r.totalEvents()}")
    }

    /** v3.6.0 三通道掌握度：报告出现认读/听辨/书写三行 + 最弱条目 + 弱项专项入口，点击可进专项 */
    @Test
    fun device_17_channel_report_shows_three_channels_and_weak_drill() {
        resetAndRestart()
        val r = repo()
        val now = System.currentTimeMillis()
        val good = units.first { it.ch == "あ" }
        val weak = units.first { it.ch == "い" }
        // あ：三通道各答对一次，作为掌握良好样本
        listOf(good to Skill.RECOG, good to Skill.AUDIO, good to Skill.WRITE).forEach { (u, skill) ->
            val cid = cardIdOf(u.id, skill)
            r.upsert(CardState(cid, 3.0, 6.0, now + 86_400_000L, reps = 2, lapses = 0, lastRating = 3, lastReviewedAt = now))
            r.logReview(cid, skill.name, true, 3, at = now)
        }
        // い：3 次答错。最弱榜门槛 MIN_ATTEMPTS=3，单条错误不上榜，故连记 3 次错题以满足样本量
        val weakCid = cardIdOf(weak.id, Skill.RECOG)
        r.upsert(CardState(weakCid, 1.0, 2.0, now, reps = 1, lapses = 3, lastRating = 1, lastReviewedAt = now))
        repeat(3) { r.logReview(weakCid, Skill.RECOG.name, false, 1, at = now) }
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()

        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        openParentReportThroughGate()

        // 三行通道汇总 + 最弱条目区 + 弱项专项按钮；用精确文本匹配，避开说明文案里的「认读、听辨、书写…」长句
        compose.onAllNodes(matcherExact("认读")).fetchSemanticsNodes().also { assertTrue("应找到「认读」通道标签", it.size == 1) }
        compose.onAllNodes(matcherExact("听辨")).fetchSemanticsNodes().also { assertTrue("应找到「听辨」通道标签", it.size == 1) }
        compose.onAllNodes(matcherExact("书写")).fetchSemanticsNodes().also { assertTrue("应找到「书写」通道标签", it.size == 1) }
        compose.onNodeWithTag("weakDrillBtn").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("weakDrillBtn").performClick()
        compose.waitForIdle()
        println("DEVICE v3.6.0 channel report weak drill entered")
    }

    /** v3.6.0 诊断导出（钩子同代码路径）：报告含版本/versionCode/机型/SDK/崩溃摘录，不崩 */
    @Test
    fun device_18_diagnostics_hook_report_contains_version_device_and_crash() {
        resetAndRestart()
        CrashLog.write(ctx, Thread.currentThread(), RuntimeException("device-crash-marker"))
        var text = ""
        compose.runOnUiThread {
            text = compose.activity.backupHooks.diagnosticsText?.invoke().orEmpty()
        }
        compose.waitForIdle()

        assertTrue("诊断报告应含版本号：$text", text.contains("version:"))
        assertTrue("诊断报告应含 versionCode", text.contains("code ${AppInfo.VERSION_CODE}"))
        assertTrue("诊断报告应含机型", text.contains("device:"))
        assertTrue("诊断报告应含 Android SDK", text.contains("android:"))
        assertTrue("诊断报告应含崩溃摘录", text.contains("device-crash-marker"))
        assertFalse("诊断报告不应包含账号类字段", text.contains("account") || text.contains("IMEI"))
        println("DEVICE v3.6.0 diagnostics bytes=${text.length} vc=${AppInfo.VERSION_CODE}")
    }

    /** v3.6.0 诊断报告经 SAF 写 Downloads 再读回，逐字一致（免权限 content:// 路径） */
    @Test
    fun device_19_diagnostics_saf_write_read_roundtrip() {
        resetAndRestart()
        var text = ""
        compose.runOnUiThread {
            text = compose.activity.backupHooks.diagnosticsText?.invoke().orEmpty()
        }
        compose.waitForIdle()
        assertTrue("诊断报告非空", text.isNotBlank())

        val resolver = ctx.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, "kana-diagnostics-e2e.txt")
            put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/plain")
            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, "Download/")
        }
        val uri = resolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        assertTrue("无法在 Downloads 创建诊断测试文件", uri != null)
        try {
            BackupIo.write(ctx, uri!!, text)
            val readBack = BackupIo.read(ctx, uri)
            assertEquals("诊断报告 SAF 写回读应逐字一致", text, readBack)
        } finally {
            runCatching { resolver.delete(uri!!, null, null) }
        }
        println("DEVICE v3.6.0 diagnostics SAF roundtrip bytes=${text.length}")
    }

    /** v3.6.0 语言走查：切 English 后首页 CTA 与设置文案变英文，再切回中文 */
    @Test
    fun device_20_language_switch_en_then_back_zh() {
        resetAndRestart()
        compose.onNodeWithTag("homeSettingsEntry").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lang_en").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Language", substring = true).assertExists()
        compose.onNodeWithTag("lang_en").assertIsOn()
        // 返回走系统返回派发：返回钮 contentDescription 随语言变为 Back，不按文案匹配
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("Start learning", substring = true).assertExists()

        // 切回中文：首页设置入口按稳定 testTag 定位（EN 下文案为 Parent Settings）
        compose.onNodeWithTag("homeSettingsEntry").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lang_zh").performClick()
        compose.waitForIdle()
        // 返回首页后再断言中文 CTA（设置页本身没有「开始学习」入口）
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习", substring = true).assertExists()
        println("DEVICE v3.6.0 language en/zh walkthrough done")
    }

    // ------------------------------------------------------------------ v3.7.0 新功能真机验收

    /** v3.7.0 单词卡入口：进入词表页，首词行可点喇叭听读音（不崩） */
    @Test
    fun device_21_word_screen_browses_and_listens() {
        resetAndRestart()
        compose.onNodeWithTag("entry_words").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText(stringResourceTitle()).assertIsDisplayed()
        val first = N5Words.all.first()
        compose.onNodeWithTag("word-listen-${first.id}").performClick()
        compose.waitForIdle()
        println("DEVICE v3.7.0 word browse first=${first.id} ${first.kana}")
    }

    /** v3.7.0 单词会话：首题答对 → 过关！→ 卡片状态落库（FSRS 复用现有 card_state） */
    @Test
    fun device_22_word_session_answers_and_persists() {
        resetAndRestart()
        val r = repo()
        val first = N5Words.all.first()
        compose.onNodeWithTag("entry_words").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("wordStartSession").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("word-option-${first.id}").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue("答对单词卡应出现「过关！」",
            compose.onAllNodes(matcherExact("过关！")).fetchSemanticsNodes().isNotEmpty())
        assertTrue("单词卡应写入 card_state", r.states().containsKey(N5Words.cardId(first)))

        compose.onNodeWithText("完成", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        println("DEVICE v3.7.0 word session answered=${first.id}")
    }

    /** v3.7.0 听音写假名：进听写页 → 再听一遍 → 沿标准笔迹手写 → 出评分/指错面板 */
    @Test
    fun device_23_dictation_listen_write_score() {
        resetAndRestart()
        compose.onNodeWithTag("entry_dictate").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("dictate-listen").performClick()
        compose.waitForIdle()

        val unit = units.first { it.script == "hiragana" }
        drawGuide(unit)
        compose.onNodeWithText("完成", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        val hasPanel = compose.onAllNodesWithTag("stroke-hints").fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(matcherExact("太棒了！")).fetchSemanticsNodes().isNotEmpty()
        assertTrue("听写完成后应出评分或指错面板", hasPanel)
        println("DEVICE v3.7.0 dictate unit=${unit.ch}")
    }

    private fun stringResourceTitle(): String = "N5 单词"

    // ------------------------------------------------------------------ v3.8.0 新功能真机验收

    /** v3.8.0 短句入口：进入短句页，首句行可点喇叭听读（不崩、内容非空） */
    @Test
    fun device_24_sentence_screen_browses_and_listens() {
        resetAndRestart()
        compose.onNodeWithTag("entry_sentence").performScrollTo().performClick()
        compose.waitForIdle()
        val first = N5Sentences.all.first()
        compose.onNodeWithTag("sentence-listen-${first.id}").assertIsDisplayed().performClick()
        compose.waitForIdle()
        println("DEVICE v3.8.0 sentence browse first=${first.id} ${first.kana}")
    }

    /** v3.8.0 汉字入口：进入汉字页，笔顺演示格存在，重播按钮可点（逐笔演示不崩） */
    @Test
    fun device_25_kanji_screen_demo_and_replay() {
        resetAndRestart()
        compose.onNodeWithTag("entry_kanji").performScrollTo().performClick()
        compose.waitForIdle()
        val first = kanji.first()
        compose.onNodeWithTag("kanji-demo-${first.id}").assertIsDisplayed()
        compose.onNodeWithTag("kanji-replay-${first.id}").performClick()
        compose.waitForIdle()
        println("DEVICE v3.8.0 kanji demo first=${first.id} ${first.char} strokes=${first.strokes.size}")
    }

    /** v3.8.0 汉字选读小测：首题答对 → 过关！→ 卡片状态落库（FSRS 复用现有 card_state） */
    @Test
    fun device_26_kanji_quiz_answers_and_persists() {
        resetAndRestart()
        val r = repo()
        val first = kanji.first()
        compose.onNodeWithTag("entry_kanji").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("kanjiStartQuiz").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("kanji-option-${first.id}").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertTrue("答对汉字卡应出现「过关！」",
            compose.onAllNodes(matcherExact("过关！")).fetchSemanticsNodes().isNotEmpty())
        assertTrue("汉字卡应写入 card_state", r.states().containsKey(com.kana.app.core.N5Kanji.cardId(first)))

        compose.onNodeWithText("完成", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        println("DEVICE v3.8.0 kanji quiz answered=${first.id}")
    }

    /** v3.8.0 音色切换：设置页选「可爱」音色，落库 voice=cute，并重进读取生效 */
    @Test
    fun device_27_voice_switch_persists() {
        resetAndRestart()
        compose.onNodeWithTag("homeSettingsEntry").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("voice-cute").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("cute", repo().getSetting("voice", "standard"))
        println("DEVICE v3.8.0 voice=cute persisted")
    }

    /** v3.8.0 慢速开关：设置页打开慢速，落库 slow=1；关闭后落库 slow=0 */
    @Test
    fun device_28_slow_toggle_persists() {
        resetAndRestart()
        compose.onNodeWithTag("homeSettingsEntry").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("slowSwitch").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("1", repo().getSetting("slow", "0"))
        compose.onNodeWithTag("slowSwitch").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("0", repo().getSetting("slow", "0"))
        println("DEVICE v3.8.0 slow toggle round-trip")
    }

    // ------------------------------------------------------------------ v3.9.0 多语言 / 可及性真机验收

    private fun openSettingsEntry() {
        compose.onNodeWithTag("homeSettingsEntry").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun descExists(desc: String): Boolean =
        compose.onAllNodesWithContentDescription(desc, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** v3.9.0 切繁体中文：芯片选中、落库 zh-TW，首页 CTA 切繁体「開始學習」。 */
    @Test
    fun device_29_language_switch_zh_tw_persists() {
        resetAndRestart()
        openSettingsEntry()
        compose.onNodeWithTag("lang_zh-TW").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lang_zh-TW").assertIsOn()
        assertEquals("zh-TW", repo().getSetting("language", "system"))
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("開始學習", substring = true).assertExists()
        println("DEVICE v3.9.0 language=zh-TW persisted")
    }

    /** v3.9.0 切日本語：芯片选中、落库 ja，首页 CTA 切日语「学習をはじめる」。 */
    @Test
    fun device_30_language_switch_ja_persists() {
        resetAndRestart()
        openSettingsEntry()
        compose.onNodeWithTag("lang_ja").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lang_ja").assertIsOn()
        assertEquals("ja", repo().getSetting("language", "system"))
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("学習をはじめる", substring = true).assertExists()
        println("DEVICE v3.9.0 language=ja persisted")
    }

    /** v3.9.0 英文界面下小剧场目录走英文文案（hub 标题 / 横幅），不残留中文集数。 */
    @Test
    fun device_31_english_theater_hub_uses_translated_text() {
        resetAndRestart()
        openSettingsEntry()
        compose.onNodeWithTag("lang_en").performClick()
        compose.waitForIdle()
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("Shin-chan Kana Theater", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue("英文剧场目录应有英文横幅「46 episodes」",
            compose.onAllNodesWithText("46 episodes", substring = true).fetchSemanticsNodes().isNotEmpty())
        assertFalse("英文剧场横幅不应残留中文「全 46 集」", existsText("全 46 集"))
        println("DEVICE v3.9.0 english theater hub ok")
    }

    /** v3.9.0 TalkBack 主路径：首页设置图标、学习页返回钮与发音钮均有可读 contentDescription。 */
    @Test
    fun device_32_talkback_key_controls_have_descriptions() {
        resetAndRestart()
        assertTrue("首页设置图标缺 contentDescription", descExists("设置"))
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        assertTrue("学习页返回钮缺 contentDescription", descExists("返回"))
        assertTrue("学习页发音钮缺 contentDescription", descExists("发音"))
        println("DEVICE v3.9.0 talkback key controls described")
    }

    // ------------------------------------------------------------------ v4.0.0 导出 / 内容包真机验收

    /** v4.0.0 Anki 与进度 CSV 导出：钩子文本非空，TSV 含 Anki 头与表头，CSV 表头正确。 */
    @Test
    fun device_33_export_anki_and_csv_text_are_valid() {
        resetAndRestart()
        var anki = ""
        var csv = ""
        compose.runOnUiThread {
            anki = compose.activity.backupHooks.exportAnkiText?.invoke().orEmpty()
            csv = compose.activity.backupHooks.exportCsvText?.invoke().orEmpty()
        }
        compose.waitForIdle()
        assertTrue("Anki 文本为空", anki.isNotBlank())
        assertTrue("Anki 缺少 #separator:Tab 头", anki.contains("#separator:Tab"))
        assertTrue("Anki 缺少 #html:false 头", anki.contains("#html:false"))
        assertTrue("Anki 数据行不足", anki.lines().filter { it.isNotBlank() }.size > 3)
        assertTrue("CSV 表头不匹配", csv.startsWith("cardId,kind,item,kana,romaji,write,"))
        println("DEVICE v4.0.0 export ankiBytes=${anki.length} csvBytes=${csv.length}")
    }

    /** v4.0.0 内容包：示例包一键导入成功并回执；非法 JSON 走同一校验路径弹出错误弹窗。 */
    @Test
    fun device_34_pack_sample_imports_and_invalid_pack_shows_error() {
        resetAndRestart()
        // 错误弹窗与回执都渲染在设置页内，先进入设置页，避免在首页断言未组合的弹窗。
        openSettingsEntry()
        // 非法包：等价于文件选择器返回了坏 JSON
        compose.runOnUiThread {
            compose.activity.backupHooks.importPackText?.invoke("{ this is not json", "bad.json")
        }
        compose.waitForIdle()
        compose.onNodeWithTag("packErrorDialog").assertIsDisplayed()
        compose.onNodeWithTag("packErrorOk").performClick()
        compose.waitForIdle()

        // 示例包：点「导入示例包」
        compose.onNodeWithTag("packSample").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("packMessage").performScrollTo().assertIsDisplayed()
        assertTrue("示例包导入回执为空", nodeText("packMessage").isNotBlank())
        println("DEVICE v4.0.0 pack sample imported, invalid rejected")
    }

    /** v4.0.0 导出与内容包入口在设置页可达、按钮触达高度 ≥ 44dp。 */
    @Test
    fun device_35_export_and_pack_entries_are_reachable() {
        resetAndRestart()
        openSettingsEntry()
        compose.onNodeWithTag("settingsExport").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("settingsPack").performScrollTo().assertIsDisplayed()
        val hAnki = compose.onNodeWithTag("exportAnki").fetchSemanticsNode().size.height
        val hCsv = compose.onNodeWithTag("exportCsv").fetchSemanticsNode().size.height
        val hPackFile = compose.onNodeWithTag("packFile").fetchSemanticsNode().size.height
        assertTrue("导出/包按钮触达高度不足：anki=$hAnki csv=$hCsv pack=$hPackFile",
            hAnki >= 44 && hCsv >= 44 && hPackFile >= 44)
        println("DEVICE v4.0.0 export/pack entries reachable")
    }

    /** v4.1.0 内容包持久化：导入示例包后重建 Activity，设置页仍显示已导入状态（文件落盘、重启读回）。 */
    @Test
    fun device_36_persisted_pack_survives_activity_recreate() {
        PackStore.clear(ctx)
        resetAndRestart()
        openSettingsEntry()

        compose.onNodeWithTag("packSample").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("packMessage").performScrollTo().assertIsDisplayed()
        val before = nodeText("packStatus")
        assertTrue("导入后状态行为空", before.isNotBlank())

        // 重建 Activity（模拟冷启动）：持久化文件在 filesDir/packs，应被重新读回
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        openSettingsEntry()
        compose.onNodeWithTag("packStatus").performScrollTo().assertIsDisplayed()
        val after = nodeText("packStatus")
        assertEquals("重建后内容包状态丢失", before, after)
        println("DEVICE v4.1.0 persisted pack survives recreate: $after")
    }

    /** v4.1.0 英文剧场卡片例词释义走英文（不回退简体中文）。 */
    @Test
    fun device_37_english_theater_episode_card_shows_translated_gloss() {
        resetAndRestart()
        openSettingsEntry()
        compose.onNodeWithTag("lang_en").performClick()
        compose.waitForIdle()
        compose.activity.onBackPressed()
        compose.waitForIdle()
        compose.onNodeWithText("Shin-chan Kana Theater", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        // 第 1 集例词 あさ → morning；不应回退到中文「早上」
        compose.onNodeWithText("morning", substring = true).assertExists()
        assertFalse("英文剧场卡片不应出现中文释义「早上」", existsText("早上"))
        println("DEVICE v4.1.0 english theater gloss ok")
    }
}
