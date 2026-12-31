package com.kana.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Card
import com.kana.app.core.KanaUnit
import com.kana.app.core.SessionBuilder
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.ui.KanaTheme
import com.kana.app.ui.SessionScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.5.0 听音选假名（Skill.AUDIO）卡面契约：
 * 1) 卡面不露目标字形，只播内置发音（自动发音开启时自动播一遍）；4 个同文字、不同发音的假名选项；
 * 2) 答对 / 答错都写入 AUDIO 卡状态与 review_log（skill=AUDIO），错答显示正确答案并记遗忘；
 * 3) 自动发音关闭时不自动播，但「点我听一听」大按钮必须常驻可点（≥44dp，contentDescription=发音）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class V350AudioCardUiTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private var speaker: Speaker? = null

    private fun boot(card: Card, speak: Boolean = true): Repo {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val sp = Speaker(context)
        speaker = sp
        val map = units.associateBy { it.id }
        compose.setContent {
            KanaTheme {
                SessionScreen(
                    cards = listOf(card),
                    units = map,
                    allUnits = units,
                    repo = repo,
                    speaker = sp,
                    speakEnabled = speak,
                    onExit = {},
                    onDone = {},
                )
            }
        }
        compose.waitForIdle()
        return repo
    }

    private fun audioCard(unit: KanaUnit) = Card(cardIdOf(unit.id, Skill.AUDIO), unit.id, Skill.AUDIO, isNew = true)

    @Test
    fun audio_card_plays_automatically_and_correct_pick_records_audio_skill() {
        val target = units.first { it.ch == "あ" }
        val repo = boot(audioCard(target), speak = true)

        compose.onNodeWithText("听一听，选出你听到的假名").assertIsDisplayed()
        compose.onNodeWithText("听到的是哪一个？").assertIsDisplayed()
        assertTrue("进入听音卡应自动播报目标假名，实际 ${speaker!!.lastRequested}", speaker!!.lastRequested == "あ")

        // 4 个选项都在（同文字不同发音），目标字有独立 testTag
        val options = SessionBuilder.options(target, units, distinctRomaji = true)
        assertEquals(4, options.size)
        options.forEach { compose.onNodeWithTag("audio-option-${it.id}").assertExists() }
        assertTrue("听音选项不能包含同音字", options.count { it.romaji == target.romaji } == 1)

        compose.onNodeWithTag("audio-option-${target.id}").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("过关！").assertExists()
        val states = repo.states()
        assertTrue("答对后应写入 AUDIO 卡状态", states.containsKey(cardIdOf(target.id, Skill.AUDIO)))
        val reviews = repo.exportBackup().reviews
        assertEquals(1, reviews.size)
        assertEquals("AUDIO", reviews.first().skill)
        assertTrue(reviews.first().correct)
    }

    @Test
    fun audio_card_wrong_pick_reveals_answer_and_penalizes() {
        val target = units.first { it.ch == "あ" }
        val repo = boot(audioCard(target), speak = true)
        val wrong = SessionBuilder.options(target, units, distinctRomaji = true).first { it.id != target.id }

        compose.onNodeWithTag("audio-option-${wrong.id}").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("正确答案是 a").assertExists()
        assertTrue("答错不应出现「过关！」", compose.onAllNodesWithText("过关！").fetchSemanticsNodes().isEmpty())
        val st = repo.states()[cardIdOf(target.id, Skill.AUDIO)]
        assertTrue("答错应写入 AUDIO 卡状态", st != null)
        assertEquals("答错应记一次遗忘", 1, st!!.lapses)
        val r = repo.exportBackup().reviews.single()
        assertEquals("AUDIO", r.skill)
        assertFalse(r.correct)
    }

    @Test
    fun speak_off_keeps_big_manual_play_button_on_audio_card() {
        val target = units.first { it.ch == "あ" }
        boot(audioCard(target), speak = false)

        assertNull("关闭自动发音时不应自动播报，实际 ${speaker!!.lastRequested}", speaker!!.lastRequested)
        compose.onNodeWithText("点我听一听").assertIsDisplayed()
        compose.onNodeWithContentDescription("发音").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals("点大按钮必须能听到目标假名", "あ", speaker!!.lastRequested)
    }
}
