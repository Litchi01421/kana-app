package com.kana.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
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
 * 小游戏乐园 Compose E2E（Robolectric 真 Android + 真实触摸点击，v0.5）：
 * - 首页 → 小游戏乐园 hub → 三款游戏入口与返回；
 * - 小新打地鼠：答错一次给反馈 → 其余全对 → 通关（2 星）→ 最高星落库、game_play 事件落库、不污染今日统计；
 * - 记忆翻牌：自动翻牌解题直到全部配对 → 结算 → 返回乐园显示最高星；
 * - 假名消消乐：平/片假名 8 对 8 步全消（3 星）→ 再玩一次清盘 → 返回；
 * - hub「返回」回首页。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class GamesE2eTest {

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

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsTag(tag: String): Boolean =
        compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun countText(text: String): Int = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    /** 读节点（含子节点）显示的文字：可点击格子合并语义；被禁用/已消除的格子不合并，文字在子节点里 */
    private fun nodeText(tag: String): String {
        // 用未合并语义树：格子被禁用（已消除/已配对）后不再合并子节点，文字在子节点里
        val root = runCatching { compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode() }.getOrNull()
        assertTrue("找不到节点 $tag", root != null)
        fun collect(n: SemanticsNode): List<String> {
            val own = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
            return own + n.children.flatMap { collect(it) }
        }
        return collect(root!!).joinToString("")
    }

    private fun openHub() {
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("玩一玩，记得更牢！小游戏不计入今日任务，放心玩～").assertIsDisplayed()
    }

    private fun openGame(title: String) {
        compose.onNodeWithText(title).performScrollTo().performClick()
        compose.waitForIdle()
    }

    // ---------------------------------------------------------------- 1) Hub

    @Test
    fun hub_shows_three_games_and_back_to_home() {
        boot()
        openHub()
        compose.onNodeWithText("小新打地鼠").assertIsDisplayed()
        compose.onNodeWithText("记忆翻牌").assertIsDisplayed()
        compose.onNodeWithText("假名消消乐").assertIsDisplayed()
        assertEquals("三款游戏都应显示「还没玩过」", 3, countText("还没玩过 · 点我开始"))
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertExists()
    }

    // ---------------------------------------------------------------- 2) 打地鼠

    @Test
    fun mole_wrong_once_then_all_correct_gives_two_stars_and_persists() {
        val repo = boot()
        openHub()
        openGame("小新打地鼠")
        compose.onNodeWithText("这个音是哪个假名？").assertIsDisplayed()

        val unitByCh = units.associateBy { it.ch }
        var wrongClicked = false
        var guard = 0
        while (!exists("通关！") && !exists("全对通关！") && guard++ < 30) {
            compose.waitForIdle()
            val tags = compose.onAllNodes(
                SemanticsMatcher("moleTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("mole-option-") == true },
                useUnmergedTree = false,
            ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            assertEquals("每轮应有 4 个地洞", 4, tags.size)
            val chars = tags.map { it.removePrefix("mole-option-") }
            val romajis = chars.map { unitByCh[it]?.romaji ?: error("未知字 $it") }
            val shown = romajis.filter { exists(it) }
            assertEquals("题面罗马音应恰好匹配一个选项：$romajis", 1, shown.size)
            val answerCh = chars[romajis.indexOf(shown.first())]
            if (!wrongClicked) {
                val wrongCh = chars.first { it != answerCh }
                compose.onNodeWithTag("mole-option-$wrongCh").performClick()
                compose.waitForIdle()
                assertTrue("答错应给「再听一次」反馈", exists("再听一次，换一个试试～"))
                // 答错的那个洞被禁用，正确选项仍可点
                compose.onNodeWithTag("mole-option-$answerCh").assertIsDisplayed()
                wrongClicked = true
            }
            compose.onNodeWithTag("mole-option-$answerCh").performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithText("通关！").assertIsDisplayed()
        compose.onNodeWithText("答对 8 题 · 失误 1 次").assertExists()
        assertEquals("2", repo.getSetting("game_best_mole", "0"))
        assertEquals("应写入 1 条 game_play 事件", 1, repo.totalEvents())
        assertEquals("小游戏不得写入今日复习统计", Pair(0, 0), repo.todayStats())

        compose.onNodeWithText("返回乐园").performClick()
        compose.waitForIdle()
        assertEquals(1, countText("最高 2 星 · 点我再玩一局"))
    }

    // ---------------------------------------------------------------- 3) 记忆翻牌

    @Test
    fun memory_solver_clears_all_pairs_and_records_best() {
        val repo = boot()
        openHub()
        openGame("记忆翻牌")
        compose.onNodeWithText("翻两张：假名 + 罗马音 = 一对").assertIsDisplayed()

        val kanaToRomaji = units.associate { it.ch to it.romaji }
        val romajiToKana = units.filter { it.script == "hiragana" }.associate { it.romaji to it.ch }
        fun complement(s: String): String? = kanaToRomaji[s] ?: romajiToKana[s]

        val known = HashMap<Int, String>()
        val matched = HashSet<Int>()
        var steps = 0
        var guard = 0
        while (!exists("记忆力超群！") && !exists("全部配成对啦！") && guard++ < 60) {
            val unmatched = (0 until 12).filter { it !in matched }
            // 1) 已知两张能配成一对
            var pair: Pair<Int, Int>? = null
            outer@ for (a in unmatched) {
                val ta = known[a] ?: continue
                for (b in unmatched) {
                    if (b <= a) continue
                    val tb = known[b] ?: continue
                    if (complement(ta) == tb) {
                        pair = a to b
                        break@outer
                    }
                }
            }
            if (pair != null) {
                val (a, b) = pair
                compose.onNodeWithTag("memory-card-$a").performClick()
                compose.waitForIdle()
                compose.onNodeWithTag("memory-card-$b").performClick()
                compose.waitForIdle()
                steps++
                if (exists("记忆力超群！") || exists("全部配成对啦！")) break
                assertEquals("✓", nodeText("memory-card-$a"))
                assertEquals("✓", nodeText("memory-card-$b"))
                matched += a
                matched += b
                continue
            } else {
                // 2) 翻两张未知牌，记住它们
                val unknown = unmatched.filter { it !in known }
                assertTrue("无牌可翻：known=$known matched=$matched", unknown.size >= 2)
                val a = unknown[0]
                val b = unknown[1]
                compose.onNodeWithTag("memory-card-$a").performClick()
                compose.waitForIdle()
                val ta = nodeText("memory-card-$a")
                compose.onNodeWithTag("memory-card-$b").performClick()
                compose.waitForIdle()
                steps++
                if (exists("记忆力超群！") || exists("全部配成对啦！")) break
                val tb = nodeText("memory-card-$b")
                assertTrue("翻开的牌应显示假名或罗马音，实际[$ta] [$tb]", ta != "？" && tb != "？")
                known[a] = ta
                known[b] = tb
                if (nodeText("memory-card-$a") == "✓" && nodeText("memory-card-$b") == "✓") {
                    matched += a
                    matched += b
                }
            }
        }
        assertTrue("记忆翻牌未在限定步数内通关", guard < 60)
        val best = repo.getSetting("game_best_memory", "0").toInt()
        assertTrue("最高星应在 1..3，实际 $best", best in 1..3)
        assertTrue("结算应按实际步数生成，steps=$steps", exists("6 对全部配对 · 用了 $steps 步"))
        assertEquals(1, repo.totalEvents())
        assertEquals(Pair(0, 0), repo.todayStats())

        compose.onNodeWithText("返回乐园").performClick()
        compose.waitForIdle()
        assertEquals(1, countText("最高 $best 星 · 点我再玩一局"))
    }

    // ---------------------------------------------------------------- 4) 假名消消乐

    @Test
    fun match_clears_eight_pairs_in_eight_moves_and_replay_resets() {
        val repo = boot()
        openHub()
        openGame("假名消消乐")
        compose.onNodeWithText("点一个平假名，再点同音的片假名，就能消掉它们").assertIsDisplayed()

        val tileTags = compose.onAllNodes(
            SemanticsMatcher("matchTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("match-tile-") == true },
        ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        assertEquals("棋盘应为 4×4 = 16 格", 16, tileTags.size)

        val hira = tileTags.filter { it.last().code in 0x3040..0x309F }
        val kata = tileTags.filter { it.last().code in 0x30A0..0x30FF }
        assertEquals("8 个平假名", 8, hira.size)
        assertEquals("8 个片假名", 8, kata.size)
        val kataByCode = kata.associateBy { it.last().code }
        hira.forEach { tag ->
            val h = tag.last().code
            val kTag = kataByCode[h + 0x60]
            assertTrue("找不到 ${tag.last()} 对应的片假名", kTag != null)
            compose.onNodeWithTag(tag).performClick()
            compose.waitForIdle()
            compose.onNodeWithTag(kTag!!).performClick()
            compose.waitForIdle()
            if (exists("配对闪电手！") || exists("全部消除啦！")) return@forEach  // 最后一对消完直接进结算
            assertEquals("平假名应被消除", "✿", nodeText(tag))
            assertEquals("片假名应被消除", "✿", nodeText(kTag))
        }
        compose.onNodeWithText("配对闪电手！").assertIsDisplayed()
        compose.onNodeWithText("8 对全部消除 · 用了 8 步").assertExists()
        assertEquals("3", repo.getSetting("game_best_match", "0"))
        assertEquals(1, repo.totalEvents())
        assertEquals(Pair(0, 0), repo.todayStats())

        // 再玩一次：棋盘清空重来（步数归零、格子恢复可点）
        compose.onNodeWithText("再玩一次").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("步数 0").assertExists()
        assertTrue("重开后应显示 已消 0/8 对", exists("已消 0/8 对"))
        compose.onNodeWithText("步数 0").assertExists()
        // 重开是新牌局：重新抽 16 个格子，全部恢复可点（不含已消除的 ✿）
        val freshTags = compose.onAllNodes(
            SemanticsMatcher("matchTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("match-tile-") == true },
        ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
        assertEquals(16, freshTags.size)
        assertTrue("重开后不应有已消除的格子", freshTags.none { nodeText(it) == "✿" })

        // 返回乐园：最高星保留
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        assertEquals(1, countText("最高 3 星 · 点我再玩一局"))
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertExists()
    }
}