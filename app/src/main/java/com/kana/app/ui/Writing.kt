package com.kana.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import com.kana.app.core.StrokeEvaluator
import kotlin.math.min

/**
 * 书写状态（指针像素坐标 → 0..255 逻辑坐标的换算只在这里做一次）。
 *
 * 历史教训：v0.3 的 WriteCard 把坐标反算内联在 SessionScreen 里，ChartScreen 的详情弹窗又没有书写入口，
 * 导致「书写练习」入口指向五十音图、永远到不了书写界面（用户：「书写练习没办法写啊？？？」）。
 * v0.4 把状态与画布抽成 Writing.kt，SessionScreen 的描写卡与 WriteScreen「书写道场」共用同一套实现，
 * 保证两处手势、坐标、评分完全一致。
 */
class WritingState {
    val strokes = mutableStateListOf<List<Offset>>()
    var current by mutableStateOf<List<Offset>>(emptyList())
    var canvasSize by mutableStateOf(IntSize.Zero)

    fun clear() {
        strokes.clear()
        current = emptyList()
    }

    /** 指针像素坐标 → 评分使用的 0..255 逻辑坐标（与引导线同一坐标系） */
    fun toPoints(): List<List<Pt>> {
        val w = canvasSize.width.coerceAtLeast(1).toFloat()
        val h = canvasSize.height.coerceAtLeast(1).toFloat()
        val s = min(w, h) / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f
        return strokes.map { st -> st.map { Pt((it.x - ox) / s, (it.y - oy) / s) } }
    }

    fun evaluate(unit: KanaUnit): StrokeEvaluator.Result =
        StrokeEvaluator.evaluate(toPoints(), unit.strokes, 255f)
}

/**
 * 樱花练字格：田字虚线格 + 逐笔引导 + 起笔序号徽章 + 实时墨迹。
 * testTag 固定为 `write-canvas`（E2E 依赖）。
 *
 * @param reveal 1f = 完整引导；<1 时按比例揭示前若干笔（「看笔顺」动画）
 * @param highlightNext 是否用品牌色高亮「下一笔」
 * @param highlightStrokes v3.5.0 逐笔指错：要改的那几笔（0-based 下标）用错误色虚线叠在墨迹上，
 *   并在标准起笔点画红圈——对应文案「第 N 笔……从红点起笔」
 */
