package com.kana.app.core

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 书写评分 v2（对齐架构 ADR-005 的生产口径，权重与阈值均取自 SAD §5.7）：
 *
 *   score = 0.60·形状 + 0.20·方向 + 0.12·长度 + 0.08·起笔区，通过阈值 0.75
 *
 * 形状：把某一笔的用户轨迹与同一序号的标准轨迹各自重采样为 16 点，做 DTW（动态时间规整）后取
 *      平均点距，容差 = 画布边长 × 0.16；距离越大得分线性趋 0。
 * 方向：该笔首→尾单位向量与标准向量的点积，反向、垂直均不给分（抑制「倒着画」「横竖颠倒」）。
 * 长度：该笔弧长比 min/max，惩罚「只描一半」「拖出一长条」。
 * 起笔区：起点落在标准起点 0.10R 内得满分，0.35R 外为 0，中间线性。
 *
 * 笔数是硬约束：少笔、乱涂、多笔都会压到阈值以下。因为描红场景的标准轨迹就是屏幕上的引导线，
 * 用户抄写只有一种「正确解」，逐笔对齐不会产生「换笔顺被误判」的问题（该问题只存在于自由默写）。
 *
 * 说明：本类不依赖 Android，纯函数，可在 JVM 单元测试里跑全部正负样本。
 */
object StrokeEvaluator {

    const val PASS_THRESHOLD = 0.75f
    private const val W_SHAPE = 0.60f
    private const val W_DIR = 0.20f
    private const val W_LEN = 0.12f
    private const val W_START = 0.08f

    private const val SAMPLE_N = 16
    private const val SHAPE_TOL_RATIO = 0.16f
    private const val START_GOOD_RATIO = 0.10f
    private const val START_BAD_RATIO = 0.35f
    private const val INK_MAX = 2.2f
    private const val INK_MIN = 0.5f

    /** 长度比超过它 → 判为「这一笔太长」(LONG)；v3.5.0 逐笔指错新增，阈值在 StrokeEvaluatorTest 固定 */
    const val LONG_RATIO = 1.35f

    /** 逐笔提示码（与 [Result.adviceCode] 同风格；GOOD 表示这一笔没问题） */
    const val HINT_GOOD = "GOOD"
    const val HINT_REVERSED = "REVERSED"
    const val HINT_START_OFF = "START_OFF"
    const val HINT_SHORT = "SHORT"
    const val HINT_LONG = "LONG"
    const val HINT_SHAPE_OFF = "SHAPE_OFF"

    /**
     * 单笔诊断（v3.5.0「从打分到指错」）：评分循环里本来就逐笔算了四项得分，此前只留均值；
     * 现在把每一笔的结果留下来，界面可指出「第 N 笔方向反了 / 起笔偏了 / 太短 / 太长 / 形状偏了」。
     *
     * @property index 1-based 笔序号（界面「第 N 笔」与它一致）
     * @property lengthRatio 用户弧长 / 标准弧长（>1 偏长，<1 偏短；标准轨迹过短时记 1）
     * @property guideStart 该笔标准起笔点（0..255 坐标系，画布高亮红点用）
     */
    data class StrokeHint(
        val index: Int,
        val shape: Float,
        val direction: Float,
        val length: Float,
        val start: Float,
        val lengthRatio: Float,
        val code: String,
        val guideStart: Pt,
    ) {
        val isGood: Boolean get() = code == HINT_GOOD
    }

    data class Result(
        val score: Float,
        val shape: Float,
        val direction: Float,
        val length: Float,
        val start: Float,
        val strokeCount: Int,
        val guideCount: Int,
        val passed: Boolean,
        val stars: Int,
        val advice: String,
        /** v3.3.0 文案码：界面按当前语言映射（[advice] 保留中文原文，供测试断言与未知码兜底） */
        val adviceCode: String = "",
        /**
         * v3.5.0 逐笔诊断：笔数与标准一致时按笔序给每笔一条；缺笔/多笔时为空列表
         * （此时笔序号不可靠，只用全局 [adviceCode] 的 MISSING/EXTRA 提示）。
         */
        val perStrokes: List<StrokeHint> = emptyList(),
    )

