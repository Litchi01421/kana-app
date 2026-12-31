package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.KanaUnit
import com.kana.app.core.StrokeEvaluator
import com.kana.app.core.Vocab
import com.kana.app.data.Speaker

/**
 * 书写道场（v0.4 新增，修复「书写练习没办法写啊？？？」的根因）：
 *
 * v0.3 首页「书写练习」入口误接 to 五十音图，ChartScreen 详情弹窗也没有书写按钮，全 App 只能在
 * 学习会话的书写卡里写字。本屏是独立、随时可用的书写练习：
 * - 平假名 / 片假名切换 + 横向假名选择条（142 字全可练）
 * - 大字练字格（KanaPad，与学习会话同一套手势/坐标/评分）
 * - 「看笔顺」逐笔动画（有限时长）、起笔序号徽章、字源提示、逐笔评分 + 四维指标
 */
@Composable
fun WriteScreen(
    units: List<KanaUnit>,
    initialUnit: KanaUnit?,
    speaker: Speaker,
    speakEnabled: Boolean = true,
    onBack: () -> Unit,
) {
    val c = Wa.c
    var script by remember { mutableStateOf(initialUnit?.script ?: "hiragana") }
    var selectedId by remember { mutableStateOf(initialUnit?.id ?: units.firstOrNull { it.script == script }?.id) }
    val list = remember(units, script) { units.filter { it.script == script } }
    val unit = remember(units, selectedId) { units.firstOrNull { it.id == selectedId } ?: list.first() }
    val en = !isChineseUi()
    val origin = remember(unit.id, en) { originOf(unit, en) }

    val state = remember(unit.id) { WritingState() }
    var result by remember(unit.id) { mutableStateOf<StrokeEvaluator.Result?>(null) }
    // v3.5.0 逐笔指错：取最需要改的至多 3 笔 → 画布高亮 + 面板逐条列出
    val hints = remember(result) { result?.let { StrokeEvaluator.worstHints(it.perStrokes) }.orEmpty() }
    val highlightStrokes = remember(hints) { hints.map { it.index - 1 }.toSet() }
    var demoNonce by remember(unit.id) { mutableIntStateOf(0) }
    val reveal = remember(unit.id) { Animatable(1f) }

    LaunchedEffect(demoNonce) {
        if (demoNonce == 0) return@LaunchedEffect
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 900 + unit.strokes.size * 260))
        reveal.snapTo(1f)
    }

    // 自动发音：换到新字就自动读一遍（与学习会话同一语义）
    LaunchedEffect(unit.id, speakEnabled) {
        if (speakEnabled) speaker.speak(unit.ch)
    }
    val vocab = remember(unit.id) { Vocab.forUnit(unit) }

    val listState = rememberLazyListState()
    val selectedIndex = list.indexOfFirst { it.id == unit.id }
    LaunchedEffect(unit.id, script) {
        if (selectedIndex >= 0) listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.write_title), onBack = onBack, trailing = {
                KawaiiTag(stringResource(R.string.write_tag), tone = WaTone.Brand)
            })

            // 平假名 / 片假名切换
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScriptPill(stringResource(R.string.chart_hiragana), script == "hiragana", Modifier.weight(1f)) {
                    script = "hiragana"
                    selectedId = units.firstOrNull { it.script == "hiragana" }?.id
                }
                ScriptPill(stringResource(R.string.chart_katakana), script == "katakana", Modifier.weight(1f)) {
                    script = "katakana"
                    selectedId = units.firstOrNull { it.script == "katakana" }?.id
                }
            }

            Spacer(Modifier.height(8.dp))

            // 横向假名选择条
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                itemsIndexed(list, key = { _, u -> u.id }) { _, u ->
                    val active = u.id == unit.id
                    val shape = RoundedCornerShape(14.dp)
                    Box(
                        Modifier
                            .size(44.dp)
                            .background(if (active) c.brand else c.container, shape)
                            .border(2.dp, c.ink, shape)
                            .clickable {
                                selectedId = u.id
                                runCatching { speaker.speak(u.ch) }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            u.ch,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (active) c.onBrand else c.textPrimary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 标题 + 字源 + 看笔顺
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.trace_title, unit.ch), style = WaType.h2, color = c.textPrimary)
                        Spacer(Modifier.width(6.dp))
                        KawaiiTag(unit.romaji, tone = WaTone.Neutral)
                    }
                    Text(
                        origin?.let { stringResource(R.string.trace_origin, it.kanji, unit.ch) } ?: stringResource(R.string.trace_hint),
                        style = WaType.small,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                KawaiiButton(stringResource(R.string.trace_show_strokes), { demoNonce++ }, variant = WaButtonVariant.Sky, height = 44.dp)
            }

            Spacer(Modifier.height(8.dp))

            KanaPadFrame(Modifier.fillMaxWidth().weight(1f)) {
                KanaPad(
                    unit = unit,
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    reveal = reveal.value,
                    highlightStrokes = highlightStrokes,
                )
            }

            Spacer(Modifier.height(10.dp))

            // 笔数说明 + 重写 / 完成
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(pluralStringResource(R.plurals.trace_strokes_from_dot, unit.strokes.size, unit.strokes.size), style = WaType.small, color = c.textSecondary)
                    Text(
                        pluralStringResource(R.plurals.trace_drawn, state.strokes.size, state.strokes.size),
                        style = WaType.body.copy(fontWeight = FontWeight.Bold),
                        color = if (state.strokes.isNotEmpty()) c.brandText else c.textPlaceholder,
                    )
                }
                KawaiiButton(
                    stringResource(R.string.trace_rewrite),
                    {
                        state.clear()
                        result = null
                    },
                    variant = WaButtonVariant.Secondary,
                    height = WaSize.controlHeight,
                )
                KawaiiButton(
                    stringResource(R.string.common_done),
                    { if (state.strokes.isNotEmpty()) result = state.evaluate(unit) },
                    variant = WaButtonVariant.Primary,
                    height = WaSize.controlHeight,
                    enabled = state.strokes.isNotEmpty() && result == null,
                )
            }

            // 评分结果面板（完成后展开，重写或换字即收起）
            val r = result
            if (r != null) {
                Spacer(Modifier.height(8.dp))
                val ok = r.passed
                KawaiiCard(
                    fill = if (ok) c.successLight else c.errorLight,
                    padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FoxMascot(Modifier.size(48.dp), mood = if (ok) FoxMood.CHEER else FoxMood.THINK)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (ok) stringResource(R.string.trace_result_good) else stringResource(R.string.trace_result_once_more),
                                    style = WaType.h2,
                                    color = if (ok) c.successText else c.errorText,
                                )
                                Spacer(Modifier.width(8.dp))
                                KawaiiStars(r.stars, total = 3, size = 20)
                            }
                            Text(
                                stringResource(R.string.score_line, (r.score * 100).toInt(), strokeAdvice(r)),
                                style = WaType.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = c.textPrimary,
                            )
                        }
                        Box(
                            Modifier.size(42.dp).background(c.container, RoundedCornerShape(14.dp)).border(2.dp, c.ink, RoundedCornerShape(14.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(unit.ch, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WriteMetric(stringResource(R.string.metric_shape), r.shape)
                        WriteMetric(stringResource(R.string.metric_direction), r.direction)
                        WriteMetric(stringResource(R.string.metric_length), r.length)
                        WriteMetric(stringResource(R.string.metric_start), r.start)
                    }
                    if (hints.isNotEmpty()) {
                        Column(Modifier.testTag("stroke-hints")) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                stringResource(R.string.stroke_hint_title),
                                style = WaType.small.copy(fontWeight = FontWeight.ExtraBold),
                                color = c.textPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            hints.forEach { h ->
                                Text("• " + strokeHint(h), style = WaType.small, color = c.textPrimary)
                            }
                        }
                    }
                }
            }
            val w = vocab.first
            if (w != null) {
                Spacer(Modifier.height(8.dp))
                VocabStrip(word = w, target = unit.ch, label = vocabLabel(vocab.kind), onSpeak = { speaker.speakWord(w.id) })
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ScriptPill(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Wa.c
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(48.dp)
            .background(if (active) c.brandLight else c.container, shape)
            .border(2.dp, if (active) c.brand else c.ink, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WaType.body.copy(fontWeight = FontWeight.ExtraBold),
            color = if (active) c.brandText else c.textPrimary,
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.WriteMetric(label: String, value: Float) {
    val c = Wa.c
    val color = when {
        value >= 0.8f -> c.success
        value >= 0.5f -> c.warning
        else -> c.error
    }
    Column(Modifier.weight(1f)) {
        Text(label, style = WaType.small, color = c.textSecondary)
        Spacer(Modifier.height(3.dp))
        KawaiiProgress(progress = value, height = 8.dp, color = color)
        Spacer(Modifier.height(2.dp))
        Text("${kotlin.math.round(value.coerceIn(0f, 1f) * 100).toInt()}%", fontSize = 10.sp, color = c.textPlaceholder)
    }
}