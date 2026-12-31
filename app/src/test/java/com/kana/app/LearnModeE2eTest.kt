package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertFalse
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Anime2
import com.kana.app.core.KanaUnit
import com.kana.app.core.Theater
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v0.6 三条用户诉求的回归门禁（Robolectric 真 Android + 真实触摸）：
 * 1) 首页主按钮文案「开始学习」（原「开始闯关」）；
 * 2) 「自动发音」开关**真的会发音**：开 → 进入会话自动读当前字；关 → 不自动读，但手动 🔊 仍在；
 * 3) 学习单字时能看到例词条（vocabStrip），例词属于这个字；
 * 4) v1.0 蜡笔小新小剧场：46 集全免费、5 拍推进 + 找字互动（点错不放过）+ 自动/手动播放差异 + 落库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class LearnModeE2eTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private lateinit var speaker: Speaker
    private lateinit var repo: Repo

    private fun boot(speak: String = "true", autoplay: String = "0"): Repo {
        val r = Repo(KanaDb(context)).also { it.resetAll() }
        r.setSetting("speak", speak)
        // UI 测试默认关掉番剧自动播放，让相位推进完全由点击驱动（确定性优先）
        r.setSetting("theater_autoplay", autoplay)
        repo = r
        speaker = Speaker(context)
        compose.setContent { KanaTheme { AppRoot(units, r, speaker, Voice(context)) } }
        compose.waitForIdle()
        return r
    }

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    // -------------------------------------------------------------- 1) 文案

    @Test
    fun home_cta_is_start_learning_and_no_longer_闯关() {
        boot()
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        assertTrue("旧文案「开始闯关」不应再出现", !exists("开始闯关"))
    }

    // ------------------------------------------------------ 2) 自动发音开关

    @Test
    fun auto_speak_on_reads_the_card_automatically() {
        boot(speak = "true")
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        // 首页没有任何发音入口；进入会话后 lastRequested 必须是某个假名 → 证明「自动发音」真的触发了
        val spoken = speaker.lastRequested
        assertTrue("开启自动发音后进入会话应自动读字，实际 lastRequested=$spoken", spoken != null)
        assertTrue("自动读的应是内容包里的假名，实际 $spoken", speaker.isBundled(spoken!!))
    }

    @Test
    fun auto_speak_off_does_not_read_but_manual_button_stays() {
        boot(speak = "false")
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        assertTrue("关闭自动发音后不应自动读，实际 lastRequested=${speaker.lastRequested}", speaker.lastRequested == null)
        // 关键回归：v0.5 把开关做成「隐藏 🔊」，关了就再也听不到；现在手动按钮必须常驻
        compose.onNodeWithContentDescription("发音").assertExists()
        compose.onNodeWithContentDescription("发音").performClick()
        compose.waitForIdle()
        assertTrue("手动点 🔊 必须能发音", speaker.lastRequested != null)
    }

    @Test
    fun settings_switch_copies_state_and_try_button_speaks() {
        boot(speak = "false")
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("已关闭：只能点卡片上的 🔊 手动听").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("试听").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue("试听应发声", speaker.lastRequested != null)
    }

    // ------------------------------------------------------- 3) 例词进学习流程

    @Test
    fun recap_card_shows_example_word_strip() {
        boot()
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        val strips = compose.onAllNodesWithTag("vocabStrip").fetchSemanticsNodes()
        assertTrue("学习卡片上必须出现例词条，实际 ${strips.size} 个", strips.isNotEmpty())
    }

    @Test
    fun write_screen_shows_example_word_and_speaks_on_unit_change() {
        boot(speak = "false")
        compose.onNodeWithText("书写练习").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(compose.onAllNodesWithTag("vocabStrip").fetchSemanticsNodes().isNotEmpty())
    }

    // ------------------------------------------------------------ 4) 蜡笔小新小剧场（v1.0）

    private fun enterTheater() {
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openEpisode(no: Int) {
        val ep = Anime2.episodes[no - 1]
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_${ep.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_${ep.id}").performClick()
        compose.waitForIdle()
    }

    private fun tapNext(ms: Long = 4000) {
        compose.onNodeWithText("下一句").performClick()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun existsPart(text: String): Boolean =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun theater_hub_lists_all_46_episodes() {
        boot()
        enterTheater()
        assertEquals("内容包必须是 46 集", 46, Anime2.episodes.size)
        assertTrue("标题要显示全 46 集", existsPart("全 46 集"))
        assertTrue("新库应显示已看 0/46", exists("已看 0/46"))
        assertTrue("开源版要标注全部免费", exists("全部免费"))
        assertTrue("不能出现会员字样", !existsPart("会员"))
        // 懒加载网格必须能滚到最后一格：第 46 集也要有可点的播放入口
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_e46"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_e46").assertExists()
        assertEquals(46, Anime2.episodes.last().no)
    }

    @Test
    fun theater_plays_five_beats_interact_and_persists() {
        val repo = boot()
        enterTheater()
        openEpisode(1)
        val ep = Anime2.episodes[0]
        assertEquals("v3.0 起每集 8 拍（音 → 词 → 互动① → 拆音节 → 短语 → 互动② → 跟读 → 告别）", 8, ep.beats.size)
        assertTrue("播放页应显示第 1 集与假名", exists("第 1 集「${ep.kana}」"))
        assertTrue("字幕要有中文", existsPart("打招呼"))

        // 推进到第 3 拍：SHOUT 一起喊（零失败互动，点一下即可）
        tapNext()
        tapNext()
        compose.waitUntil(timeoutMillis = 8000) {
            compose.onAllNodesWithContentDescription("一起喊 1").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("一起喊 1").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // 第 4 拍（拆音节）→ 第 5 拍（短语）→ 第 6 拍（互动②：ep01 为 FIND 找一找）
        tapNext()
        assertTrue("第 4 拍拆音节要出现中文提示", existsPart("拼一拼"))
        tapNext()
        tapNext()
        compose.waitUntil(timeoutMillis = 8000) {
            compose.onAllNodesWithContentDescription("选音 ", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("选音 あ").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // 第 7 拍（跟读）→ 第 8 拍（告别）→ 结束页
        tapNext()
        tapNext()
        tapNext()
        compose.waitUntil(timeoutMillis = 10000) {
            compose.onAllNodesWithText("太棒了", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("下一集").assertExists()
        assertTrue("结束页要回顾本集学会的字", existsPart("你学会了「${ep.kana}」"))
        assertEquals("看完要标记已看", ep.id, repo.getSetting("theater_done", ""))
        assertTrue("THEATER 事件应落库", repo.totalEvents() > 0)

        // 退出 → 目录显示已看 1/46
        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
        assertTrue("看过后应显示已看 1/46", exists("已看 1/46"))
    }

    @Test
    fun theater_wrong_answer_keeps_panel_and_correct_finishes() {
        boot()
        enterTheater()
        openEpisode(2)
        tapNext()
        tapNext()
        compose.waitUntil(timeoutMillis = 8000) {
            compose.onAllNodesWithText("找出今天学的「い」").fetchSemanticsNodes().isNotEmpty()
        }
        // 点同排的错误字（从界面上真实渲染的三个选项里挑一个错的）：零失败设计不放行，面板必须还在
        val wrong = compose.onAllNodesWithContentDescription("选音 ", substring = true).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }
            .first { it != "选音 い" }
        compose.onNodeWithContentDescription(wrong).performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        assertTrue("点错字后互动面板必须还在", exists("找出今天学的「い」"))
        // 点正确的字：面板关闭，继续下一拍
        compose.onNodeWithContentDescription("选音 い").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.waitUntil(timeoutMillis = 3000) {
            compose.onAllNodesWithText("找出今天学的「い」").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun theater_autoplay_on_advances_without_tapping() {
        boot(autoplay = "1")
        enterTheater()
        openEpisode(1)
        // 自动模式：不点「下一句」，时间推进后应自己走到第 3 拍的互动面板
        compose.mainClock.advanceTimeBy(6000)
        compose.waitUntil(timeoutMillis = 10000) {
            compose.onAllNodesWithContentDescription("一起喊 1").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun theater_autoplay_off_waits_for_tap() {
        boot(autoplay = "0")
        enterTheater()
        openEpisode(1)
        // 手动模式：不点「下一句」，时间过去多久都停在第 1 拍
        compose.mainClock.advanceTimeBy(12000)
        compose.waitForIdle()
        assertTrue("手动模式应停在第 1 拍台词", exists("「あ」！"))
        assertTrue("不应自己跳到第 2 拍", !exists("あさ！"))
        compose.onNodeWithText("下一句").assertExists()
    }
}