@Composable
fun KanaPad(
    unit: KanaUnit,
    state: WritingState,
    modifier: Modifier = Modifier,
    reveal: Float = 1f,
    highlightNext: Boolean = true,
    showBadges: Boolean = true,
    highlightStrokes: Set<Int> = emptySet(),
) {
    val c = Wa.c
    Canvas(
        modifier
            .testTag("write-canvas")
            .onSizeChanged { state.canvasSize = it }
            .pointerInput(unit.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val id = down.id
                    state.current = listOf(down.position)
                    var pressed = true
                    while (pressed) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == id } ?: break
                        change.consume()
                        state.current = state.current + change.position
                        pressed = change.pressed
                    }
                    // 误触（单点 / 原地抖动 < 5dp）不计入笔数，避免「点了下格子」就多一笔
                    val pts = state.current
                    val moved = pts.zipWithNext().sumOf { (a, b) -> (b - a).getDistance().toDouble() }
                    if (pts.size >= 2 && moved >= 5.dp.toPx()) state.strokes.add(pts)
                    state.current = emptyList()
                }
            },
    ) {
        val w = size.width
        val h = size.height
        val side = min(w, h)
        val s = side / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f

        // 1) 练字纸：白纸圆角 + 粉樱虚线田字格
        drawRoundRect(
            color = c.container,
            topLeft = Offset(0f, 0f),
            size = Size(w, h),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
        )
        val grid = c.brand.copy(alpha = if (c.isDark) 0.42f else 0.30f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()), 0f)
        val inset = 8.dp.toPx()
        drawRoundRect(
            color = grid,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2, h - inset * 2),
            cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx()),
            style = Stroke(width = 1.6.dp.toPx(), pathEffect = dash),
        )
        drawLine(grid, Offset(ox + 127.5f * s, inset), Offset(ox + 127.5f * s, h - inset), strokeWidth = 1.2.dp.toPx(), pathEffect = dash)
        drawLine(grid, Offset(inset, oy + 127.5f * s), Offset(w - inset, oy + 127.5f * s), strokeWidth = 1.2.dp.toPx(), pathEffect = dash)

        // 2) 引导线：已写完的笔不再显示引导（由墨迹接管）
        val done = state.strokes.size.coerceAtMost(unit.strokes.size)
        val shown = unit.strokes.size * reveal.coerceIn(0f, 1f)
        val guideWidth = 9.dp.toPx()
        unit.strokes.forEachIndexed { i, stroke ->
            val frac = (shown - i).coerceIn(0f, 1f)
            if (frac <= 0f) return@forEachIndexed
            if (reveal >= 1f && i < done) return@forEachIndexed
            val isNext = highlightNext && i == done && reveal >= 1f
            val color = if (isNext) c.brand.copy(alpha = if (c.isDark) 0.90f else 0.80f) else c.textPlaceholder.copy(alpha = 0.42f)
            val n = (((stroke.size - 1) * frac).toInt() + 1).coerceIn(1, stroke.size)
            val path = Path()
            for (k in 0 until n) {
                val px = ox + stroke[k].x * s
                val py = oy + stroke[k].y * s
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, color = color, style = Stroke(width = guideWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // 3) 起笔序号徽章：只画还没写的笔
        if (showBadges && reveal >= 1f) {
            for (i in done until unit.strokes.size) {
                val p0 = unit.strokes[i].first()
                val center = Offset(ox + p0.x * s, oy + p0.y * s)
                val isNext = highlightNext && i == done
                val r = (if (isNext) 11.dp else 8.dp).toPx()
                drawCircle(if (isNext) c.brand else c.brand.copy(alpha = 0.55f), radius = r, center = center)
                drawCircle(Color.White, radius = r, center = center, style = Stroke(width = 1.6.dp.toPx()))
                drawStepNumber("${i + 1}", center, if (isNext) 12f else 9f)
            }
        }

        // 4) 用户墨迹
        val ink = c.textPrimary
        val inkWidth = 13.dp.toPx()
        state.strokes.forEach { stroke -> drawInkStroke(stroke, ink, inkWidth) }
        if (state.current.isNotEmpty()) drawInkStroke(state.current, ink.copy(alpha = 0.85f), inkWidth)

        // 5) v3.5.0 逐笔指错：错误笔用错误色虚线叠在墨迹上 + 标准起笔点红圈（不遮挡已有笔迹的判断）
        if (highlightStrokes.isNotEmpty() && reveal >= 1f) {
            val err = c.error
            highlightStrokes.forEach { idx ->
                val stroke = unit.strokes.getOrNull(idx) ?: return@forEach
                val path = Path()
                stroke.forEachIndexed { k, pt ->
                    val px = ox + pt.x * s
                    val py = oy + pt.y * s
                    if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path,
                    color = err,
                    style = Stroke(
                        width = 4.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()), 0f),
                    ),
                )
                val p0 = stroke.first()
                val center = Offset(ox + p0.x * s, oy + p0.y * s)
                val r = 11.dp.toPx()
                drawCircle(Color.White, radius = r, center = center)
                drawCircle(err, radius = r, center = center, style = Stroke(width = 3.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawStepNumber(text: String, center: Offset, sizeSp: Float) {
    drawContext.canvas.nativeCanvas.drawText(
        text,
        center.x,
        center.y + sizeSp * 0.36f * density,
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.WHITE
            textSize = sizeSp * density
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        },
    )
}

private fun DrawScope.drawInkStroke(points: List<Offset>, color: Color, width: Float) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        drawCircle(color, radius = width / 2f, center = points[0])
        return
    }
    val path = Path().apply {
        moveTo(points[0].x, points[0].y)
        if (points.size == 2) {
            lineTo(points[1].x, points[1].y)
        } else {
            for (i in 1 until points.size - 1) {
                val mid = Offset((points[i].x + points[i + 1].x) / 2f, (points[i].y + points[i + 1].y) / 2f)
                quadraticBezierTo(points[i].x, points[i].y, mid.x, mid.y)
            }
            lineTo(points.last().x, points.last().y)
        }
    }
    drawPath(path, color = color, style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
/** 练字格的贴纸外框：2dp 可可棕描边 + 4dp 硬投影（KanaPad 自己画白纸与田字格） */
@Composable
fun KanaPadFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val c = Wa.c
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.drawBehind {
            val d = 4.dp.toPx()
            drawRoundRect(
                color = c.shadow,
                topLeft = Offset(d, d),
                size = size,
                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
            )
        },
    ) {
        content()
        Box(Modifier.matchParentSize().border(2.dp, c.ink, shape))
    }
}
