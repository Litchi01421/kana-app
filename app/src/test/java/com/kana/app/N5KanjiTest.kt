package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.KanjiUnit
import com.kana.app.core.KanjiPlanner
import com.kana.app.core.N5Kanji
import com.kana.app.data.KanjiRepository
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v3.8.0 N5 汉字 + KanjiVG 笔顺数据验收（纯 JVM）：
 * - 条数 20–30，id / 汉字唯一；
 * - 音读 / 训读 / 释义 / 例词非空；
 * - 每条笔顺 ≥2 笔、每笔 ≥2 点，坐标落在 0..255；
 * - KanjiVG 署名 / 许可字段齐备；干扰项互异且含正确字；编排与掌握度口径正确。
 */
class N5KanjiTest {

    private val raw: String by lazy {
        val f = File("src/main/assets/kanji.json")
        assertTrue("kanji.json 必须存在: ${f.absolutePath}", f.exists())
        f.readText()
    }
    private val kanji: List<KanjiUnit> by lazy { KanjiRepository.parse(raw) }

    @Test
    fun pack_size_is_within_target_range() {
        assertTrue("汉字条数 ${kanji.size} 应在 20–30", kanji.size in 20..30)
    }

    @Test
    fun ids_and_chars_are_unique() {
        assertEquals("id 应唯一", kanji.map { it.id }.toSet().size, kanji.size)
        assertEquals("汉字应唯一", kanji.map { it.char }.toSet().size, kanji.size)
    }

    @Test
    fun fields_are_nonempty() {
        val bad = kanji.filter {
            it.on.isBlank() || it.kun.isBlank() || it.cn.isBlank() ||
                it.en.isBlank() || it.ex.isBlank() || it.char.isBlank()
        }
        assertTrue("字段为空的汉字：${bad.map { it.id }}", bad.isEmpty())
    }

    @Test
    fun strokes_are_valid_and_in_bounds() {
        val bad = kanji.filter { k ->
            k.strokes.size < 2 || k.strokes.any { s ->
                s.size < 2 || s.any { p -> p.x < 0f || p.x > 255f || p.y < 0f || p.y > 255f }
            }
        }
        assertTrue("笔顺非法的汉字：${bad.map { it.id }}", bad.isEmpty())
    }

    @Test
    fun kanjivg_attribution_present() {
        val root = JSONObject(raw)
        assertEquals("KanjiVG", root.optString("source"))
        assertTrue("许可应为 CC BY-SA 3.0", root.optString("license").contains("CC BY-SA 3.0"))
        assertTrue("应署名 Ulrich Apel", root.optString("copyright").contains("Ulrich Apel"))
    }

    @Test
    fun options_are_distinct_and_include_correct() {
        kanji.take(20).forEach { k ->
            val opts = KanjiRepository.options(k, kanji)
            assertEquals(4, opts.size)
            assertEquals("选项 id 互不相同", opts.map { it.id }.toSet().size, opts.size)
            assertTrue("选项应含正确字", opts.any { it.id == k.id })
        }
    }

    @Test
    fun cardId_roundtrips_to_kanji() {
        kanji.forEach { k ->
            val cid = N5Kanji.cardId(k)
            assertEquals(k.id, N5Kanji.kanjiForCardId(cid, kanji)?.id)
        }
        assertEquals(null, N5Kanji.kanjiForCardId("h3042:RECOG", kanji))
    }

    @Test
    fun planner_puts_due_first_then_fresh() {
        val now = 1_800_000_000_000L
        val due = kanji.first()
        val fresh = kanji.drop(1).first()
        val states = mapOf(
            N5Kanji.cardId(due) to CardState(
                cardId = N5Kanji.cardId(due),
                d = 3.0, s = 5.0, dueAt = now - 1000L,
                reps = 2, lapses = 0, lastRating = 3, lastReviewedAt = now - 3_600_000L,
            ),
        )
        val plan = KanjiPlanner.plan(kanji, states, now, size = 8, newLimit = 6)
        assertEquals(8, plan.size)
        assertEquals(due.id, plan.first().id)
        assertTrue("新卡应进入编排", plan.any { it.id == fresh.id })
    }

    @Test
    fun learned_and_mastered_counts() {
        val now = 1_800_000_000_000L
        val learned = kanji.take(3)
        val states = learned.associate { k ->
            N5Kanji.cardId(k) to CardState(
                cardId = N5Kanji.cardId(k),
                d = 3.0, s = 25.0, dueAt = now + 86_400_000L,
                reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now,
            )
        }
        assertEquals(3, KanjiPlanner.learnedCount(kanji, states))
        assertEquals(3, KanjiPlanner.masteredCount(kanji, states, now))
        assertFalse("空状态不应有精熟", KanjiPlanner.masteredCount(kanji, emptyMap(), now) > 0)
    }
}
