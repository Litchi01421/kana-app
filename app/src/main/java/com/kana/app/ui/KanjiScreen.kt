package com.kana.app.ui

import com.kana.app.R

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.CardState
import com.kana.app.core.KanjiUnit
import com.kana.app.core.N5Kanji
import com.kana.app.data.Speaker
import kotlinx.coroutines.delay
import kotlin.math.min

/**
 * N5 汉字浏览页（v3.8.0）：左侧列表选字，上方大卡用 KanjiVG 真实笔顺逐笔演示（可重播）；
 * 展示音读/训读、释义与例词。进度徽标复用现有 card_state（`k:<id>:RECOG`）。
 */
@Composable
fun KanjiScreen(
    kanji: List<KanjiUnit>,
    states: Map<String, CardState>,
    speaker: Speaker,
    onStartQuiz: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Wa.c
    var selectedId by remember { mutableStateOf(kanji.firstOrNull()?.id) }
    val selected = kanji.firstOrNull { it.id == selectedId } ?: kanji.firstOrNull()

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.kanji_title), onBack = onBack, trailing = {
                KawaiiTag(stringResource(R.string.kanji_progress, kanji.size), tone = WaTone.Neutral)
            })

            Spacer(Modifier.height(WaSize.gapSm))
            Text(stringResource(R.string.kanji_sub), style = WaType.small, color = c.textSecondary)

            Spacer(Modifier.height(WaSize.gapMd))

            if (selected != null) {
                KanjiDetailCard(
                    kanji = selected,
                    onListen = { runCatching { speaker.speak(selected.kun) } },
                )
            }

            Spacer(Modifier.height(WaSize.gapMd))

            KanjiButtonRow(onStartQuiz = onStartQuiz)

            Spacer(Modifier.height(WaSize.gapMd))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = WaSize.gapLg),
            ) {
                items(kanji, key = { it.id }) { k ->
                    KanjiRow(
                        kanji = k,
                        active = k.id == selectedId,
                        learned = states.containsKey(N5Kanji.cardId(k)),
                        onClick = { selectedId = k.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun KanjiButtonRow(onStartQuiz: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        KawaiiButton(
            stringResource(R.string.kanji_start_quiz),
            onStartQuiz,
            modifier = Modifier.weight(1f).testTag("kanjiStartQuiz"),
            variant = WaButtonVariant.Primary,
            height = WaSize.primaryHeight,
            fillWidth = true,
        )
    }
}

@Composable
private fun KanjiDetailCard(
    kanji: KanjiUnit,
    onListen: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(padding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KanjiStrokeDemo(
                kanji = kanji,
                modifier = Modifier
                    .size(132.dp)
                    .testTag("kanji-demo-${kanji.id}"),
            )
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(kanji.char, style = WaType.display, color = c.textPrimary)
                    Spacer(Modifier.width(10.dp))
                    KawaiiIconButton(
                        icon = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.kanji_listen),
                        onClick = onListen,
                        modifier = Modifier.testTag("kanji-listen-${kanji.id}"),
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.kanji_on, kanji.on), style = WaType.body, color = c.textSecondary)
                Text(stringResource(R.string.kanji_kun, kanji.kun), style = WaType.body, color = c.textSecondary)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isChineseUi()) kanji.cn else kanji.en,
                    style = WaType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary,
                )
                Text(
                    stringResource(R.string.kanji_example, kanji.ex, kanji.exCn),
                    style = WaType.small,
                    color = c.textSecondary,
                )
            }
        }
    }
}

/**
 * 逐笔笔顺演示：按 KanjiVG 笔画顺序逐笔绘出，播完定格；「重播」按钮复位再演一遍。
 * 坐标与练字格一致（0..255 折线映射到画布）。
 */
@Composable
private fun KanjiStrokeDemo(kanji: KanjiUnit, modifier: Modifier = Modifier) {
    val c = Wa.c
    var replay by remember { mutableIntStateOf(0) }
    var reveal by remember(kanji.id, replay) { mutableFloatStateOf(0f) }

    LaunchedEffect(kanji.id, replay) {
        reveal = 0f
        val total = (kanji.strokes.size * 10).coerceAtLeast(1)
        val step = 1f / total
        while (reveal < 1f) {
            reveal += step
            delay(18)
        }
        reveal = 1f
    }

    Box(modifier) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val side = min(w, h)
            val s = side / 255f
            val ox = (w - 255f * s) / 2f
            val oy = (h - 255f * s) / 2f

            drawRoundRect(
                color = c.container,
                topLeft = Offset(0f, 0f),
                size = Size(w, h),
                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
            )
            val shown = kanji.strokes.size * reveal.coerceIn(0f, 1f)
            val ink = c.textPrimary
            val width = 10.dp.toPx()
            kanji.strokes.forEachIndexed { i, stroke ->
                val frac = (shown - i).coerceIn(0f, 1f)
                if (frac <= 0f) return@forEachIndexed
                val n = (((stroke.size - 1) * frac).toInt() + 1).coerceIn(1, stroke.size)
                val path = Path()
                for (k in 0 until n) {
                    val px = ox + stroke[k].x * s
                    val py = oy + stroke[k].y * s
                    if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path,
                    color = ink,
                    style = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
        }
        // 重播按钮置于演示格右下角
        Row(Modifier.align(Alignment.BottomEnd).padding(4.dp)) {
            KawaiiIconButton(
                icon = Icons.Rounded.Replay,
                contentDescription = stringResource(R.string.kanji_replay),
                onClick = { replay++ },
                modifier = Modifier.testTag("kanji-replay-${kanji.id}"),
            )
        }
    }
}

@Composable
private fun KanjiRow(
    kanji: KanjiUnit,
    active: Boolean,
    learned: Boolean,
    onClick: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(
        fill = if (active) c.brandLight else c.container,
        padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
        onClick = onClick,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(kanji.char, style = WaType.h2, color = c.textPrimary)
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(kanji.kun, style = WaType.body, color = c.textSecondary)
                Text(
                    if (isChineseUi()) kanji.cn else kanji.en,
                    style = WaType.small,
                    color = c.textSecondary,
                )
            }
            if (learned) Text("✓", style = WaType.small, color = c.success, fontWeight = FontWeight.Bold)
        }
    }
}
