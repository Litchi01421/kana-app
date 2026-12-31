package com.kana.app

import com.kana.app.core.Pt
import com.kana.app.core.StrokeEvaluator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书写评分 v2 的行为契约（正样本 1 组 + 负样本 8 组）。
 * 负样本是教学安全的底线：把「倒着画、少一笔、乱涂、镜像、过小」判成通过，等于教会孩子错误的写法。
 */
class StrokeEvaluatorTest {

    /** 三笔合成字：竖（上→下）、横（左→右）、斜（左上→右下） */
    private val guide: List<List<Pt>> = listOf(
        listOf(Pt(100f, 60f), Pt(100f, 200f)),
        listOf(Pt(60f, 130f), Pt(180f, 130f)),
        listOf(Pt(60f, 200f), Pt(160f, 230f)),
    )

    private fun jitter(paths: List<List<Pt>>, dx: Float, dy: Float): List<List<Pt>> =
        paths.map { p -> p.map { Pt(it.x + dx, it.y + dy) } }

    @Test
    fun identical_trace_scores_full_and_passes() {
        val r = StrokeEvaluator.evaluate(guide, guide)
        assertTrue("完整描红应通过", r.passed)
        assertTrue("完整描红应接近满分，实际 ${r.score}", r.score >= 0.97f)
        assertEquals(3, r.stars)
        assertEquals(3, r.strokeCount)
    }

    @Test
    fun small_offset_still_passes() {
        val dx = jitter(guide, 8f, 6f)
        val r = StrokeEvaluator.evaluate(dx, guide)
        assertTrue("8px 抖动应容忍，实际 ${r.score}", r.passed)
    }

    @Test
    fun reversed_stroke_order_fails() {
        val r = StrokeEvaluator.evaluate(guide.reversed(), guide)
        assertFalse("笔顺倒置必须失败，实际 ${r.score}", r.passed)
        assertTrue("应给出方向/起笔类提示，实际 ${r.advice}", r.advice.isNotEmpty())
    }

    @Test
    fun reversed_direction_within_strokes_fails() {
        val r = StrokeEvaluator.evaluate(guide.map { it.reversed() }, guide)
        assertFalse("单笔反向必须失败，实际 ${r.score}", r.passed)
    }

    @Test
    fun missing_last_stroke_fails() {
        val r = StrokeEvaluator.evaluate(guide.take(2), guide)
        assertFalse("少写最后一笔必须失败，实际 ${r.score}", r.passed)
        assertTrue("提示应指出缺笔，实际 ${r.advice}", r.advice.contains("少写"))
    }

    @Test
    fun scribble_many_strokes_fails() {
        val scribble = (0 until 9).map { i ->
            listOf(Pt(40f + i * 12f, 50f), Pt(60f + i * 12f, 210f), Pt(70f + i * 12f, 120f))
        }
        val r = StrokeEvaluator.evaluate(scribble, guide)
        assertFalse("乱涂必须失败，实际 ${r.score}", r.passed)
    }

    @Test
    fun tiny_trace_fails() {
        val tiny = guide.map { p -> p.map { Pt(118f + (it.x - 120f) * 0.35f, 130f + (it.y - 130f) * 0.35f) } }
        val r = StrokeEvaluator.evaluate(tiny, guide)
        assertFalse("写得太小必须失败，实际 ${r.score}", r.passed)
    }

    @Test
    fun mirrored_trace_fails() {
        val mirror = guide.map { p -> p.map { Pt(255f - it.x, it.y) } }
        val r = StrokeEvaluator.evaluate(mirror, guide)
        assertFalse("镜像必须失败，实际 ${r.score}", r.passed)
    }

    @Test
    fun empty_canvas_fails_with_advice() {
        val r = StrokeEvaluator.evaluate(emptyList(), guide)
        assertFalse(r.passed)
        assertEquals("没在格子里写字", r.advice)
    }

    @Test
    fun single_point_is_filtered_empty() {
        val onePoint = listOf(listOf(Pt(100f, 130f)))
        val r = StrokeEvaluator.evaluate(onePoint, guide)
        assertFalse(r.passed)
        assertEquals("EMPTY", r.adviceCode)
    }

    // ---------------------------------------------------------------- v3.5.0 逐笔指错

    @Test
    fun identical_trace_has_no_bad_per_stroke_hints() {
        val r = StrokeEvaluator.evaluate(guide, guide)
        assertEquals(3, r.perStrokes.size)
        assertTrue("满分描红的每一笔都应是 GOOD：${r.perStrokes.map { it.code }}", r.perStrokes.all { it.isGood })
        assertTrue("满分时不应对任何一笔指错", StrokeEvaluator.worstHints(r.perStrokes).isEmpty())
        assertEquals(listOf(1, 2, 3), r.perStrokes.map { it.index })
        assertEquals(guide[1].first(), r.perStrokes[1].guideStart)
    }

    @Test
    fun reversed_second_stroke_points_to_stroke_two() {
        val user = listOf(guide[0], guide[1].reversed(), guide[2])
        val r = StrokeEvaluator.evaluate(user, guide)
        val h = r.perStrokes[1]
        assertEquals("第 2 笔（index 2）", 2, h.index)
        assertEquals("单笔反向应判 REVERSED，实际 ${h.code}", StrokeEvaluator.HINT_REVERSED, h.code)
        assertTrue("方向分应接近 0：${h.direction}", h.direction < 0.25f)
        assertEquals(guide[1].first(), h.guideStart)
        val worst = StrokeEvaluator.worstHints(r.perStrokes)
        assertEquals("最该改的第一条应是第 2 笔", 2, worst.first().index)
    }

