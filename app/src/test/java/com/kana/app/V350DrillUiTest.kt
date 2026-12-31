package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Card
import com.kana.app.core.CardState
import com.kana.app.core.KanaUnit
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import com.kana.app.ui.SessionScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.5.0 错题小复习（非 FSRS 专项会话）UI 契约：
 * 1) persistFsrs=false 时答对/答错只留 drill 事件，不写 card_state、不写 review_log；
 * 2) 家长报告里出现「错题小复习」卡（数量 + 一键开始），点击进入专项会话且不改动任何卡片进度。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class V350DrillUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private fun readGateAnswer(): Int {
        val node = compose.onNodeWithTag("parentQuestion").fetchSemanticsNode()
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
        val m = Regex("(\\d+)\\s*×\\s*(\\d+)").find(text) ?: throw AssertionError("家长验证题面解析失败：$text")
        return m.groupValues[1].toInt() * m.groupValues[2].toInt()
    }

    @Test
    fun drill_session_without_fsrs_only_leaves_event_trail() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        val target = units.first { it.ch == "あ" }
        val cards = listOf(Card(cardIdOf(target.id, Skill.RECOG), target.id, Skill.RECOG, isNew = false))
        compose.setContent {
            KanaTheme {
                SessionScreen(
                    cards = cards,
                    units = units.associateBy { it.id },
                    allUnits = units,
                    repo = repo,
                    speaker = speaker,
                    speakEnabled = false,
                    persistFsrs = false,
                    onExit = {},
                    onDone = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText(target.romaji, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("过关！").assertExists()

        assertTrue("专项会话不应写 card_state", repo.states().isEmpty())
        assertTrue("专项会话不应写 review_log", repo.exportBackup().reviews.isEmpty())
        assertEquals("只应留下 1 条 drill 事件", 1, repo.totalEvents())
        assertEquals("今天正确率统计不应被专项会话污染", 0 to 0, repo.todayStats())
    }

    @Test
    fun parent_report_offers_wrong_drill_and_starts_it_from_yesterdays_miss() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        repo.setSetting("theater_autoplay", "0")
        val target = units.first { it.ch == "あ" }
        val cid = cardIdOf(target.id, Skill.RECOG)
        val yesterday = System.currentTimeMillis() - 26L * 3600 * 1000
        repo.upsert(
            CardState(cid, 4.0, 5.0, System.currentTimeMillis() + 5L * 24 * 3600 * 1000, reps = 3, lapses = 0, lastRating = 3, lastReviewedAt = yesterday),
        )
        repo.logReview(cid, "RECOG", false, 2, at = yesterday)
        val statesBefore = repo.states()
        val todayBefore = repo.todayStats()
        val reviewsBefore = repo.exportBackup().reviews.size

        val speaker = Speaker(context)
        compose.setContent { KanaTheme { AppRoot(units, repo, speaker, Voice(context)) } }
        compose.waitForIdle()

        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("parentAnswer").performTextInput(readGateAnswer().toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("错题小复习").assertExists()
        compose.onNodeWithText("最近有 1 道错题等你再练一次").assertExists()
        compose.onNodeWithTag("wrongDrillBtn").performClick()
        compose.waitForIdle()

        // 专项会话第一张就是昨天错的那张认读卡：答对后页面出现「过关！」，但不落任何 FSRS / 流水
        compose.onNodeWithText(target.romaji, useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("过关！").assertExists()
        assertEquals("专项会话不应改动卡片状态", statesBefore, repo.states())
        assertEquals("专项会话不应新增 review_log", reviewsBefore, repo.exportBackup().reviews.size)
        assertEquals("今日统计不应被污染", todayBefore, repo.todayStats())
        assertTrue("应追加 drill 事件留痕", repo.totalEvents() >= 1)
    }
}
