package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Anime2
import com.kana.app.core.KanaUnit
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaGate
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
 * v1.0 开源版合规与「无付费」门禁（Robolectric 真 Android + 真实触摸）：
 * 1) 首启儿童隐私告知：不勾选不能开始；同意后落库并进入首页；
 * 2) 46 集小剧场全部免费：目录无「会员/解锁」字样，第 46 集可直接打开；
 * 3) 家长报告必须过家长验证，展示真实的小剧场进度数据（读 theater_done）；
 * 4) 背景音乐 / 音效开关落库。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class CommercialTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private fun freshRepo(): Repo = Repo(KanaDb(context)).also { it.resetAll() }

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsPart(text: String): Boolean =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun bootGate(repo: Repo) {
        val speaker = Speaker(context)
        compose.setContent { KanaTheme { KanaGate(units, repo, speaker, Voice(context), onExit = {}) } }
        compose.waitForIdle()
    }

    private fun bootApp(repo: Repo, autoplay: String = "0") {
        repo.setSetting("theater_autoplay", autoplay)
        val speaker = Speaker(context)
        compose.setContent { KanaTheme { AppRoot(units, repo, speaker, Voice(context)) } }
        compose.waitForIdle()
    }

    /** 读家长验证面板上的算式并算出答案（解析 UI 上真实渲染的文字，不依赖固定题库下标） */
    private fun readGateAnswer(): Int {
        val node = compose.onNodeWithTag("parentQuestion").fetchSemanticsNode()
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
        val m = Regex("(\\d+)\\s*×\\s*(\\d+)").find(text)
            ?: throw AssertionError("家长验证题面解析失败：$text")
        return m.groupValues[1].toInt() * m.groupValues[2].toInt()
    }

    // ------------------------------------------------------------ 1) 首启告知

    @Test
    fun consent_gate_blocks_until_checked_then_persists_and_enters_home() {
        val repo = freshRepo()
        bootGate(repo)

        compose.onNodeWithTag("consentAgree").assertIsNotEnabled()
        compose.onNodeWithText("儿童个人信息保护提示").assertIsDisplayed()
        assertTrue("未同意前不应进入首页", !exists("开始学习"))

        compose.onNodeWithTag("consentCheck").performClick()
        compose.onNodeWithTag("consentAgree").assertIsEnabled().performClick()
        compose.waitForIdle()

        compose.onNodeWithText("开始学习").assertIsDisplayed()
        assertEquals("1", repo.getSetting("consent_v1", "0"))
        assertTrue("同意事件要落库（CONSENT）", repo.totalEvents() >= 1)
    }

    @Test
    fun consent_policy_and_terms_open_in_app() {
        bootGate(freshRepo())
        compose.onNodeWithTag("consentPrivacy").performClick()
        compose.waitForIdle()
        assertTrue(existsPart("本应用不注册账号"))
        compose.onNodeWithText("我已阅读").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("consentTerms").performClick()
        compose.waitForIdle()
        assertTrue(existsPart("用户协议"))
        assertTrue(existsPart("全部功能永久免费"))
        assertTrue("开源版协议不应再出现付费条款", !existsPart("会员购买"))
    }

    // ------------------------------------------------------------ 2) 开源免费：无会员墙

    @Test
    fun all_46_episodes_are_free_no_vip_gate() {
        val repo = freshRepo()
        bootApp(repo)
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()

        // 目录明确标注「全部免费」，整页不应出现会员/解锁字样
        assertTrue(exists("全部免费"))
        assertTrue("开源版目录不应出现会员字样", !existsPart("会员"))
        assertTrue("开源版目录不应出现解锁字样", !existsPart("解锁"))

        // 第 46 集（旧版会员墙之后的内容）现在可以直接打开播放
        val ep46 = Anime2.episodes.last()
        assertEquals(46, ep46.no)
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_e46"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_e46").performClick()
        compose.waitForIdle()
        assertTrue("第 46 集应直接进入播放页", existsPart("第 46 集"))
        assertTrue("播放页应显示本集新字", exists(ep46.kana))
    }

    // ------------------------------------------------------------ 3) 家长报告

    @Test
    fun parent_report_requires_gate_and_shows_real_theater_stats() {
        val repo = freshRepo()
        repo.setSetting("theater_done", "e01,e02")
        bootApp(repo)
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()

        // 验证前看不到报告正文
        assertTrue("未通过家长验证不应展示报告", !exists("学习总览"))
        val ans = readGateAnswer()
        compose.onNodeWithTag("parentAnswer").performTextInput(ans.toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("parentReport").assertExists()
        assertTrue(exists("学习总览"))
        assertTrue("报告应显示真实小剧场进度", exists("已看 2 / 46 集"))
        assertTrue(exists("近 7 天学习"))
        assertTrue(exists("给家长的建议"))
        assertTrue(existsPart("全部 46 集免费"))
        assertTrue("开源版报告不应出现会员方案", !existsPart("当前方案："))
    }

    // ------------------------------------------------------------ 4) 音频开关

    @Test
    fun bgm_and_sfx_switches_persist() {
        val repo = freshRepo()
        bootApp(repo)
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("1", repo.getSetting("bgm", "1"))
        compose.onNodeWithTag("bgmSwitch").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals("0", repo.getSetting("bgm", "1"))
        assertTrue(exists("互动音效"))
    }
}