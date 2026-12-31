package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.CardState
import com.kana.app.core.Fsrs
import com.kana.app.core.KanaUnit
import com.kana.app.core.LearnPolicy
import com.kana.app.core.LearningScience
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf

/**
 * 学习报告（v0.4「和かわ」）：NavBar + 2 数据卡 + 记忆曲线卡 + 7 日柱卡 + 按行进度卡 + 口径说明。
 * 图表线/柱/网格全部走卡通风令牌：品牌粉折线 + 樱花粉面积、圆角柱、圆角进度条，深浅两套都满足对比度。
 */
@Composable
fun StatsScreen(
    units: List<KanaUnit>,
    states: Map<String, CardState>,
    todayReviews: Int,
    todayCorrect: Int,
    streak: Int,
    last7: List<Pair<String, Int>>,
    onBack: () -> Unit,
) {
    val c = Wa.c
    val now = remember { System.currentTimeMillis() }
    val masteredClear = remember(states) { countMastered(units, states, now, "basic") }
    val masteredAll = remember(states) { countMastered(units, states, now, null) }
    val forecast = remember(states) { LearningScience.forecast(states.values, now, 14) }
    val accuracy = if (todayReviews == 0) 0 else todayCorrect * 100 / todayReviews
    val maxBar = (last7.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.stats_title), onBack = onBack, trailing = { KawaiiTag(stringResource(R.string.home_streak, streak), tone = WaTone.Sun) })
            Spacer(Modifier.height(4.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DataCard(Modifier.weight(1f), stringResource(R.string.label_today_accuracy), "$accuracy%", pluralStringResource(R.plurals.stats_today_ratio, todayReviews, todayCorrect, todayReviews), WaTone.Success)
                    DataCard(Modifier.weight(1f), stringResource(R.string.stats_mastered_clear), "$masteredClear", stringResource(R.string.stats_mastered_hint, LearnPolicy.CLEAR_GATE), WaTone.Brand)
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(18.dp)) {
                            sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.brand)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_retention_title), style = WaType.title, color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        KawaiiTag(stringResource(R.string.stats_forecast_tag), tone = WaTone.Brand)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.stats_retention_desc), style = WaType.small, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.height(118.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Text("100%", fontSize = 10.sp, color = c.textPlaceholder)
                            Text("50%", fontSize = 10.sp, color = c.textPlaceholder)
                            Text("0%", fontSize = 10.sp, color = c.textPlaceholder)
                        }
                        Spacer(Modifier.width(8.dp))
                        ForecastChart(
                            forecast,
                            Modifier.weight(1f).height(118.dp),
                            line = c.brand,
                            grid = c.border,
                            fill = c.brand.copy(alpha = 0.14f),
                            dot = c.sky,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.stats_day_today), fontSize = 10.sp, color = c.textPlaceholder)
                        Text(stringResource(R.string.stats_day7), fontSize = 10.sp, color = c.textPlaceholder)
                        Text(stringResource(R.string.stats_day14), fontSize = 10.sp, color = c.textPlaceholder)
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(18.dp)) {
                            sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.sky)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.stats_week_title), style = WaType.title, color = c.textPrimary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        last7.forEach { (day, n) ->
                            val h = (n.toFloat() / maxBar * 64).coerceAtLeast(if (n == 0) 4f else 10f)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("$n", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.BottomCenter) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(h.dp)
                                            .background(
                                                if (n == 0) c.containerAlt else c.brandLight,
                                                RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp),
                                            ),
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(day.takeLast(2), fontSize = 10.sp, color = c.textPlaceholder)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.stats_rows_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    val rowTones = listOf(c.brand, c.sky, c.sun, c.success)
                    units.filter { it.script == "hiragana" && it.group == "basic" }.groupBy { it.row }.toList()
                        .forEachIndexed { idx, (row, rowUnits) ->
                            val done = rowUnits.count { u ->
                                Fsrs.mastered(states[cardIdOf(u.id, Skill.RECOG)], now, LearnPolicy.MASTERY_DAYS)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(bottom = 8.dp),
                            ) {
                                Text(
                                    rowLabel(row),
                                    style = WaType.small.copy(fontWeight = FontWeight.Bold),
                                    color = c.textSecondary,
                                    modifier = Modifier.widthIn(min = 44.dp),
                                )
                                KawaiiProgress(
                                    progress = done.toFloat() / rowUnits.size,
                                    modifier = Modifier.weight(1f),
                                    height = 10.dp,
                                    color = rowTones[idx % rowTones.size],
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "$done/${rowUnits.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = c.textSecondary,
                                    modifier = Modifier.width(40.dp),
                                )
                            }
                        }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.stats_note_title), style = WaType.title, color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        DarumaDoll(Modifier.size(46.dp))
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        pluralStringResource(R.plurals.stats_note_body, LearnPolicy.MASTERY_DAYS.toInt(), LearnPolicy.MASTERY_DAYS.toInt(), masteredAll),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun DataCard(modifier: Modifier, label: String, value: String, hint: String, tone: WaTone) {
    val c = Wa.c
    KawaiiCard(modifier = modifier, padding = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = WaType.small, color = c.textSecondary)
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(8.dp)
                    .background(toneFg(tone), RoundedCornerShape(4.dp)),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(value, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(hint, style = WaType.small, color = c.textSecondary, maxLines = 1)
    }
}

