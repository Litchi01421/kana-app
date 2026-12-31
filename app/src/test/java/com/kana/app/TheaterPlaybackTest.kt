package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Anime2
import com.kana.app.core.KanaUnit
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.1 播放控制回归门禁（用户差评：「一进去就自动播放，速度非常快且无法回退」）。
 *
 * 要锁死的六件事：
 *  1. 进集**不自动播**，画面停在第一拍，中央给「▶ 开演」；
 *  2. 点开演才开声，且只播这一拍，播完停住等你点「下一句」；
 *  3. 「◀ 上一句」能真的回到上一拍（不是从头重播整集）；
 *  4. 8 个进度点可以点任意一句跳转（真·可回退）；
 *  5. 速度档 慢/标准/快 会落库，下次进来还是这一档；
 *  6. 播放器里也能开关自动播放，关掉后不会再自己跑。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class TheaterPlaybackTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)
    private lateinit var repo: Repo

    private fun boot(auto: Boolean = false): Repo {
        val r = Repo(KanaDb(context)).also { it.resetAll() }
        r.setSetting("consent_onboarding_done", "1")
        r.setSetting("consent_v1", "1")
        r.setSetting("theater_autoplay", if (auto) "1" else "0")
        repo = r
        compose.setContent { KanaTheme { AppRoot(units, r, Speaker(context), Voice(context)) } }
        compose.waitForIdle()
        return r
    }

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsPart(text: String): Boolean =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun openEp01() {
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
        val ep = Anime2.episodes[0]
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_${ep.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_${ep.id}").performClick()
        compose.waitForIdle()
    }

    private fun tick(ms: Long = 4000) {
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    @Test
    fun entering_an_episode_does_not_play_by_itself() {
        boot()
        openEp01()
        assertTrue("进集应停在第一拍画面", exists("「あ」！"))
        assertTrue("应有明确的「▶ 开演」入口", exists("▶ 开演"))
        assertTrue("应提示点了才开始", existsPart("从第 1 句开始"))
        // 时间过去很久也不该自己跳到第 2 句
        tick(12000)
        assertTrue("应仍停在第一拍", exists("「あ」！"))
        assertFalse("不应自己跑到第 2 拍", exists("あさ！"))
    }

    @Test
    fun start_plays_only_this_beat_then_waits() {
        boot()
        openEp01()
        compose.onNodeWithContentDescription("开演").performClick()
        compose.waitForIdle()
        tick(5000)
        // 一拍播完就停住：还在第 1 句，没有自己往下跑
        assertTrue("开演后仍应停在第 1 句", exists("「あ」！"))
        assertFalse("不应自动进第 2 句", exists("あさ！"))
        assertTrue("开演按钮应消失", !exists("▶ 开演"))
        assertTrue("应出现「下一句」手动推进", exists("下一句"))
    }

    @Test
    fun prev_button_really_goes_back_one_beat() {
        boot()
        openEp01()
        compose.onNodeWithText("下一句").performClick()
        tick()
        assertTrue("第 1 次下一句应到第 2 拍", exists("あさ！"))
        compose.onNodeWithText("下一句").performClick()
        tick()
        assertTrue("第 2 次下一句应到第 3 拍", exists("いっしょに さけぼう！"))

        // 回退一格：必须回到第 2 拍，而不是重头播
        compose.onNodeWithText("◀ 上一句").performClick()
        tick()
        assertTrue("上一句应回到第 2 拍", exists("あさ！"))
        assertFalse("不应回到第 1 拍", exists("「あ」！"))

        compose.onNodeWithText("◀ 上一句").performClick()
        tick()
        assertTrue("再退一格应回到第 1 拍", exists("「あ」！"))
    }

    @Test
    fun progress_dots_jump_to_any_beat() {
        boot()
        openEp01()
        // 直接跳到第 5 句（短语）
        compose.onNodeWithContentDescription("第 5 句").performClick()
        tick()
        assertTrue("应跳到第 5 拍短语", exists("あさの そら"))
        assertTrue("底部计数应同步", exists("第 5/8 句"))
        // 跳到第 8 句（告别）
        compose.onNodeWithContentDescription("第 8 句").performClick()
        tick()
        assertTrue("应跳到第 8 拍告别", exists("また ね！ あ"))
        // 再跳回第 1 句
        compose.onNodeWithContentDescription("第 1 句").performClick()
        tick()
        assertTrue("应能跳回第 1 拍", exists("「あ」！"))
    }

    @Test
    fun speed_chips_persist() {
        val r = boot()
        openEp01()
        compose.onNodeWithText("慢").performClick()
        compose.waitForIdle()
        assertEquals("慢档应落库", "0", r.getSetting("theater_speed", ""))
        compose.onNodeWithText("快").performClick()
        compose.waitForIdle()
        assertEquals("快档应落库", "2", r.getSetting("theater_speed", ""))
        compose.onNodeWithText("标准").performClick()
        compose.waitForIdle()
        assertEquals("标准档应落库", "1", r.getSetting("theater_speed", ""))
    }

    @Test
    fun autoplay_toggle_inside_player_turns_it_off_for_real() {
        val r = boot(auto = true)
        openEp01()
        // 自动开着：进来就开始自己播，拍数会往前走
        tick(7000)
        assertTrue("自动播放应已越过第 1 拍", exists("あさ！") || exists("いっしょに さけぼう！"))
        // 点「自动 开」关掉
        compose.onNodeWithText("⚡自动 开").performClick()
        compose.waitForIdle()
        assertEquals("关掉后应落库为 0", "0", r.getSetting("theater_autoplay", ""))
        assertTrue("按钮文案应变成关", exists("⚡自动 关"))
        // 关掉后停在当前拍，不再自己跑（9 秒足够走完剩下的每一拍，若还在推进就会看到结算页）
        compose.mainClock.advanceTimeBy(9000)
        compose.waitForIdle()
        assertFalse("关掉自动后不应一路跑到结算页", existsPart("太棒了"))
        assertTrue("关掉后应停在某一拍上（还有「下一句」可点）", exists("下一句"))
    }

    @Test
    fun replay_button_is_available_and_harmless() {
        boot()
        openEp01()
        compose.onNodeWithContentDescription("再听这句").performClick()
        tick(3000)
        assertTrue("重听后仍在第 1 拍", exists("「あ」！"))
    }

    /** 8 个进度点必须都真实存在（回退 UI 的物理基础） */
    @Test
    fun eight_progress_dots_exist() {
        boot()
        openEp01()
        for (i in 1..8) {
            val nodes = compose.onAllNodesWithContentDescription("第 $i 句").fetchSemanticsNodes()
            assertTrue("缺少第 $i 句的进度点", nodes.isNotEmpty())
        }
        val labels = compose.onAllNodesWithContentDescription("第 ", substring = true).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() }
        assertTrue("进度点数量应为 8：$labels", labels.size == 8)
    }
}
