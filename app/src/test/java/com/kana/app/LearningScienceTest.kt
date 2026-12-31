package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.Fsrs
import com.kana.app.core.LearnPolicy
import com.kana.app.core.LearningScience
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningScienceTest {

    @Test
    fun retention_factor_is_one_at_090_and_monotonic() {
        assertEquals(1.0, Fsrs.retentionFactor(0.90), 1e-6)
        assertTrue("目标保持率越高，间隔系数越小", Fsrs.retentionFactor(0.95) < Fsrs.retentionFactor(0.90))
        assertTrue(Fsrs.retentionFactor(0.90) < Fsrs.retentionFactor(0.85))
    }

    @Test
    fun interval_scales_with_target_retention() {
        val now = 1_000_000_000_000L
        val lenient = Fsrs.firstReview(com.kana.app.core.Rating.GOOD, now, "x:RECOG", 0.85)
        val dense = Fsrs.firstReview(com.kana.app.core.Rating.GOOD, now, "x:RECOG", 0.95)
        assertTrue("0.95 目标的间隔必须更短：dense=${dense.intervalDays}, lenient=${lenient.intervalDays}", dense.intervalDays < lenient.intervalDays)
        assertTrue(dense.intervalDays >= 1.0)
    }

    @Test
    fun beginner_phase_uses_dense_retention() {
        assertEquals(LearnPolicy.RETENTION_BEGINNER, LearningScience.retentionFor(0, 0), 1e-9)
        assertEquals(LearnPolicy.RETENTION_CORE, LearningScience.retentionFor(150, 0), 1e-9)
        assertEquals(LearnPolicy.RETENTION_FLUENT, LearningScience.retentionFor(300, 0), 1e-9)
        assertEquals("反复遗忘的卡片回到最密档", LearnPolicy.RETENTION_BEGINNER, LearningScience.retentionFor(300, 9), 1e-9)
    }

    @Test
    fun adaptive_new_limit_tracks_desirable_difficulty() {
        assertEquals(6, LearningScience.adaptiveNewLimit(4, 0.95))
        assertEquals(6, LearningScience.adaptiveNewLimit(4, 0.95).coerceAtMost(LearnPolicy.NEW_PER_SESSION_MAX))
        assertEquals(3, LearningScience.adaptiveNewLimit(5, 0.60))
        assertEquals(4, LearningScience.adaptiveNewLimit(4, 0.85))
        assertTrue(LearningScience.adaptiveNewLimit(12, 0.99) <= LearnPolicy.NEW_PER_SESSION_MAX)
    }

    @Test
    fun forecast_is_non_increasing_for_new_cards() {
        val now = 1_700_000_000_000L
        val states = listOf(
            CardState("a:RECOG", 5.0, 10.0, now, 3, 0, 3, now - 2 * 86400000L),
            CardState("b:RECOG", 5.0, 4.0, now, 1, 0, 3, now - 2 * 86400000L),
        )
        val curve = LearningScience.forecast(states, now, 14)
        assertEquals(14, curve.size)
        for (i in 0 until curve.size - 1) {
            assertTrue("保持率曲线不应上升：$i ${curve[i]} -> ${curve[i + 1]}", curve[i + 1] <= curve[i] + 1e-4f)
        }
        assertTrue(curve.first() in 0.1f..1.0f)
    }

    @Test
    fun stars_and_minutes_are_bounded() {
        assertEquals(3, LearningScience.stars(9, 10, 0.9f))
        assertEquals(2, LearningScience.stars(8, 10, 0.7f))
        assertEquals(1, LearningScience.stars(3, 10, 0.5f))
        assertEquals(0, LearningScience.stars(0, 0))
        assertEquals(1.5f, LearningScience.estimatedMinutes(5), 0.51f)
        assertTrue(LearningScience.estimatedMinutes(20) <= 6.5f)
    }

    @Test
    fun milestone_text_moves_with_progress() {
        assertEquals("先认识 あ 行 5 个字", LearningScience.nextMilestone(0, 284, 0))
        assertTrue(LearningScience.nextMilestone(20, 284, 5).contains("解锁浊音"))
        assertTrue(LearningScience.nextMilestone(200, 284, 30).isNotEmpty())
    }
}
