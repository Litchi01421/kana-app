package com.kana.app.core

import kotlin.math.hypot

/**
 * 描写评分（演示版实现）：覆盖率 + 墨量比。
 *
 * 说明：生产版（ADR-005）采用「逐笔 DTW + 方向/长度/起笔区」检查笔顺；
 * 演示版的内容轨迹由字形骨架生成（非人工笔顺数据），因此只做「描红覆盖度」评分，
 * 不判定笔顺对错，避免给出错误的教学结论。阈值与公式在 StrokeScoreTest 中有固定用例。
 */
object StrokeScore {

    private const val COVER_TOL_RATIO = 0.095f   // 容差 = 画布边长 * 0.095（≈24/255）
    const val PASS_THRESHOLD = 0.62f

    data class Result(val score: Float, val coverage: Float, val lengthRatio: Float, val passed: Boolean)

    fun evaluate(user: List<List<Pt>>, guide: List<List<Pt>>, canvas: Float = 255f): Result {
        val guideSegs = segments(guide)
        val userSegs = segments(user)
        val userLen = pathLength(user)
        val guideLen = pathLength(guide)
        if (guideSegs.isEmpty() || userSegs.isEmpty() || userLen < 1f) {
            return Result(0f, 0f, 0f, false)
        }

        val tol = canvas * COVER_TOL_RATIO
        val samples = resample(guide, 3.0f)
        var hit = 0
        for (s in samples) {
            if (minDistance(s, userSegs) <= tol) hit++
        }
        val coverage = hit.toFloat() / samples.size

        val lengthRatio = userLen / guideLen.coerceAtLeast(1f)
        var score = coverage
        if (lengthRatio < 0.55f) score *= (lengthRatio / 0.55f).coerceIn(0f, 1f)
        if (lengthRatio > 2.6f) score *= 0.82f

        return Result(
            score = score.coerceIn(0f, 1f),
            coverage = coverage,
            lengthRatio = lengthRatio,
            passed = score >= PASS_THRESHOLD,
        )
    }

    private fun segments(paths: List<List<Pt>>): List<FloatArray> {
        val out = ArrayList<FloatArray>(64)
        for (p in paths) for (i in 0 until p.size - 1) {
            out += floatArrayOf(p[i].x, p[i].y, p[i + 1].x, p[i + 1].y)
        }
        return out
    }

    fun pathLength(paths: List<List<Pt>>): Float {
        var len = 0f
        for (p in paths) for (i in 0 until p.size - 1) {
            len += hypot(p[i + 1].x - p[i].x, p[i + 1].y - p[i].y)
        }
        return len
    }

    /** 按固定步长重采样（避免长笔画因点少而权重偏低） */
    fun resample(paths: List<List<Pt>>, step: Float): List<Pt> {
        val out = ArrayList<Pt>(256)
        for (p in paths) {
            out += p[0]
            var carry = 0f
            for (i in 0 until p.size - 1) {
                val a = p[i]
                val b = p[i + 1]
                val seg = hypot(b.x - a.x, b.y - a.y)
                if (seg <= 0f) continue
                var pos = step - carry
                while (pos <= seg) {
                    val t = pos / seg
                    out += Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                    pos += step
                }
                carry = (carry + seg) % step
            }
        }
        return out
    }

    private fun minDistance(p: Pt, segs: List<FloatArray>): Float {
        var best = Float.MAX_VALUE
        for (s in segs) {
            val d = pointSegment(p.x, p.y, s[0], s[1], s[2], s[3])
            if (d < best) best = d
        }
        return best
    }

    private fun pointSegment(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val l2 = dx * dx + dy * dy
        if (l2 <= 1e-6f) return hypot(px - x1, py - y1)
        var t = ((px - x1) * dx + (py - y1) * dy) / l2
        if (t < 0f) t = 0f
        if (t > 1f) t = 1f
        return hypot(px - (x1 + t * dx), py - (y1 + t * dy))
    }
}