    @Test
    fun late_start_flags_start_off() {
        val late = listOf(Pt(100f, 150f), Pt(100f, 200f))   // 同一竖笔，但从一半处起笔
        val r = StrokeEvaluator.evaluate(listOf(late, guide[1], guide[2]), guide)
        val h = r.perStrokes[0]
        assertEquals(StrokeEvaluator.HINT_START_OFF, h.code)
        assertEquals(guide[0].first(), h.guideStart)
    }

    @Test
    fun short_and_long_strokes_get_length_hints() {
        val short = StrokeEvaluator.evaluate(listOf(guide[0], listOf(Pt(60f, 130f), Pt(110f, 130f)), guide[2]), guide)
        assertEquals(StrokeEvaluator.HINT_SHORT, short.perStrokes[1].code)
        assertTrue("短笔长度比应 <0.5：${short.perStrokes[1].lengthRatio}", short.perStrokes[1].lengthRatio < 0.5f)

        val long = StrokeEvaluator.evaluate(listOf(guide[0], listOf(Pt(60f, 130f), Pt(240f, 130f)), guide[2]), guide)
        assertEquals(StrokeEvaluator.HINT_LONG, long.perStrokes[1].code)
        assertTrue("长笔长度比应 >LONG_RATIO：${long.perStrokes[1].lengthRatio}", long.perStrokes[1].lengthRatio > StrokeEvaluator.LONG_RATIO)
    }

    @Test
    fun hint_code_follows_priority_and_thresholds() {
        assertEquals(StrokeEvaluator.HINT_REVERSED, StrokeEvaluator.hintCode(0.24f, 0f, 0.1f, 0f))
        assertEquals(StrokeEvaluator.HINT_START_OFF, StrokeEvaluator.hintCode(0.25f, 0.29f, 0.1f, 0f))
        assertEquals(StrokeEvaluator.HINT_SHORT, StrokeEvaluator.hintCode(1f, 0.30f, 0.49f, 0f))
        assertEquals(StrokeEvaluator.HINT_LONG, StrokeEvaluator.hintCode(1f, 1f, 1.36f, 0f))
        assertEquals(StrokeEvaluator.HINT_SHAPE_OFF, StrokeEvaluator.hintCode(1f, 1f, 1.0f, 0.54f))
        assertEquals(StrokeEvaluator.HINT_GOOD, StrokeEvaluator.hintCode(1f, 1f, 1.0f, 0.56f))
    }

    @Test
    fun worst_hints_sorted_limited_and_filters_good() {
        fun h(index: Int, code: String, shape: Float = 1f, dir: Float = 1f, len: Float = 1f, start: Float = 1f) =
            StrokeEvaluator.StrokeHint(index, shape, dir, len, start, 1f, code, Pt(0f, 0f))
        val list = listOf(
            h(1, StrokeEvaluator.HINT_GOOD),
            h(2, StrokeEvaluator.HINT_REVERSED, dir = 0.0f),      // severity 1.0
            h(3, StrokeEvaluator.HINT_START_OFF, start = 0.25f),  // severity 0.75
            h(4, StrokeEvaluator.HINT_LONG, len = 0.6f),          // severity 0.4
            h(5, StrokeEvaluator.HINT_SHAPE_OFF, shape = 0.1f),   // severity 0.9
        )
        assertEquals(listOf(2, 5, 3), StrokeEvaluator.worstHints(list).map { it.index })
        assertEquals(listOf(2, 5), StrokeEvaluator.worstHints(list, limit = 2).map { it.index })
        assertTrue(StrokeEvaluator.worstHints(list, limit = 0).isEmpty())
        assertTrue(StrokeEvaluator.worstHints(emptyList()).isEmpty())
        // 缺口相同时按笔序
        val tie = listOf(
            h(4, StrokeEvaluator.HINT_START_OFF, start = 0.0f),
            h(2, StrokeEvaluator.HINT_START_OFF, start = 0.0f),
        )
        assertEquals(listOf(2, 4), StrokeEvaluator.worstHints(tie).map { it.index })
    }

    @Test
    fun stroke_count_mismatch_has_no_per_stroke_hints() {
        assertTrue("少一笔时不应给逐笔提示", StrokeEvaluator.evaluate(guide.take(2), guide).perStrokes.isEmpty())
        val scribble = (0 until 9).map { i -> listOf(Pt(40f + i * 12f, 50f), Pt(60f + i * 12f, 210f)) }
        assertTrue("多笔时不应给逐笔提示", StrokeEvaluator.evaluate(scribble, guide).perStrokes.isEmpty())
        assertTrue("空画布无逐笔提示", StrokeEvaluator.evaluate(emptyList(), guide).perStrokes.isEmpty())
    }

    @Test
    fun dtW_is_zero_for_identical_curves_and_grows_with_offset() {
        val a = StrokeEvaluator.resample(guide[1], 16)
        val b = StrokeEvaluator.resample(guide[1], 16)
        val c = StrokeEvaluator.resample(jitter(listOf(guide[1]), 30f, 0f)[0], 16)
        assertTrue(StrokeEvaluator.dtwMean(a, b) < 0.01f)
        val d = StrokeEvaluator.dtwMean(a, c)
        assertTrue("偏移 30 的 DTW 平均点距应明显大于 0：$d", d > 3f)
    }
}
