package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import com.kana.app.core.Skill
import com.kana.app.core.WrongDrill
import com.kana.app.core.cardIdOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * v3.5.0 错题定向复现（非 FSRS 专项会话）的选卡契约：
 * - 隔天：昨天及以前（近 3 天内）错过的卡入选；今天刚错的留到明天；窗口内后来答对的不再入选；超出 3 天窗口的不入选；
 * - leech：lapses ≥ 3 的顽固错题不论流水都入选；已精熟的不再复现；
 * - 排序：S 大的在前当热身、同 S 按 cardId、最多 6 张；同输入同输出（确定性）。
 */
class WrongDrillTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val day = 24L * 60 * 60 * 1000
    private val h = 3600_000L

    // 2023-11-15 06:13:20 (Asia/Shanghai)：todayStart = now - 6h13m20s
    private val now = 1_700_000_000_000L

    private fun unit(id: String) = KanaUnit(
        id = id,
        ch = id.takeLast(1),
        romaji = id,
        script = "hiragana",
        row = "a",
        group = "basic",
        strokes = listOf(listOf(Pt(0f, 0f), Pt(10f, 10f))),
        confusables = emptyList(),
    )

    private fun state(cardId: String, s: Double = 5.0, lapses: Int = 0, dueAt: Long = now + 5 * day) =
        CardState(cardId, 4.0, s, dueAt, reps = 3, lapses = lapses, lastRating = 3, lastReviewedAt = now - 2 * day)

    private val units = (0 until 12).map { unit("b$it") }

    private fun log(id: String, skill: Skill = Skill.RECOG, ago: Long, ok: Boolean = false) =
        WrongDrill.Log(cardIdOf(id, skill), skill, now - ago, ok)

    @Test
    fun yesterday_wrong_is_picked_but_todays_wrong_waits_for_tomorrow() {
        val states = mapOf(
            cardIdOf("b0", Skill.RECOG) to state(cardIdOf("b0", Skill.RECOG)),
            cardIdOf("b1", Skill.RECOG) to state(cardIdOf("b1", Skill.RECOG)),
        )
        val logs = listOf(
            log("b0", ago = 10 * h),   // 昨天 20:13 错 → 入选
            log("b1", ago = 2 * h),    // 今天 04:13 错 → 今天不连罚，明天再练
        )
        val picked = WrongDrill.choose(units, states, logs, now, zone)
        assertEquals(listOf(cardIdOf("b0", Skill.RECOG)), picked.map { it.cardId })
    }

    @Test
    fun a_later_correct_review_in_window_clears_the_wrong_card() {
        val states = mapOf(cardIdOf("b0", Skill.RECOG) to state(cardIdOf("b0", Skill.RECOG)))
        val logs = listOf(
            log("b0", ago = 2 * day, ok = false),   // 前天错
            log("b0", ago = 10 * h, ok = true),     // 昨天又答对了
        )
        assertTrue("窗口内后来答对的不应再进错题复现", WrongDrill.choose(units, states, logs, now, zone).isEmpty())
    }

    @Test
    fun wrongs_outside_the_three_day_window_are_ignored() {
        val states = mapOf(
            cardIdOf("b0", Skill.RECOG) to state(cardIdOf("b0", Skill.RECOG)),
            cardIdOf("b1", Skill.RECOG) to state(cardIdOf("b1", Skill.RECOG)),
        )
        val logs = listOf(
            log("b0", ago = 4 * day),          // 4 天前：超出近 3 天窗口
            log("b1", ago = 2 * day + 20 * h), // 2 天 20 小时前：仍在窗口内
        )
        val picked = WrongDrill.choose(units, states, logs, now, zone)
        assertEquals(listOf(cardIdOf("b1", Skill.RECOG)), picked.map { it.cardId })
    }

    @Test
    fun leech_cards_are_picked_even_without_recent_wrong_logs() {
        val states = mapOf(
            cardIdOf("b2", Skill.RECOG) to state(cardIdOf("b2", Skill.RECOG), lapses = 3),
            cardIdOf("b3", Skill.RECOG) to state(cardIdOf("b3", Skill.RECOG), lapses = 2),
        )
        val picked = WrongDrill.choose(units, states, emptyList(), now, zone)
        assertEquals(listOf(cardIdOf("b2", Skill.RECOG)), picked.map { it.cardId })
    }

    @Test
    fun mastered_cards_are_not_picked() {
        val masteredRecog = cardIdOf("b0", Skill.RECOG)
        val masteredLeech = cardIdOf("b1", Skill.RECOG)
        val states = mapOf(
            masteredRecog to state(masteredRecog, s = 40.0, dueAt = now + 30 * day),
            masteredLeech to state(masteredLeech, s = 40.0, lapses = 4, dueAt = now + 30 * day),
        )
        val logs = listOf(log("b0", ago = 10 * h))
        assertTrue("已精熟的卡不应再进错题复现", WrongDrill.choose(units, states, logs, now, zone).isEmpty())
    }

    @Test
    fun picked_cards_are_sorted_easiest_first_capped_at_six_and_deterministic() {
        // 8 张昨天错的卡：b0..b7，S 依次升高（都在 21 以下，不算精熟）
        val states = (0 until 8).associate { i ->
            val cid = cardIdOf("b$i", Skill.RECOG)
            cid to state(cid, s = 1.0 + i * 0.5)
        }
        val logs = (0 until 8).map { i -> log("b$i", ago = day + i * 1000L) }
        val picked = WrongDrill.choose(units, states, logs, now, zone)
        assertEquals("最多 6 张", WrongDrill.MAX_CARDS, picked.size)
        assertEquals("S 最大的排最前当热身", cardIdOf("b7", Skill.RECOG), picked.first().cardId)
        assertEquals(
            listOf("b7", "b6", "b5", "b4", "b3", "b2").map { cardIdOf(it, Skill.RECOG) },
            picked.map { it.cardId },
        )
        assertEquals("同输入同输出", picked, WrongDrill.choose(units, states, logs, now, zone))
    }

    @Test
    fun skill_is_preserved_and_unknown_units_or_skills_are_ignored() {
        val writeId = cardIdOf("b0", Skill.WRITE)
        val audioId = cardIdOf("b1", Skill.AUDIO)
        val ghost = "ghost:RECOG"
        val badSkill = "b2:NOPE"
        val states = mapOf(
            writeId to state(writeId),
            audioId to state(audioId),
            ghost to state(ghost, lapses = 5),
        )
        val logs = listOf(
            log("b0", Skill.WRITE, ago = 10 * h),
            log("b1", Skill.AUDIO, ago = 10 * h),
            WrongDrill.Log(ghost, Skill.RECOG, now - 10 * h, false),
            WrongDrill.Log(badSkill, Skill.RECOG, now - 10 * h, false),
        )
        val picked = WrongDrill.choose(units, states, logs, now, zone)
        assertEquals(setOf(writeId, audioId), picked.map { it.cardId }.toSet())
        assertEquals(Skill.WRITE, picked.first { it.cardId == writeId }.skill)
        assertEquals(Skill.AUDIO, picked.first { it.cardId == audioId }.skill)
        assertTrue("专项会话的卡都不是新卡", picked.none { it.isNew })
    }
}
