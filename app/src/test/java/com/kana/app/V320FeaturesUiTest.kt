package com.kana.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Anime2
import com.kana.app.core.Confusables
import com.kana.app.ui.BeatKind
import com.kana.app.ui.Director
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaMotion
import com.kana.app.ui.KanaTheme
import org.junit.After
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
 * v3.2.0 三项 P1 迭代的 UI / 纯逻辑回归（Robolectric + Compose）：
 * 1) 形近字对比卡：五十音图入口 → 对比弹窗（平/片假名分段）→ 选字详情的「易混：」提示；
 * 2) 减少动画：家长设置开关 → 持久化 → KanaMotion.enabled/calm 立即生效；
 * 3) 家长设置里的「学习进度备份」卡与版本号「3.3.0」（v3.2.0 引入；SAF 全流程见 [BackupUiTest]）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class V320FeaturesUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var repo: Repo? = null
    private var epoch by mutableIntStateOf(0)

    @After
    fun tearDown() {
        KanaMotion.reduceMotion = false
        KanaMotion.animated = true
    }

    private fun boot(resetMotionSetting: String? = "0"): Repo {
        val r = Repo(KanaDb(context)).also { it.resetAll() }
        resetMotionSetting?.let { r.setSetting("reduce_motion", it) }
        repo = r
        compose.setContent {
            KanaTheme {
                androidx.compose.runtime.key(epoch) { AppRoot(ContentRepository.load(context), r, Speaker(context), Voice(context)) }
            }
        }
        compose.waitForIdle()
        return r
    }

    private fun openSettings() {
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
    }

    // ------------------------------------------------------------ 形近字对比卡

    @Test
    fun confusable_compare_cards_open_from_chart_and_filter_by_script() {
        boot()
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()

        // 入口卡存在且显示平假名组数（6 组）
        compose.onNodeWithTag("confusableEntry").assertIsDisplayed()
        compose.onNodeWithText("易混假名对比卡").assertExists()
        compose.onNodeWithText("${Confusables.forScript("hiragana").size} 组").assertExists()

        // 打开平假名对比卡：ぬ/め 组可见，点字听发音不崩
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_h_nu_me").assertExists()
        compose.onNodeWithTag("confusable_h_ne_re_wa").assertExists()
        compose.onNodeWithText("ぬ 的结尾要多绕一个小圈；め 是「女」的草书，写到中间就收笔，没有圈。").assertExists()
        compose.onNodeWithTag("compare_ぬ").performClick()
        compose.waitForIdle()
        // 关闭对比卡
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_h_nu_me").assertDoesNotExist()

        // 切到片假名：入口显示片假名组数，弹窗里能看到 シ/ツ 与 ソ/ン
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("${Confusables.forScript("katakana").size} 组").assertExists()
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusable_k_shi_tsu").assertExists()
        compose.onNodeWithTag("confusable_k_so_n").assertExists()
        compose.onNodeWithText("シ（shi）两点偏竖排、长撇从左下往右上挑；ツ（tsu）两点偏横排、长撇从右上往左下撇。").assertExists()
        compose.onNodeWithTag("compare_ツ").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
    }

    @Test
    fun kana_detail_dialog_shows_confusable_hint_and_still_writes() {
        boot()
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()

        // 点 ツ（属于 シ/ツ 组）→ 详情弹窗应有「易混：シ 很像」提示，且「写一写」仍可点
        compose.onNodeWithText("ツ").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("detailConfusableHint").assertExists()
        compose.onNodeWithText("易混：シ 很像", substring = true).assertExists()
        compose.onNodeWithText("写一写").assertIsDisplayed()

        compose.onNodeWithContentDescription("关闭").performClick()
        compose.waitForIdle()

        // 点 ア（不在任何对比组）→ 不显示「易混：」
        compose.onNodeWithText("ア").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("detailConfusableHint").assertDoesNotExist()
        compose.onNodeWithContentDescription("关闭").performClick()
    }

    // ------------------------------------------------------------ 减少动画

    @Test
    fun reduce_motion_switch_persists_and_gates_kana_motion_immediately() {
        val r = boot(resetMotionSetting = "0")
        assertFalse("默认开启动效", KanaMotion.reduceMotion)
        assertTrue(KanaMotion.enabled)
        assertFalse(KanaMotion.calm)

        openSettings()
        compose.onNodeWithTag("reduceMotionSwitch").performScrollTo().assertIsOff()
        compose.onNodeWithText("减少动画").assertExists()

        // 打开开关：立即停动效 + 落库 "1"
        compose.onNodeWithTag("reduceMotionSwitch").performClick()
        compose.waitForIdle()
        assertEquals("1", r.getSetting("reduce_motion", ""))
        compose.onNodeWithTag("reduceMotionSwitch").assertIsOn()
        assertTrue(KanaMotion.reduceMotion)
        assertFalse(KanaMotion.enabled)
        assertTrue(KanaMotion.calm)

        // 关掉开关：恢复动效 + 落库 "0"
        compose.onNodeWithTag("reduceMotionSwitch").performClick()
        compose.waitForIdle()
        assertEquals("0", r.getSetting("reduce_motion", ""))
        compose.onNodeWithTag("reduceMotionSwitch").assertIsOff()
        assertFalse(KanaMotion.reduceMotion)
        assertTrue(KanaMotion.enabled)
    }

    @Test
    fun reduce_motion_setting_is_applied_on_cold_start() {
        boot(resetMotionSetting = "1")
        assertTrue("冷启动读到 reduce_motion=1 应直接停动效", KanaMotion.reduceMotion)
        assertFalse(KanaMotion.enabled)
        openSettings()
        compose.onNodeWithTag("reduceMotionSwitch").performScrollTo().assertIsOn()
    }

    @Test
    fun calm_shot_flattens_every_beat_kind() {
        // 纯函数：无论哪一拍、哪个时间点，「减少动画」下镜头都必须退化为静止全景
        for (kind in BeatKind.entries) {
            for (t in listOf(0f, 0.05f, 0.3f, 0.5f, 0.77f, 1f)) {
                val raw = Director.shot(kind, t)
                val calm = Director.calm(raw)
                assertEquals("$kind@$t zoom", 1.0, calm.zoom.toDouble(), 0.0)
                assertEquals("$kind@$t panX", 0.0, calm.panX.toDouble(), 0.0)
                assertEquals("$kind@$t panY", 0.0, calm.panY.toDouble(), 0.0)
                assertEquals("$kind@$t shake", 0.0, calm.shake.toDouble(), 0.0)
                assertEquals("$kind@$t flash", 0.0, calm.flash.toDouble(), 0.0)
                assertEquals("$kind@$t lines", 0.0, calm.lines.toDouble(), 0.0)
                assertEquals("$kind@$t bob", 0.0, calm.bob.toDouble(), 0.0)
                assertEquals("$kind@$t actorZoom", 1.0, calm.actorZoom.toDouble(), 0.0)
            }
        }
        // 原始镜头（不开减少动画）确实有强动效 —— 证明 calm() 不是空操作
        assertTrue(Director.shot(BeatKind.SHOUT, 0.02f).shake > 5f)
        assertTrue(Director.shot(BeatKind.SHOUT, 0.02f).flash > 0.2f)
        assertTrue(Director.shot(BeatKind.SPELL, 0.1f).panX != 0f)
    }

    @Test
    fun reduce_motion_theater_still_plays_with_static_shot() {
        // 减少动画下小剧场不能坏：照样能开演、照样停在第 1 句等「下一句」（只是镜头退化为静止全景）
        boot(resetMotionSetting = "1")
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
        val ep = Anime2.episodes[0]
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_${ep.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_${ep.id}").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("▶ 开演").assertExists()
        compose.onNodeWithContentDescription("开演").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(5000)
        compose.waitForIdle()
        compose.onNodeWithText("「あ」！").assertExists()
        compose.onNodeWithText("下一句").assertExists()
        compose.onNodeWithText("下一句").performClick()
        compose.mainClock.advanceTimeBy(4000)
        compose.waitForIdle()
        compose.onNodeWithText("あさ！").assertExists()
    }

    // ------------------------------------------------------------ 家长设置：备份入口 & 版本号

    @Test
    fun settings_exposes_backup_card_and_version_3_2_0() {
        boot()
        openSettings()
        compose.onNodeWithTag("settingsBackup").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("学习进度备份").assertExists()
        compose.onNodeWithTag("backupExport").assertIsDisplayed()
        compose.onNodeWithTag("backupImport").assertIsDisplayed()
        compose.onNodeWithTag("backupMessage").assertDoesNotExist()

        compose.onNodeWithText(com.kana.app.core.AppInfo.VERSION).performScrollTo().assertExists()
    }
}