    fun evaluate(user: List<List<Pt>>, guide: List<List<Pt>>, canvas: Float = 255f): Result {
        val g = guide.filter { it.size >= 2 }
        val u = user.filter { it.size >= 2 }
        if (g.isEmpty()) return failed(0f, 0, "没有标准轨迹", "NO_GUIDE")
        if (u.isEmpty()) return failed(0f, g.size, "没在格子里写字", "EMPTY")

        val tol = canvas * SHAPE_TOL_RATIO
        val gLen = totalLength(g)
        val uLen = totalLength(u)

        var shapeSum = 0f
        var dirSum = 0f
        var lenSum = 0f
        var startSum = 0f
        var dirWorst = 1f
        var startWorst = 1f
        val hints = ArrayList<StrokeHint>(g.size)

        for (i in g.indices) {
            if (i >= u.size) continue   // 缺笔 → 该笔四项全部计 0
            val gi = resample(g[i], SAMPLE_N)
            val ui = resample(u[i], SAMPLE_N)
            val meanDist = dtwMean(gi, ui)

            val shapeScore = (1f - meanDist / tol).coerceIn(0f, 1f)
            shapeSum += shapeScore

            val gv = unitVector(g[i].first(), g[i].last())
            val uv = unitVector(u[i].first(), u[i].last())
            val cos = gv.first * uv.first + gv.second * uv.second
            val dirScore = max(0f, cos)
            dirSum += dirScore
            if (dirScore < dirWorst) dirWorst = dirScore

            val gl = length(g[i])
            val ul = length(u[i])
            val lenScore = if (max(gl, ul) <= 0.01f) 1f else min(gl, ul) / max(gl, ul)
            lenSum += lenScore

            val sd = hypot(u[i].first().x - g[i].first().x, u[i].first().y - g[i].first().y)
            val startScore = startScore(sd, canvas)
            startSum += startScore
            if (startScore < startWorst) startWorst = startScore

            val ratio = if (gl <= 0.01f) 1f else ul / gl
            hints += StrokeHint(
                index = i + 1,
                shape = shapeScore,
                direction = dirScore,
                length = lenScore,
                start = startScore,
                lengthRatio = ratio,
                code = hintCode(dirScore, startScore, ratio, shapeScore),
                guideStart = g[i].first(),
            )
        }

        val gn = g.size.toFloat()
        val shape = shapeSum / gn
        val dir = dirSum / gn
        val len = lenSum / gn
        val start = startSum / gn

        var score = W_SHAPE * shape + W_DIR * dir + W_LEN * len + W_START * start

        // 笔数硬约束：缺笔直接压到阈值以下
        var advice = ""
        var adviceCode = ""
        val missing = g.size - u.size
        val extra = u.size - g.size
        when {
            missing > 0 -> {
                score = min(score, 0.66f)
                advice = "少写了 $missing 笔"
                adviceCode = "MISSING"
            }
            extra > 1 -> {
                score *= 0.80f
                advice = "多出了 $extra 笔，别涂改"
                adviceCode = "EXTRA"
            }
        }

        // 墨量异常：乱涂（墨量过大）或只在角落点了一下（过小）
        val inkRatio = if (gLen <= 0.01f) 1f else uLen / gLen
        when {
            inkRatio > INK_MAX -> {
                score *= 0.75f
                if (advice.isEmpty()) { advice = "线条重复涂了，一笔画到位"; adviceCode = "INK_HEAVY" }
            }
            inkRatio < INK_MIN -> {
                score *= 0.60f
                if (advice.isEmpty()) { advice = "写得太小了，撑满格子"; adviceCode = "TOO_SMALL" }
            }
        }

        // 反向/起笔错误：方向分与起笔分各自拉低整体，给出可执行的纠正
        if (advice.isEmpty()) {
            val pair = when {
                dirWorst < 0.25f -> "有一笔的方向反了，从起点画向终点" to "REVERSED"
                startWorst < 0.30f -> "起笔位置偏了，从红点开始" to "START_OFF"
                shape < 0.55f -> "字形偏了，先看一遍笔顺示范" to "SHAPE_OFF"
                len < 0.5f -> "有一笔短了，再描到位" to "SHORT"
                else -> "很好，保持这个手感" to "GOOD"
            }
            advice = pair.first
            adviceCode = pair.second
        }

        val s = score.coerceIn(0f, 1f)
        val passed = s >= PASS_THRESHOLD
        val stars = when {
            s >= 0.93f -> 3
            s >= 0.84f -> 2
            passed -> 1
            else -> 0
        }
        // 笔数不一致时笔序号不可靠（倒置笔顺 / 多写一笔都会错位），不给逐笔提示，由全局 MISSING/EXTRA 兜底
        val perStrokes = if (u.size == g.size) hints else emptyList()
        return Result(s, shape, dir, len, start, u.size, g.size, passed, stars, advice, adviceCode, perStrokes)
    }

    private fun failed(score: Float, guideCount: Int, advice: String, adviceCode: String) =
        Result(score, 0f, 0f, 0f, 0f, 0, guideCount, false, 0, advice, adviceCode)

    /**
     * 单笔问题码：优先级「方向 → 起笔 → 长度 → 形状」，阈值与全局 advice 的判定口径一致
     * （方向 <0.25、起笔 <0.30、长度比 <0.5、形状 <0.55；太长用 [LONG_RATIO]）。
     */
    fun hintCode(direction: Float, start: Float, lengthRatio: Float, shape: Float): String = when {
        direction < 0.25f -> HINT_REVERSED
        start < 0.30f -> HINT_START_OFF
        lengthRatio < 0.5f -> HINT_SHORT
        lengthRatio > LONG_RATIO -> HINT_LONG
        shape < 0.55f -> HINT_SHAPE_OFF
        else -> HINT_GOOD
    }

