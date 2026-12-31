package com.kana.app

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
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
 * 书写练习 E2E（v0.4 修复「书写练习没办法写啊？？？」的回归门禁）：
 *
 * 1) 首页「书写练习」入口必须直达书写道场（v0.3 误接五十音图，从首页永远到不了书写界面）；
 * 2) 书写道场里用真实触摸事件沿标准笔迹逐笔画满 → 已画笔数正确 → 完成 → 评分 ≥ 75 → 太棒了；
 * 3) 「重写」清空全部笔迹；「看笔顺」动画可播完且不吞笔迹；平假名/片假名切换与字源提示正确；
 * 4) 五十音图详情弹窗的「写一写」也能带着选中的字进入书写道场（以前弹窗里根本没有书写入口）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class WriteScreenE2eTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private fun boot(): Repo {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        compose.setContent { KanaTheme { AppRoot(units, repo, speaker, Voice(context)) } }
        compose.waitForIdle()
        return repo
    }

    private fun matcherStartingWith(prefix: String) = SemanticsMatcher("startWith:$prefix") { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(prefix) } == true
    }

    /** 沿内容包轨迹在书写画布上逐笔手绘（与 E2eFlowTest 同一口径） */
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
    }

    @Test
    fun e2e_write_01_home_entry_opens_write_dojo_and_scores_full_strokes() {
        boot()
        compose.onNodeWithText("书写练习").performClick()
        compose.waitForIdle()

        // 直达书写道场：标题 + 默认选中「あ」，不是五十音图
        compose.onNodeWithText("书写道场").assertIsDisplayed()
        compose.onNodeWithText("描写「あ」").assertIsDisplayed()
        compose.onNodeWithText("已画 0 笔").assertIsDisplayed()
        compose.onAllNodesWithText("片假名").fetchSemanticsNodes().isNotEmpty().let { assert(it) { "缺少平/片假名切换" } }

        val a = units.first { it.ch == "あ" }
        compose.onNodeWithText("${a.strokes.size} 笔 · 从红点起笔").assertIsDisplayed()

        // 看笔顺：动画可播完，且不会把笔迹吞掉 / 卡死 UI
        compose.onNodeWithText("看笔顺").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已画 0 笔").assertIsDisplayed()

        // 真实触摸逐笔画满全部笔画
        drawGuide(a)
        compose.onNodeWithText("已画 ${a.strokes.size} 笔").assertIsDisplayed()

        // 完成 → 逐笔评分 ≥ 75，给出「太棒了！」与四维指标
        compose.onNodeWithText("完成").performClick()
        compose.waitForIdle()
        val scoreNode = compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes().firstOrNull()
        assert(scoreNode != null) { "完成后没有出现「评分 N 分 · advice」" }
        val scoreText = scoreNode!!.config.getOrNull(SemanticsProperties.Text)!!.first().text
        val score = Regex("评分 (\\d+) 分").find(scoreText)?.groupValues?.get(1)?.toInt() ?: -1
        assert(score >= 75) { "沿标准笔迹手绘应 ≥75 分，实际 $score：$scoreText" }
        compose.onNodeWithText("太棒了！").assertIsDisplayed()
        compose.onNodeWithText("形状").assertExists()
        compose.onNodeWithText("起笔").assertExists()

        // 重写：清空笔迹并收起评分面板
        compose.onNodeWithText("重写").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已画 0 笔").assertIsDisplayed()
        assert(compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes().isEmpty()) { "重写后评分面板应收起" }
    }

    @Test
    fun e2e_write_02_script_toggle_and_kana_picker_update_target_and_origin() {
        boot()
        compose.onNodeWithText("书写练习").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("描写「ア」").assertIsDisplayed()

        compose.onNodeWithText("平假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("描写「あ」").assertIsDisplayed()

        // 横向选择条切到「か」：标题与字源提示一起更新
        compose.onNodeWithText("か").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("描写「か」").assertIsDisplayed()
        compose.onNodeWithText("字源：加 → か").assertIsDisplayed()
    }

    @Test
    fun e2e_write_03_chart_detail_dialog_can_jump_into_writing_selected_kana() {
        boot()
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("あ").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("写一写").assertIsDisplayed()
        compose.onNodeWithText("写一写").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("书写道场").assertIsDisplayed()
        compose.onNodeWithText("描写「あ」").assertIsDisplayed()
        compose.onNodeWithTag("write-canvas").assertExists()

        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
    }

    @Test
    fun e2e_write_04_write_canvas_rejects_taps_and_counts_only_real_strokes() {
        boot()
        compose.onNodeWithText("书写练习").performClick()
        compose.waitForIdle()

        // 在格子中心单击（没有拖动）不应计入笔画
        compose.onNodeWithTag("write-canvas").performTouchInput {
            down(center)
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithText("已画 0 笔").assertIsDisplayed()

        // 写一笔 30dp 的短线 → 已画 1 笔，但答案不足 75 分 → 再来一次
        compose.onNodeWithTag("write-canvas").performTouchInput {
            down(center + Offset(-80f, -40f))
            moveTo(center + Offset(-30f, -10f))
            moveTo(center + Offset(10f, 20f))
            up()
        }
        compose.waitForIdle()
        compose.onNodeWithText("已画 1 笔").assertIsDisplayed()

        compose.onNodeWithText("完成").performClick()
        compose.waitForIdle()
        val nodes = compose.onAllNodes(matcherStartingWith("评分")).fetchSemanticsNodes()
        assert(nodes.isNotEmpty()) { "完成描写后缺少评分文本" }
        val scoreText = nodes.first().config.getOrNull(SemanticsProperties.Text)!!.first().text
        val low = Regex("评分 (\\d+) 分").find(scoreText)?.groupValues?.get(1)?.toInt() ?: 100
        assert(low < 75) { "乱画一笔不应通过（阈值 75），实际 $scoreText" }
        compose.onNodeWithText("再练一次！").assertIsDisplayed()
    }

    @Test
    fun e2e_write_05_reversed_first_stroke_shows_per_stroke_hint_and_rewrite_clears_it() {
        boot()
        compose.onNodeWithText("书写练习").performClick()
        compose.waitForIdle()

        val a = units.first { it.ch == "あ" }
        val node = compose.onNodeWithTag("write-canvas")
        val size = node.fetchSemanticsNode().size
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val s = minOf(w, h) / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f

        // 第一笔倒着画，其余笔画沿标准轨迹描红
        val strokes = listOf(a.strokes.first().reversed()) + a.strokes.drop(1)
        strokes.forEach { stroke ->
            val pts = stroke.map { Offset(ox + it.x * s, oy + it.y * s) }
            val sampled = pts.chunked((pts.size / 24).coerceAtLeast(1)).map { it.first() } + pts.last()
            node.performTouchInput {
                down(sampled.first())
                sampled.drop(1).forEach { moveTo(it) }
                up()
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("完成").performClick()
        compose.waitForIdle()

        // v3.5.0 逐笔指错：不是泛泛的「方向反了」，而是点名第 1 笔
        compose.onNodeWithText("再改一改这几笔").assertExists()
        compose.onNodeWithText("第 1 笔方向反了，从红点起笔", substring = true).assertExists()

        // 重写 → 评分面板与逐笔提示一起收起
        compose.onNodeWithText("重写").performClick()
        compose.waitForIdle()
        assert(compose.onAllNodesWithText("再改一改这几笔").fetchSemanticsNodes().isEmpty()) { "重写后逐笔提示应收起" }
        compose.onNodeWithText("已画 0 笔").assertIsDisplayed()
    }
}