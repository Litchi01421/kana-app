package com.kana.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

/**
 * v4.4.0 错题专项 FSRS 反馈纯函数契约（纯 JVM，无 Android 依赖）：
 * - 只对答错（AGAIN）生效；答对返回 null；
 * - 首次错建初态；再次答错 lapses+1、reps+1、dueAt 排到近期；
 * - 同一日历日幂等返回 null；已精熟返回 null；跨日再次答错生效。
 */
class DrillFeedbackTest {

    private val zone: ZoneId = ZoneId.of("UTC")
    private val now = 1_800_000_000_000L
    private val cardId = "w:w01:RECOG"

    private fun state(
        d: Double = 3.0,
        s: Double = 5.0,
        dueAt: Long = now + 3_600_000L,
        reps: Int = 1,
        lapses: Int = 0,
        lastRating: Int = 3,
        lastReviewedAt: Long = now - 86_400_000L,
    ) = CardState(cardId, d, s, dueAt, reps, lapses, lastRating, lastReviewedAt)

    @Test
    fun first_wrong_builds_initial_state() {
        val next = DrillFeedback.apply(null, cardId, Rating.AGAIN, now, zone)
        assertNotNull(next)
        assertEquals(cardId, next!!.cardId)
        assertEquals(1, next.reps)
        assertEquals(1, next.lapses)
        assertEquals(1, next.lastRating)
        assertEquals(now, next.lastReviewedAt)
        assertEquals(now + 10 * 60 * 1000L, next.dueAt)
    }

    @Test
    fun second_wrong_next_day_increments_lapses_and_reps() {
        val prev = state(reps = 1, lapses = 1, lastReviewedAt = now - 86_400_000L)
        val next = DrillFeedback.apply(prev, cardId, Rating.AGAIN, now, zone)
        assertNotNull(next)
        assertEquals(2, next!!.reps)
        assertEquals(2, next.lapses)
        assertEquals(1, next.lastRating)
        // 遗忘后排到近期（10 分钟后重学）
        assertEquals(now + 10 * 60 * 1000L, next.dueAt)
    }

    @Test
    fun same_day_repeat_is_idempotent_null() {
        val prev = state(lastReviewedAt = now)
        assertNull(DrillFeedback.apply(prev, cardId, Rating.AGAIN, now, zone))
    }

    @Test
    fun mastered_state_is_not_downgraded() {
        val mastered = state(s = 25.0, dueAt = now + 86_400_000L, lastReviewedAt = now - 86_400_000L)
        assertNull(DrillFeedback.apply(mastered, cardId, Rating.AGAIN, now, zone))
    }

    @Test
    fun correct_answers_are_not_raised_in_drill() {
        listOf(Rating.GOOD, Rating.EASY, Rating.HARD).forEach { rating ->
            assertNull(DrillFeedback.apply(null, cardId, rating, now, zone))
            assertNull(DrillFeedback.apply(state(), cardId, rating, now, zone))
        }
    }

    @Test
    fun cross_day_wrong_takes_effect() {
        val prev = state(reps = 1, lapses = 1, lastReviewedAt = now - 48L * 60 * 60 * 1000L)
        val next = DrillFeedback.apply(prev, cardId, Rating.AGAIN, now, zone)
        assertNotNull(next)
        assertEquals(2, next!!.lapses)
        assertEquals(2, next.reps)
    }
}
