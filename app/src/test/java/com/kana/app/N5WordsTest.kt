package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.N5Words
import com.kana.app.core.WordCategory
import com.kana.app.core.WordPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.7.0 N5 单词包验收（纯 JVM）：
 * - 条数落在 60–80 区间，id 唯一；
 * - 写字形/假名/罗马音/中文/英文释义/类别均非空；
 * - 假名只含日文字符，罗马音为小写 ASCII；
 * - cardId 可反查；干扰项互不相同且含正确词；
 * - 编排器：到期优先、新卡补足、掌握度里程碑口径正确。
 */
class N5WordsTest {

    private val words = N5Words.all

    @Test
    fun pack_size_is_within_target_range() {
        assertTrue("单词条数 ${words.size} 应在 60–80", words.size in 60..80)
    }

    @Test
    fun ids_are_unique() {
        val ids = words.map { it.id }
        assertEquals("id 应唯一", ids.toSet().size, ids.size)
    }

    @Test
    fun fields_are_nonempty() {
        val bad = words.filter {
            it.write.isBlank() || it.kana.isBlank() || it.romaji.isBlank() ||
                it.cn.isBlank() || it.en.isBlank()
        }
        assertTrue("字段为空的词：${bad.map { it.id }}", bad.isEmpty())
    }

    @Test
    fun kana_contains_only_japanese_characters() {
        val bad = words.filter { w ->
            w.kana.any { ch ->
                !((ch in '\u3041'..'\u309F') || (ch in '\u30A1'..'\u30FF') || ch == 'ー')
            }
        }
        assertTrue("假名含非日文字符：${bad.map { it.kana }}", bad.isEmpty())
    }

    @Test
    fun romaji_is_lowercase_ascii() {
        val bad = words.filter { !it.romaji.matches(Regex("[a-zāūēō0-9]+")) }
        assertTrue("罗马音非法：${bad.map { it.romaji }}", bad.isEmpty())
    }

    @Test
    fun every_category_is_covered() {
        val used = words.map { it.category }.toSet()
        WordCategory.ordered.forEach { cat ->
            assertTrue("类别 $cat 至少应有一个词", used.contains(cat))
        }
    }

    @Test
    fun cardId_roundtrips_to_word() {
        words.forEach { w ->
            val cid = N5Words.cardId(w)
            assertEquals(w.id, N5Words.wordForCardId(cid)?.id)
        }
        assertEquals(null, N5Words.wordForCardId("h3042:RECOG"))
    }

    @Test
    fun options_are_distinct_and_include_correct() {
        words.take(20).forEach { w ->
            val opts = WordPlanner.options(w, words)
            assertEquals(4, opts.size)
            assertEquals("选项 id 互不相同", opts.map { it.id }.toSet().size, opts.size)
            assertTrue("选项应含正确词", opts.any { it.id == w.id })
        }
    }

    @Test
    fun planner_puts_due_first_then_fresh() {
        val now = 1_800_000_000_000L
        val due = words.first()
        val fresh = words.drop(1).first()
        val states = mapOf(
            N5Words.cardId(due) to CardState(
                cardId = N5Words.cardId(due),
                d = 3.0, s = 5.0, dueAt = now - 1000L,
                reps = 2, lapses = 0, lastRating = 3, lastReviewedAt = now - 3_600_000L,
            ),
        )
        val plan = WordPlanner.plan(words, states, now, size = 8, newLimit = 6)
        assertEquals(8, plan.size)
        assertEquals(due.id, plan.first().id)
        assertTrue("新卡应进入编排", plan.any { it.id == fresh.id })
    }

    @Test
    fun learned_and_mastered_counts() {
        val now = 1_800_000_000_000L
        val learned = words.take(3)
        val states = learned.associate { w ->
            N5Words.cardId(w) to CardState(
                cardId = N5Words.cardId(w),
                d = 3.0, s = 25.0, dueAt = now + 86_400_000L,
                reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now,
            )
        }
        assertEquals(3, WordPlanner.learnedCount(words, states))
        assertEquals(3, WordPlanner.masteredCount(words, states, now))
        assertFalse("空状态不应有精熟", WordPlanner.masteredCount(words, emptyMap(), now) > 0)
    }
}
