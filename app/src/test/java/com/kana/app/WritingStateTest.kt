package com.kana.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.kana.app.core.Pt
import com.kana.app.core.StrokeEvaluator
import com.kana.app.ui.WritingState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书写坐标系回归锁（纯 JVM）：
 * 指针像素 → 0..255 逻辑坐标的反算只有 WritingState 一份实现（v0.4 抽公共层）。
 * 事故背景：v0.3 曾按画布宽高各自归一，竖屏高画布会把 y 拉伸 2 倍，起笔判定必然报错（E2E 满分笔迹只得 30 分）。
 */
class WritingStateTest {

    private fun assertNear(expect: Float, actual: Float, tol: Float = 1e-2f) {
        assertEquals(expect.toDouble(), actual.toDouble(), tol.toDouble())
    }

    @Test
    fun maps_pointer_pixels_to_centered_255_square_on_tall_canvas() {
        val st = WritingState()
        st.canvasSize = IntSize(600, 1000)
        val s = 600f / 255f
        val oy = (1000f - 600f) / 2f
        st.strokes.add(
            listOf(
                Offset(10f * s, oy + 20f * s),
                Offset(200f * s, oy + 250f * s),
            ),
        )
        val pts = st.toPoints()
        assertEquals(1, pts.size)
        assertNear(10f, pts[0][0].x)
        assertNear(20f, pts[0][0].y)
        assertNear(200f, pts[0][1].x)
        assertNear(250f, pts[0][1].y)
    }

    @Test
    fun maps_pointer_pixels_on_wide_canvas_with_horizontal_centering() {
        val st = WritingState()
        st.canvasSize = IntSize(1000, 500)
        val s = 500f / 255f
        val ox = (1000f - 500f) / 2f
        st.strokes.add(listOf(Offset(ox + 127.5f * s, 0f), Offset(ox + 127.5f * s, 255f * s)))
        val pts = st.toPoints()
        assertNear(127.5f, pts[0][0].x)
        assertNear(0f, pts[0][0].y)
        assertNear(255f, pts[0][1].y)
    }

    @Test
    fun round_trip_handwriting_along_guide_scores_full_marks() {
        val guide = listOf(
            listOf(Pt(40f, 60f), Pt(90f, 40f), Pt(140f, 70f), Pt(200f, 60f)),
            listOf(Pt(120f, 20f), Pt(130f, 120f), Pt(110f, 220f)),
            listOf(Pt(60f, 190f), Pt(130f, 170f), Pt(190f, 200f)),
        )
        val st = WritingState()
        val side = 510
        st.canvasSize = IntSize(side, side)
        val s = side / 255f
        // 手指 20 次采样沿引导线划过 → 反算回来应与引导线完全重合
        guide.forEach { stroke ->
            val dense = mutableListOf<Offset>()
            for (i in 0 until stroke.size - 1) {
                for (k in 0 until 10) {
                    val t = k / 10f
                    val x = stroke[i].x + (stroke[i + 1].x - stroke[i].x) * t
                    val y = stroke[i].y + (stroke[i + 1].y - stroke[i].y) * t
                    dense.add(Offset(x * s, y * s))
                }
            }
            val last = stroke.last()
            dense.add(Offset(last.x * s, last.y * s))
            st.strokes.add(dense)
        }
        val r = StrokeEvaluator.evaluate(st.toPoints(), guide, 255f)
        assertTrue("沿标准轨迹书写的得分应接近满分，实际 ${r.score}（${r.advice}）", r.score >= 0.97f)
        assertTrue(r.passed)
        assertEquals(3, r.strokeCount)
    }

    @Test
    fun clear_resets_strokes_and_current() {
        val st = WritingState()
        st.strokes.add(listOf(Offset(1f, 1f), Offset(2f, 2f)))
        st.current = listOf(Offset(3f, 3f))
        st.clear()
        assertTrue(st.strokes.isEmpty())
        assertTrue(st.current.isEmpty())
        assertTrue(st.toPoints().isEmpty())
    }
}