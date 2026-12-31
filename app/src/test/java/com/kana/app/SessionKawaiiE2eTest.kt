package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Card
import com.kana.app.core.KanaUnit
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.ui.KanaTheme
import com.kana.app.ui.SessionResult
import com.kana.app.ui.SessionScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 学习会话的「寓教于乐 / 学习科学」增强（v0.4）：
 * - 新字认读前展示字源提示（新朋友：平假名「あ」来自汉字「安」的草书）
 * - 答对后反馈面板给出「过关！」+ 樱花星级 + 字源复习
 * - 连对计数（连对 2 题！）
 * - 答错展示「再练一次」与正确答案，不惩罚连对
 * - 总结页三指标 + 回到首页回调 SessionResult
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class SessionKawaiiE2eTest {

    @get:Rule
    val compose = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private fun unit(ch: String) = units.first { it.ch == ch }

    private fun start(cards: List<Card>, onDone: (SessionResult) -> Unit) {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        val map = units.associateBy { it.id }
        compose.setContent {
            KanaTheme {
                SessionScreen(
                    cards = cards,
                    units = map,
                    allUnits = units,
                    repo = repo,
                    speaker = speaker,
                    speakEnabled = false,
                    onExit = {},
                    onDone = onDone,
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun new_card_shows_origin_hint_combo_counter_and_summary() {
        val a = unit("あ")
        val i = unit("い")
        val cards = listOf(
            Card(cardIdOf(a.id, Skill.RECOG), a.id, Skill.RECOG, true),
            Card(cardIdOf(i.id, Skill.RECOG), i.id, Skill.RECOG, true),
        )
        var done: SessionResult? = null
        start(cards) { done = it }

        // 未作答：提示 + 新字字源（寓教于乐：先教后考）
        compose.onNodeWithText("先想一想，再点答案").assertIsDisplayed()
        compose.onNodeWithText("新字").assertIsDisplayed()
        compose.onNodeWithText("新朋友：平假名「あ」来自汉字「安」的草书").assertIsDisplayed()
        compose.onNodeWithText("1/2").assertIsDisplayed()

        // 答对第一题
        compose.onNodeWithText("a").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("过关！").assertIsDisplayed()
        compose.onNodeWithText("正确 · あ = a").assertIsDisplayed()
        compose.onNodeWithText("字源：平假名「あ」来自汉字「安」的草书").assertExists()
        compose.onNodeWithText("继续").performClick()
        compose.waitForIdle()

        // 第二题答对：连对计数出现
        compose.onNodeWithText("i").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("过关！").assertIsDisplayed()
        compose.onNodeWithText("连对 2 题！").assertExists()
        compose.onNodeWithText("2/2").assertIsDisplayed()

        // 最后一题按钮为「完成本节」
        compose.onNodeWithText("完成本节").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("本节完成").assertIsDisplayed()
        compose.onNodeWithText("答对").assertIsDisplayed()
        compose.onNodeWithText("正确率").assertIsDisplayed()
        compose.onNodeWithText("用时").assertIsDisplayed()
        compose.onNodeWithText("回到首页").performClick()
        compose.waitForIdle()
        val r = done
        assert(r != null) { "总结页未回调 SessionResult" }
        assert(r!!.correct == 2 && r.total == 2) { "结果应为 2/2，实际 ${r.correct}/${r.total}" }
        assert(r.stars >= 6) { "两题各 3 星，星数应 ≥6，实际 ${r.stars}" }
    }

    @Test
    fun wrong_answer_encourages_retry_and_reveals_correct_romaji() {
        val a = unit("あ")
        val cards = listOf(Card(cardIdOf(a.id, Skill.RECOG), a.id, Skill.RECOG, false))
        start(cards) {}

        // 复习卡不提前泄露字源，只给通用提示
        compose.onNodeWithText("复习").assertIsDisplayed()
        compose.onNodeWithText("看字形，选出正确读音").assertIsDisplayed()

        // 选一个不等于 a 的选项（干扰项由 SessionBuilder 按 confusables 生成，不一定在 i/u/e/o 里）
        val wrong = units.map { it.romaji }.distinct().filter { it != "a" }.first { r ->
            compose.onAllNodes(
                SemanticsMatcher("clickable-option-$r") { n ->
                    n.config.contains(SemanticsActions.OnClick) &&
                        n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == r } == true
                },
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(wrong).performClick()
        compose.waitForIdle()

        compose.onNodeWithText("再来一次").assertIsDisplayed()
        compose.onNodeWithText("正确答案是 a").assertIsDisplayed()
        compose.onNodeWithText("完成本节").assertExists()
        val comboNodes = compose.onAllNodes(
            SemanticsMatcher("combo") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("连对") } == true
            },
        ).fetchSemanticsNodes()
        assert(comboNodes.isEmpty()) { "答错不应累加连对" }
    }
}