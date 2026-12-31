package com.kana.app

import com.kana.app.core.Pt
import com.kana.app.core.StrokeScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeScoreTest {

    private val guide = listOf(
        listOf(Pt(40f, 60f), Pt(120f, 60f), Pt(200f, 60f)),
        listOf(Pt(120f, 60f), Pt(120f, 140f)),
    )

    @Test
    fun perfect_trace_scores_full() {
        val r = StrokeScore.evaluate(guide, guide, 255f)
        assertTrue("完全重合应接近满分，实际=${r.score}", r.score > 0.95f)
        assertTrue(r.passed)
    }

    @Test
    fun empty_input_fails() {
        val r = StrokeScore.evaluate(emptyList(), guide, 255f)
        assertEquals(0f, r.score, 0.0f)
        assertTrue(!r.passed)
    }

    @Test
    fun tiny_scribble_fails() {
        val scribble = listOf(listOf(Pt(44f, 64f), Pt(46f, 66f)))
        val r = StrokeScore.evaluate(scribble, guide, 255f)
        assertTrue("只描一小段不能通过，实际=${r.score}", r.score < StrokeScore.PASS_THRESHOLD)
    }

    @Test
    fun offset_trace_is_partial() {
        val shifted = guide.map { path -> path.map { Pt(it.x + 18f, it.y + 18f) } }
        val r = StrokeScore.evaluate(shifted, guide, 255f)
        assertTrue("偏离 18px 仍在容差内，覆盖率应较高", r.coverage > 0.7f)
    }

    @Test
    fun far_away_trace_has_low_coverage() {
        val far = guide.map { path -> path.map { Pt(it.x + 90f, it.y + 90f) } }
        val r = StrokeScore.evaluate(far, guide, 255f)
        assertTrue("整体偏移 90px 应低分，实际=${r.score}", r.score < 0.5f)
    }

    @Test
    fun extra_ink_is_penalized() {
        val huge = (0 until 20).map { i -> listOf(Pt(10f, i * 12f), Pt(240f, i * 12f)) }
        val r = StrokeScore.evaluate(huge, guide, 255f)
        assertTrue("墨量远超轨迹时应扣分，实际=${r.score}", r.score <= 0.9f)
    }
}
