package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.5.0 家长报告「三通道掌握 + 每行最弱通道 + 最弱 5 个假名 + 一键专项练习」UI 契约。
 * 数据全部来自真实 review_log / card_state（不造数进 UI 层）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class V350ChannelReportUiTest {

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

    private fun seedLog(repo: Repo, unitId: String, skill: Skill, correct: Int, wrong: Int, at: Long) {
        val cid = cardIdOf(unitId, skill)
        repeat(correct) { repo.logReview(cid, skill.name, true, 3, at + it) }
        repeat(wrong) { repo.logReview(cid, skill.name, false, 1, at + 100 + it) }
    }

    private fun openParentReport(repo: Repo) {
        repo.setSetting("theater_autoplay", "0")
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
    }

    @Test
    fun empty_state_shows_hints_instead_of_fake_numbers() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        openParentReport(repo)
        compose.onNodeWithText("三通道掌握").assertExists()
        assertEquals(
            "三条通道都没有数据时各显示一条「还没有练习数据」",
            3,
            compose.onAllNodesWithText("还没有练习数据").fetchSemanticsNodes().size,
        )
        compose.onNodeWithText("每行最弱的通道").assertExists()
        compose.onNodeWithText("多练几次后这里会显示每行最弱的通道").assertExists()
        compose.onNodeWithText("最弱 5 个假名").assertExists()
        compose.onNodeWithText("积累几次练习后，这里会列出最需要加强的假名").assertExists()
        assertTrue(
            "没有数据时不应出现专项练习按钮",
            compose.onAllNodesWithText("开始弱项专项练习").fetchSemanticsNodes().isEmpty(),
        )
    }

    @Test
    fun report_shows_three_channels_row_weakness_bottom5_and_weak_drill_is_non_fsrs() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val a = units.first { it.ch == "あ" }
        val ka = units.first { it.ch == "か" }
        val now = System.currentTimeMillis()
        // あ：认读 3 对 1 错（75%）、书写 1 对 2 错（33%）、听辨 3 对 0 错（100%）
        seedLog(repo, a.id, Skill.RECOG, correct = 3, wrong = 1, at = now - 5000)
        seedLog(repo, a.id, Skill.WRITE, correct = 1, wrong = 2, at = now - 4000)
        seedLog(repo, a.id, Skill.AUDIO, correct = 3, wrong = 0, at = now - 3000)
        // か：认读 2 对 1 错（66%）
        seedLog(repo, ka.id, Skill.RECOG, correct = 2, wrong = 1, at = now - 2000)
        // 认读卡 あ 精熟
        val recogId = cardIdOf(a.id, Skill.RECOG)
        repo.upsert(CardState(recogId, 4.0, 40.0, now + 30L * 24 * 3600 * 1000, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now))
        val statesBefore = repo.states()
        val reviewsBefore = repo.exportBackup().reviews.size

        openParentReport(repo)

        compose.onNodeWithText("三通道掌握").assertExists()
        // 通道汇总（认读 = あ 4 次 + か 3 次 = 7 次 5 对 → 71%，精熟 1；听辨 3 次 100%；书写 3 次 33%）
        compose.onNodeWithText("正确率 71% · 7 次作答 · 精熟 1").assertExists()
        compose.onNodeWithText("正确率 100% · 3 次作答 · 精熟 0").assertExists()
        compose.onNodeWithText("正确率 33% · 3 次作答 · 精熟 0").assertExists()
        // 每行最弱通道：あ行 → 书写 33%；か行 → 认读 66%
        compose.onNodeWithText("最弱：书写 33%").assertExists()
        compose.onNodeWithText("最弱：认读 66%").assertExists()
        // 最弱 5 个：书写 33% / 认读 66% / 认读 75% / 听辨 100%（4 条）
        compose.onNodeWithText("最弱 5 个假名").assertExists()
        compose.onNodeWithText("书写 33%").assertExists()
        compose.onNodeWithText("认读 66%").assertExists()

        // 一键专项练习 → 第一张是最弱的 あ 书写卡；不写 card_state / review_log
        compose.onNodeWithTag("weakDrillBtn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("描写「あ」", substring = true).assertExists()
        assertEquals("专项会话不应改动卡片状态", statesBefore, repo.states())
        assertEquals("专项会话不应新增 review_log", reviewsBefore, repo.exportBackup().reviews.size)
    }
}
