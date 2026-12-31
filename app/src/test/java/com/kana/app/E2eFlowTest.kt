package com.kana.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.down
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import com.kana.app.core.Skill
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 全链路 E2E（Robolectric + Compose UI，真 Android 运行时）：
 * 首页 → 会话（认读答题 + 真实手绘轨迹书写）→ 总结 → 回到首页 → 报告 / 五十音图 / 家长设置，
 * 并覆盖「重启后状态仍在」「设置可持久化」「重置可清空」三条关键路径。
 *
 * 驱动方式说明：VM 无 /dev/kvm，不能起模拟器；Robolectric 用真实 SQLite、真实资源、真实 Compose，
 * 触摸事件走 performTouchInput（与真机同一套 injection 管道），因此可作为无人值守的 E2E 门禁。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class E2eFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)
    private val kanaChars: Set<String> by lazy { units.map { it.ch }.toSet() }

    private var activeRepo: Repo? = null
    private var activeSpeaker: Speaker? = null
    private var epoch by mutableIntStateOf(0)

    private fun boot(dark: Boolean = false): Pair<Repo, Speaker> {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        activeRepo = repo
        activeSpeaker = speaker
        compose.setContent {
            KanaTheme(dark = dark) {
                androidx.compose.runtime.key(epoch) { AppRoot(units, activeRepo!!, speaker, Voice(context)) }
            }
        }
        compose.waitForIdle()
        return repo to speaker
    }

    // ---------- 定位辅助 ----------

    private fun matcherStartingWith(prefix: String) = SemanticsMatcher("startWith:$prefix") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(prefix) } == true
    }

    private fun matcherExactText(text: String) = SemanticsMatcher("exact:$text") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
    }

    /** 会话大字号假名节点：文本长度为 1 且属于内容包字符集（唯一） */
    private fun currentKanaChar(): String? {
        val nodes = compose.onAllNodes(
            SemanticsMatcher("kana-glyph") { node ->
                node.config.getOrNull(SemanticsProperties.Text)
                    ?.any { it.text.length == 1 && kanaChars.contains(it.text) } == true
            },
        ).fetchSemanticsNodes()
        return nodes.firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
    }

    /** 当前书写卡要写的字：来自标题「描写「X」」 */
    private fun currentWriteChar(): String? {
        val node = compose.onAllNodes(matcherStartingWith("描写「"), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull() ?: return null
        val t = node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: return null
        return t.removePrefix("描写「").removeSuffix("」")
    }

    private fun unitOf(ch: String?): KanaUnit? = units.firstOrNull { it.ch == ch }

    /** 首页「已学 x/142 · 约 y 分钟」文案 */
    private fun learnedText(): String? = compose.onAllNodes(matcherStartingWith("已学"))
        .fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun finishCurrentCard() {
        val done = compose.onAllNodes(matcherExactText("完成本节"), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        compose.onNodeWithText(if (done) "完成本节" else "继续").performClick()
        compose.waitForIdle()
    }

    /**
     * 跑完一节会话：认读卡点正确选项，书写卡沿内容包真实笔迹画满全部笔画。
     * @return 会话中出现的卡数、认读答对数、书写卡评分文本
     */
    private fun runSession(maxCards: Int = 40): Triple<Int, Int, String> {
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        var cards = 0
        var correct = 0
        var writeScore = ""

        while (cards < maxCards) {
            compose.waitForIdle()
            if (compose.onAllNodes(matcherExactText("本节完成")).fetchSemanticsNodes().isNotEmpty()) {
                break
            }

            // v3.5.0 听音选假名卡（Skill.AUDIO）：卡面不露字形，正确选项 = 刚播报的假名（speaker.lastRequested）
            val onAudioCard = compose.onAllNodes(
                SemanticsMatcher("audio-card") { n -> n.config.getOrNull(SemanticsProperties.TestTag) == "audio-card" },
            ).fetchSemanticsNodes().isNotEmpty()
            if (onAudioCard) {
                val spoken = activeSpeaker?.lastRequested
                val unit = unitOf(spoken)
                assert(unit != null) { "听音卡未播报目标假名，lastRequested=$spoken" }
                compose.onNodeWithTag("audio-option-${unit!!.id}").performClick()
                compose.waitForIdle()
                if (compose.onAllNodes(matcherExactText("过关！")).fetchSemanticsNodes().isNotEmpty()) correct++
                cards++
                finishCurrentCard()
                continue
            }

            val writeCh = currentWriteChar()
            if (writeCh != null) {
                val unit = unitOf(writeCh)!!
                drawGuide(unit)
                compose.onNodeWithText("完成描写").performClick()
                compose.waitForIdle()
                val scoreNodes = compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes()
                if (scoreNodes.isNotEmpty()) {
                    writeScore = scoreNodes.first().config[SemanticsProperties.Text].first().text
                }
                cards++
                finishCurrentCard()
                continue
            }

            val ch = currentKanaChar()
            if (ch != null) {
                val unit = unitOf(ch)!!
                compose.onNodeWithText(unit.romaji, useUnmergedTree = true).performClick()
                compose.waitForIdle()
                if (compose.onAllNodes(matcherExactText("过关！")).fetchSemanticsNodes().isNotEmpty()) correct++
                cards++
                finishCurrentCard()
                continue
            }
            break
        }
        return Triple(cards, correct, writeScore)
    }

    /** 沿内容包轨迹在书写画布上逐笔手绘（坐标换算与 SessionScreen 内绘制口径一致） */
    private fun drawGuide(unit: KanaUnit) {
        val node = compose.onNodeWithTag("write-canvas")
        val size = node.fetchSemanticsNode().size
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val s = minOf(w, h) / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f

        unit.strokes.forEach { stroke ->
            val pts = stroke.map { Offset(ox + it.x * s, oy + it.y * s) }
            val sampled = pts.chunked((pts.size / 24).coerceAtLeast(1)).map { it.first() } + pts.last()
            node.performTouchInput {
                down(sampled.first())
                sampled.drop(1).forEach { moveTo(it) }
                up()
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("已画 ${unit.strokes.size} 笔").assertIsDisplayed()
    }

    // ---------- E2E 用例 ----------

    @Test
    fun e2e_01_home_renders_core_entries_and_assets_loaded_from_apk() {
        boot()
        compose.onNodeWithText("五十音图").assertIsDisplayed()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        assert(learnedText()?.startsWith("已学 0/142") == true) { "初始进度应为 0/142，实际：${learnedText()}" }
        listOf("五十音图", "学习报告", "书写练习", "小游戏乐园", "蜡笔小新小剧场", "家长设置").forEach {
            compose.onNodeWithText(it).performScrollTo().assertIsDisplayed()
        }
        compose.onNodeWithText("kana-demo-2026.12.21").assertExists()
    }

    @Test
    fun e2e_02_full_session_with_real_handwriting_reaches_summary_and_persists() {
        val (repo, _) = boot()
        val (cards, correct, writeScore) = runSession()

        println("E2E session: cards=$cards correct=$correct writeScore=$writeScore events=${repo.totalEvents()} states=${repo.states().size}")
        assert(cards >= 6) { "会话至少应有 6 张卡，实际 $cards" }
        assert(correct >= 3) { "认读至少答对 3 题，实际 $correct" }
        assert(writeScore.startsWith("评分")) { "书写卡未产生逐笔评分，实际：$writeScore" }
        val score = Regex("评分 (\\d+) 分").find(writeScore)?.groupValues?.get(1)?.toInt() ?: -1
        assert(score >= 75) { "沿真实笔迹手绘应 >=75 分（阈值 0.75），实际 $score：$writeScore" }

        // 总结页
        compose.onNodeWithText("本节完成").assertIsDisplayed()
        compose.onNodeWithText("答对").assertIsDisplayed()
        compose.onNodeWithText("正确率").assertIsDisplayed()
        compose.onNodeWithText("用时").assertIsDisplayed()
        compose.onNodeWithText("回到首页").performClick()
        compose.waitForIdle()

        // 首页回显「上次会话」+ 进度非零（v0.5 首页新增「小游戏乐园」入口，首屏可滚动到会话卡）
        compose.onNodeWithText("上次会话").performScrollTo().assertIsDisplayed()
        assert(learnedText()?.startsWith("已学 0/142") == false) { "会话后进度未增长：${learnedText()}" }

        // 落库：ANSWer/VERDICT 事件与卡片状态
        assert(repo.totalEvents() >= cards) { "事件数 ${repo.totalEvents()} 少于卡数 $cards" }
        assert(repo.states().isNotEmpty()) { "卡片状态未落库" }
        val recognitions = repo.states().keys.count { it.endsWith(":${Skill.RECOG.name}") }
        assert(recognitions > 0) { "没有认读卡状态" }
    }

    @Test
    fun e2e_03_progress_survives_process_restart() {
        val (repo1, speaker) = boot()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        val ch = currentKanaChar()!!
        val unit = unitOf(ch)!!
        compose.onNodeWithText(unit.romaji, useUnmergedTree = true).performClick()
        compose.waitForIdle()

        // 模拟冷启动：新 Repo 实例 + 强制重建 AppRoot，同一 SQLite 文件
        val repo2 = Repo(KanaDb(context))
        compose.runOnUiThread { activeRepo = repo2; epoch++ }
        compose.waitForIdle()

        assert(repo2.states().isNotEmpty()) { "重启后卡片状态丢失" }
        assert(learnedText()?.startsWith("已学 0/142") == false) { "重启后进度未保留：${learnedText()}" }
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    @Test
    fun e2e_04_chart_switches_script_and_reports_mastery() {
        boot()
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("平假名").assertIsDisplayed()
        compose.onNodeWithText("片假名").assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher("mastery-tag") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith(" 精熟") } == true
        }).fetchSemanticsNodes().isNotEmpty().let { assert(it) { "五十音图缺少精熟计数标签" } }
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ア").assertExists()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    @Test
    fun e2e_05_stats_reflect_session_and_back_navigation() {
        boot()
        compose.onNodeWithText("学习报告").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("记忆保持预测").assertIsDisplayed()
        compose.onNodeWithText("近 7 天练习量").assertIsDisplayed()
        compose.onNodeWithText("按行进度（清音 46）").assertIsDisplayed()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    @Test
    fun e2e_06_settings_write_through_and_reset_flow() {
        val (repo, _) = boot()
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("6 个").performScrollTo().performClick()
        compose.waitForIdle()
        assert(repo.getSetting("new_limit", "") == "6") { "new_limit 未写入：${repo.getSetting("new_limit", "")}" }

        compose.onNodeWithText("60 张").performScrollTo().performClick()
        compose.waitForIdle()
        assert(repo.getSetting("review_limit", "") == "60") { "review_limit 未写入" }

        compose.onNodeWithText("模拟同步一次").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onAllNodes(matcherStartingWith("已把")).fetchSemanticsNodes().isNotEmpty().let {
            assert(it) { "同步桩未返回结果文案" }
        }

        // 破坏性操作必须二次确认
        compose.onNodeWithText("清空").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("确认清空？").assertIsDisplayed()
        compose.onNodeWithText("确认清空").performClick()
        compose.waitForIdle()
        assert(repo.states().isEmpty()) { "确认后卡片状态未清空" }
        assert(repo.totalEvents() == 0) { "确认后事件队列未清空" }
        // 家长偏好属于设置项，按设计保留（"重置学习数据"不清偏好）
        assert(repo.getSetting("new_limit", "") == "6") { "重置误清了家长偏好" }
    }

    @Test
    fun e2e_07_recognition_card_exposes_tts_affordance_and_large_touch_targets() {
        boot()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        // 认读卡：读音按钮有 contentDescription（无障碍可聚焦）
        compose.onNodeWithContentDescription("发音").assertExists()
        // 选项点击区域 >= 48dp（72dp 高），用节点高度断言
        val ch = currentKanaChar()
        assert(ch != null) { "未能进入认读卡" }
        val romaji = unitOf(ch!!)!!.romaji
        val clickable = compose.onAllNodes(
            SemanticsMatcher("clickable-option") { n ->
                n.config.contains(SemanticsActions.OnClick) &&
                    n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == romaji } == true
            },
        ).fetchSemanticsNodes()
        assert(clickable.isNotEmpty()) { "找不到可点击的选项节点" }
        val density = context.resources.displayMetrics.density
        assert(clickable.first().size.height / density >= 48f) {
            "选项高度 ${clickable.first().size.height / density}dp < 48dp"
        }
        compose.onNodeWithText(romaji, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assert(compose.onAllNodes(matcherStartingWith("正确 ·")).fetchSemanticsNodes().isNotEmpty()) {
            "答对后缺少反馈文案"
        }
    }
}
