package com.kana.app.ui

import com.kana.app.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kana.app.core.KanaUnit
import com.kana.app.core.StrokeEvaluator
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import org.json.JSONObject

/**
 * 听音写假名（v3.7.0 二期）：先播读音（隐藏目标字），儿童在练字格手写该假名；
 * 复用 [WritingState] / [KanaPad] 同一套坐标与 [StrokeEvaluator] 逐笔指错。
 * 音频复用内置离线假名发音，不新增网络 / 权限 / TTS 依赖。
 * 听写为练习模式：不写 card_state（不进 FSRS 调度与今日正确率），仅留 ANSWER 事件痕。
 */
@Composable
fun DictationScreen(
    units: List<KanaUnit>,
    repo: Repo,
    speaker: Speaker,
    speakEnabled: Boolean,
    onBack: () -> Unit,
) {
    val c = Wa.c
    val sequence = remember(units) {
        units.filter { it.script == "hiragana" }.ifEmpty { units }.take(8)
    }
    var index by remember { mutableIntStateOf(0) }
    val state = remember(index) { WritingState() }
    var result by remember(index) { mutableStateOf<StrokeEvaluator.Result?>(null) }
    var revealAnswer by remember(index) { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }

    val current = sequence.getOrNull(index)
    if (done || current == null) {
        DictationComplete(onBack = onBack)
        return
    }

    LaunchedEffect(current.id, speakEnabled) {
        if (speakEnabled) runCatching { speaker.speak(current.ch) }
    }

    val hints = remember(result) { result?.let { StrokeEvaluator.worstHints(it.perStrokes) }.orEmpty() }
    val highlightStrokes = remember(hints) { hints.map { it.index - 1 }.toSet() }
    val reveal = if (result != null || revealAnswer) 1f else 0f

    fun finishCard() {
        val now = System.currentTimeMillis()
        val ok = result?.passed == true
        repo.appendEvent("ANSWER", dictateCardId(current), JSONObject().put("correct", ok).put("skill", "DICTATE"), now)
        if (index + 1 >= sequence.size) done = true else {
            index++
            state.clear()
            result = null
            revealAnswer = false
        }
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.dictate_title), onBack = onBack)
            Spacer(Modifier.height(WaSize.gapSm))
            Text(stringResource(R.string.dictate_sub), style = WaType.small, color = c.textSecondary)

            Spacer(Modifier.height(WaSize.gapMd))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.dictate_prompt), style = WaType.h2, color = c.textPrimary)
                }
                KawaiiButton(
                    stringResource(R.string.dictate_listen),
                    { runCatching { speaker.speak(current.ch) } },
                    variant = WaButtonVariant.Sky,
                    height = 44.dp,
                    modifier = Modifier.testTag("dictate-listen"),
                )
            }

            Spacer(Modifier.height(WaSize.gapMd))

            KanaPadFrame(Modifier.fillMaxWidth().weight(1f)) {
                KanaPad(
                    unit = current,
                    state = state,
                    modifier = Modifier.fillMaxSize(),
                    reveal = reveal,
                    highlightStrokes = highlightStrokes,
                )
            }

            Spacer(Modifier.height(WaSize.gapMd))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        pluralStringResource(R.plurals.trace_drawn, state.strokes.size, state.strokes.size),
                        style = WaType.body.copy(fontWeight = FontWeight.Bold),
                        color = if (state.strokes.isNotEmpty()) c.brandText else c.textPlaceholder,
                    )
                }
                if (result == null) {
                    KawaiiButton(
                        stringResource(R.string.dictate_reveal),
                        { revealAnswer = true },
                        variant = WaButtonVariant.Secondary,
                        height = WaSize.controlHeight,
                    )
                }
                KawaiiButton(
                    stringResource(R.string.common_done),
                    { if (state.strokes.isNotEmpty()) result = state.evaluate(current) },
                    variant = WaButtonVariant.Primary,
                    height = WaSize.controlHeight,
                    enabled = state.strokes.isNotEmpty() && result == null,
                )
            }

            val r = result
            if (r != null) {
                Spacer(Modifier.height(WaSize.gapMd))
                KawaiiCard(
                    fill = if (r.passed) c.successLight else c.errorLight,
                    padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FoxMascot(Modifier.size(44.dp), mood = if (r.passed) FoxMood.CHEER else FoxMood.THINK)
                            Spacer(Modifier.size(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    if (r.passed) stringResource(R.string.trace_result_good) else stringResource(R.string.trace_result_once_more),
                                    style = WaType.h2,
                                    color = if (r.passed) c.successText else c.errorText,
                                )
                                Text(
                                    stringResource(R.string.score_line, (r.score * 100).toInt(), strokeAdviceText(LocalContext.current.resources, r)),
                                    style = WaType.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = c.textPrimary,
                                )
                            }
                            KawaiiStars(r.stars, total = 3, size = 20)
                        }
                        if (hints.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Column(Modifier.testTag("stroke-hints")) {
                                hints.forEach { h -> Text("• " + strokeHint(h), style = WaType.small, color = c.textPrimary) }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        KawaiiButton(
                            if (index + 1 >= sequence.size) stringResource(R.string.dictate_done) else stringResource(R.string.dictate_next),
                            { finishCard() },
                            modifier = Modifier.fillMaxWidth(),
                            variant = WaButtonVariant.Primary,
                            height = WaSize.primaryHeight,
                            fillWidth = true,
                        )
                    }
                }
            }
        }
    }
}

private fun dictateCardId(unit: KanaUnit): String = "dictate:${unit.id}"

@Composable
private fun DictationComplete(onBack: () -> Unit) {
    val c = Wa.c
    KawaiiBackground {
        Column(
            Modifier.fillMaxSize().padding(WaSize.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FoxMascot(Modifier.size(96.dp), mood = FoxMood.CHEER)
            Spacer(Modifier.height(WaSize.gapLg))
            Text(stringResource(R.string.dictate_done), style = WaType.h1, color = c.textPrimary)
            Spacer(Modifier.height(WaSize.gapXl))
            KawaiiButton(
                stringResource(R.string.common_back),
                onBack,
                modifier = Modifier.fillMaxWidth().testTag("dictateFinish"),
                variant = WaButtonVariant.Primary,
                height = WaSize.primaryHeight,
                fillWidth = true,
            )
        }
    }
}