private fun countMastered(units: List<KanaUnit>, states: Map<String, CardState>, now: Long, group: String?): Int {
    var n = 0
    for (u in units) {
        if (group != null && u.group != group) continue
        val a = Fsrs.mastered(states[cardIdOf(u.id, Skill.RECOG)], now, LearnPolicy.MASTERY_DAYS)
        val b = Fsrs.mastered(states[cardIdOf(u.id, Skill.WRITE)], now, LearnPolicy.MASTERY_DAYS)
        if (a && b) n++
    }
    return n
}

@Composable
private fun ForecastChart(values: List<Float>, modifier: Modifier, line: Color, grid: Color, fill: Color, dot: Color) {
    Canvas(modifier) {
        if (values.isEmpty()) return@Canvas
        val padX = 6.dp.toPx()
        val padY = 7.dp.toPx()
        val chartW = (size.width - padX * 2).coerceAtLeast(1f)
        val chartH = (size.height - padY * 2).coerceAtLeast(1f)
        val bottom = padY + chartH
        for (i in 0..2) {
            val y = padY + chartH * i / 2f
            drawLine(grid, Offset(padX, y), Offset(size.width - padX, y), 1.5f)
        }
        val dx = chartW / (values.size - 1).coerceAtLeast(1)
        fun xOf(i: Int) = padX + i * dx
        fun yOf(v: Float) = padY + chartH * (1f - v.coerceIn(0f, 1f))

        values.forEachIndexed { i, v ->
            val x = xOf(i)
            val top = yOf(v)
            // 最后一列的矩形宽度必须裁到画布右边界，否则会画到卡片外面（Canvas 默认不裁剪）
            val w = minOf(dx, size.width - padX - x).coerceAtLeast(0f)
            if (w <= 0f) return@forEachIndexed
            drawRect(color = fill, topLeft = Offset(x, top), size = Size(w, bottom - top))
        }
        // 平滑曲线：用折线中点做二次贝塞尔，视觉更「卡哇伊」且不改变数据点位置
        val path = Path().apply {
            moveTo(xOf(0), yOf(values[0]))
            for (i in 1 until values.size) {
                val prevX = xOf(i - 1)
                val prevY = yOf(values[i - 1])
                val x = xOf(i)
                val y = yOf(values[i])
                val midX = (prevX + x) / 2f
                val midY = (prevY + y) / 2f
                quadraticTo(prevX, prevY, midX, midY)
                if (i == values.size - 1) lineTo(x, y)
            }
        }
        drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        // 今天 / 第 7 天 / 第 14 天 三个节点圆点（留了 padY，圆点不再被画布上沿切掉）
        listOf(0, 6, values.size - 1).distinct().filter { it in values.indices }.forEach { i ->
            val center = Offset(xOf(i), yOf(values[i]))
            drawCircle(Color.White, radius = 5.dp.toPx(), center = center)
            drawCircle(dot, radius = 3.5.dp.toPx(), center = center)
        }
    }
}