    /**
     * 取最需要改的至多 [limit] 条逐笔提示：过滤 GOOD，按「该笔最弱维度的缺口」从大到小，
     * 缺口相同按笔序。缺笔/多笔时 [Result.perStrokes] 为空 → 返回空（由全局提示兜底）。
     */
    fun worstHints(perStrokes: List<StrokeHint>, limit: Int = 3): List<StrokeHint> {
        if (limit <= 0) return emptyList()
        return perStrokes.asSequence()
            .filter { !it.isGood }
            .sortedWith(compareByDescending<StrokeHint> { severity(it) }.thenBy { it.index })
            .take(limit)
            .toList()
    }

    private fun severity(h: StrokeHint): Float = when (h.code) {
        HINT_REVERSED -> 1f - h.direction
        HINT_START_OFF -> 1f - h.start
        HINT_SHORT, HINT_LONG -> 1f - h.length
        HINT_SHAPE_OFF -> 1f - h.shape
        else -> 0f
    }

    private fun startScore(dist: Float, canvas: Float): Float {
        val good = canvas * START_GOOD_RATIO
        val bad = canvas * START_BAD_RATIO
        return when {
            dist <= good -> 1f
            dist >= bad -> 0f
            else -> 1f - (dist - good) / (bad - good)
        }
    }

    private fun unitVector(a: Pt, b: Pt): Pair<Float, Float> {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        return if (len <= 0.01f) 0f to 0f else dx / len to dy / len
    }

    fun totalLength(paths: List<List<Pt>>): Float {
        var sum = 0f
        for (p in paths) for (i in 0 until p.size - 1) sum += hypot(p[i + 1].x - p[i].x, p[i + 1].y - p[i].y)
        return sum
    }

    private fun length(p: List<Pt>): Float {
        var sum = 0f
        for (i in 0 until p.size - 1) sum += hypot(p[i + 1].x - p[i].x, p[i + 1].y - p[i].y)
        return sum
    }

    /** 等弧长重采样到 n 点（含首尾），消除点密度差异对 DTW 的影响 */
    fun resample(path: List<Pt>, n: Int): List<Pt> {
        if (path.size == 1) return List(n) { path[0] }
        val segs = ArrayList<Float>(path.size - 1)
        var total = 0f
        for (i in 0 until path.size - 1) {
            val d = hypot(path[i + 1].x - path[i].x, path[i + 1].y - path[i].y)
            segs.add(d)
            total += d
        }
        if (total <= 0.01f) return List(n) { path[0] }
        val out = ArrayList<Pt>(n)
        val step = total / (n - 1)
        out.add(path[0])
        var segIdx = 0
        var segPos = 0f
        for (k in 1 until n - 1) {
            var target = k * step
            while (segIdx < segs.size - 1 && target > segPos + segs[segIdx]) {
                segPos += segs[segIdx]
                segIdx++
            }
            val t = if (segs[segIdx] <= 0.01f) 0f else (target - segPos) / segs[segIdx]
            val a = path[segIdx]
            val b = path[segIdx + 1]
            out.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
        }
        out.add(path.last())
        return out
    }

    /** DTW 平均点距（两条等长采样序列，O(n²) 足够） */
    fun dtwMean(a: List<Pt>, b: List<Pt>): Float {
        val n = a.size
        val m = b.size
        val cost = Array(n) { FloatArray(m) }
        for (i in 0 until n) for (j in 0 until m) {
            cost[i][j] = hypot(a[i].x - b[j].x, a[i].y - b[j].y)
        }
        val acc = Array(n) { FloatArray(m) }
        acc[0][0] = cost[0][0]
        for (i in 1 until n) acc[i][0] = acc[i - 1][0] + cost[i][0]
        for (j in 1 until m) acc[0][j] = acc[0][j - 1] + cost[0][j]
        for (i in 1 until n) for (j in 1 until m) {
            acc[i][j] = cost[i][j] + minOf(acc[i - 1][j], acc[i][j - 1], acc[i - 1][j - 1])
        }
        // 归一化：DTW 路径长度约 n+m，取平均值可比
        return acc[n - 1][m - 1] / (n + m).toFloat()
    }

    /** 归一化到画布 0..255（若上游给的是像素坐标） */
    fun normalize(paths: List<List<Pt>>, canvas: Float): List<List<Pt>> {
        val s = 255f / canvas.coerceAtLeast(1f)
        return paths.map { p -> p.map { Pt(it.x * s, it.y * s) } }
    }

    /** 便捷：形状相似度是否达到「字形可辨」（用于教学提示，不用于通过判定） */
    fun shapeQuality(user: List<List<Pt>>, guide: List<List<Pt>>, canvas: Float = 255f): Float =
        evaluate(user, guide, canvas).shape
}
