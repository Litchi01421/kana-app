package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.KanaUnit
import com.kana.app.core.SessionBuilder
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.core.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionBuilderTest {

    private fun unit(i: Int, script: String = "hiragana"): KanaUnit = KanaUnit(
        id = "u$i",
        ch = "あ",
        romaji = "a$i",
        script = script,
        row = "あ行",
        group = "basic",
        strokes = listOf(listOf(Pt(0f, 0f), Pt(10f, 10f))),
        confusables = listOf("u${i + 1}"),
    )

    private val units = (0 until 30).map { unit(it) }
    private val now = 1_700_000_000_000L

    @Test
    fun builds_twenty_cards_from_empty_state() {
        val cards = SessionBuilder.build(units, emptyMap(), now, newLimit = 8, reviewLimit = 120, size = 20)
        assertEquals("首日无到期卡：一节 = 新卡上限", 8, cards.size)
        assertTrue("空库时只会出新卡", cards.all { it.isNew })
    }

    @Test
    fun due_cards_come_first_and_are_limited() {
        val states = (0 until 30).associate { i ->
            val cid = cardIdOf("u$i", Skill.RECOG)
            cid to CardState(cid, d = 4.0, s = 1.0, dueAt = now - 1000L - i, lastReviewedAt = now - 86400000L)
        }
        val cards = SessionBuilder.build(units, states, now, newLimit = 8, reviewLimit = 6, size = 20)
        assertEquals(6, cards.count { !it.isNew })
        assertEquals("逾期越久越先出现", "u29", cards.first().unitId)
    }

    @Test
    fun future_cards_are_not_scheduled() {
        val states = mapOf(
            cardIdOf("u1", Skill.RECOG) to CardState(cardIdOf("u1", Skill.RECOG), 4.0, 10.0, now + 86400000L)
        )
        val cards = SessionBuilder.build(units, states, now, 8, 120, 20)
        assertTrue(cards.none { it.cardId == cardIdOf("u1", Skill.RECOG) })
    }

    @Test
    fun generation_is_deterministic() {
        val states = mapOf(
            cardIdOf("u0", Skill.RECOG) to CardState(cardIdOf("u0", Skill.RECOG), 4.0, 1.0, now - 5000),
            cardIdOf("u1", Skill.WRITE) to CardState(cardIdOf("u1", Skill.WRITE), 4.0, 1.0, now - 4000),
        )
        val a = SessionBuilder.build(units, states, now, 8, 120, 20)
        val b = SessionBuilder.build(units, states, now, 8, 120, 20)
        assertEquals(a.map { it.cardId }, b.map { it.cardId })
    }

    @Test
    fun snapshot_counts_are_consistent() {
        val states = mapOf(
            cardIdOf("u0", Skill.RECOG) to CardState(cardIdOf("u0", Skill.RECOG), 4.0, 30.0, now + 86400000L),
            cardIdOf("u0", Skill.WRITE) to CardState(cardIdOf("u0", Skill.WRITE), 4.0, 2.0, now - 1000L),
        )
        val s = SessionBuilder.snapshot(units, states, now)
        assertEquals(2, s.learned)
        assertEquals(1, s.due)
        assertEquals(1, s.mastered)
        assertEquals(60, s.total)
    }

    @Test
    fun options_are_four_and_unique() {
        val u = unit(3)
        val opts = SessionBuilder.options(u, units)
        assertEquals(4, opts.size)
        assertEquals(4, opts.map { it.romaji }.toSet().size)
        assertTrue("正确项必须在选项内", opts.any { it.romaji == u.romaji })
    }
}
