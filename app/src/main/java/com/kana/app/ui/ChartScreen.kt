package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.kana.app.core.CardState
import com.kana.app.core.Confusables
import com.kana.app.core.Fsrs
import com.kana.app.core.KanaUnit
import com.kana.app.core.LearnPolicy
import com.kana.app.core.Skill
import com.kana.app.core.Vocab
import com.kana.app.core.cardIdOf
import com.kana.app.data.Speaker

/** 五十音图每行的粉彩色（循环使用）：晴空、樱花、山吹、抹茶 */
private val ROW_TONES = listOf(WaTone.Sky, WaTone.Brand, WaTone.Sun, WaTone.Success)

/**
 * 五十音图（v0.4「和かわ」）：NavBar + 胶囊分段切换 + 按行着色的贴纸方块 + 卡通详情弹窗。
 * 掌握度用「颜色 + 樱花徽章 + 精熟计数」多通道表达，不依赖单一色彩。
 *
 * v0.4 新增：详情弹窗的「写一写」按钮 → 直接进入书写道场并选中该字（修复「从五十音图进不去书写」）；
 * 弹窗展示字源记忆提示（あ 来自「安」）。
 */
@Composable
fun ChartScreen(
    units: List<KanaUnit>,
    states: Map<String, CardState>,
    speaker: Speaker,
    onWrite: (KanaUnit) -> Unit = {},
    onBack: () -> Unit,
) {
    val c = Wa.c
    var script by remember { mutableStateOf("hiragana") }
    var selected by remember { mutableStateOf<KanaUnit?>(null) }
    var compareOpen by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    val compareGroups = remember(script) { Confusables.forScript(script) }

    val list = remember(units, script) { units.filter { it.script == script } }
    val mastered = remember(list, states) {
        list.count { u -> Fsrs.mastered(states[cardIdOf(u.id, Skill.RECOG)], now, LearnPolicy.MASTERY_DAYS) }
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.entry_chart_title), onBack = onBack, trailing = {
                KawaiiTag(pluralStringResource(R.plurals.chart_mastered, mastered, mastered, list.size), tone = WaTone.Success)
            })

            // 小新陪读条：把五十音图这件事变成"小新带你认字"
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                FoxMascot(Modifier.size(34.dp), mood = FoxMood.WAVE)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.chart_hint),
                    style = WaType.small,
                    color = Wa.c.textSecondary,
                )
            }

            Spacer(Modifier.height(4.dp))

            // 胶囊分段：选中段为品牌粉实心 + 白字
            val segShape = RoundedCornerShape(22.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val d = 3.dp.toPx()
                        drawRoundRect(c.shadow, Offset(0f, d), size, CornerRadius(22.dp.toPx()))
                    }
                    .background(c.container, segShape)
                    .border(WaSize.stroke, c.ink, segShape)
                    .padding(4.dp),
            ) {
                SegItem(stringResource(R.string.chart_hiragana), "ひらがな", script == "hiragana", Modifier.weight(1f)) { script = "hiragana" }
                SegItem(stringResource(R.string.chart_katakana), "カタカナ", script == "katakana", Modifier.weight(1f)) { script = "katakana" }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // v3.2.0 形近字对比卡入口：复用 content.json 的 confusables 选题，并排看清「差在哪一笔」。
                // 放在滚动区内，保证小屏 / 大字号下也一定能滑到（真机 device_13 曾因它在滚动区外而失败）。
                KawaiiCard(
                    modifier = Modifier.testTag("confusableEntry"),
                    padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    onClick = { compareOpen = true },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.chart_confusable_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                compareGroups.take(3).joinToString(" · ") { it.chars.joinToString(" ") } +
                                    " " + stringResource(R.string.chart_confusable_preview),
                                style = WaType.small,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        KawaiiTag(pluralStringResource(R.plurals.chart_confusable_groups, compareGroups.size, compareGroups.size), tone = WaTone.Sun)
                    }
                }

                list.groupBy { it.row }.toList().forEachIndexed { rowIdx, (row, rowUnits) ->
                    val tone = ROW_TONES[rowIdx % ROW_TONES.size]
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(toneFg(tone), CircleShape))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                rowLabel(row),
                                style = WaType.small.copy(fontWeight = FontWeight.ExtraBold),
                                color = c.textSecondary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f).height(1.5.dp).background(c.border))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowUnits.forEach { u ->
                                KanaTile(u, states, now, tone, Modifier.weight(1f)) { selected = u }
                            }
                            repeat((5 - rowUnits.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    selected?.let { u ->
        KanaDetailDialog(
            u = u,
            states = states,
            now = now,
            speaker = speaker,
            onWrite = {
                selected = null
                onWrite(u)
            },
            onDismiss = { selected = null },
        )
    }

    if (compareOpen) {
        ConfusableCompareDialog(
            script = script,
            units = units,
            speaker = speaker,
            onDismiss = { compareOpen = false },
        )
    }
}

/**
 * 易混假名对比卡（v3.2.0）：按当前平/片假名分段列出所有对比组。
 * 每组并排 2~3 个大字（点一下听发音，触达高度 64dp）+ 一句区分要点。
 */
@Composable
private fun ConfusableCompareDialog(
    script: String,
    units: List<KanaUnit>,
    speaker: Speaker,
    onDismiss: () -> Unit,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(WaSize.radiusSheet)
    val groups = remember(script) { Confusables.forScript(script) }
    val byChar = remember(units) { units.associateBy { it.ch } }
    LocalizedDialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .drawBehind {
                    val d = 4.dp.toPx()
                    drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                }
                .background(c.container, shape)
                .border(WaSize.stroke, c.ink, shape)
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.chart_confusable_title), style = WaType.h2, color = c.textPrimary)
                    Text(
                        stringResource(
                            R.string.chart_confusable_sub,
                            stringResource(if (script == "katakana") R.string.chart_katakana else R.string.chart_hiragana),
                        ),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                }
                KawaiiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.chart_close_confusable),
                    onClick = onDismiss,
                    bg = c.containerAlt,
                    tint = c.textPrimary,
                    size = 48.dp,
                    borderColor = c.border,
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                groups.forEach { g ->
                    KawaiiCard(
                        modifier = Modifier.testTag("confusable_${g.id}"),
                        fill = c.containerAlt,
                        padding = PaddingValues(12.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            g.chars.forEach { ch ->
                                val unit = byChar[ch]
                                Column(Modifier.weight(1f)) {
                                    val tileShape = RoundedCornerShape(16.dp)
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(64.dp)
                                            .background(c.container, tileShape)
                                            .border(WaSize.stroke, c.ink, tileShape)
                                            .clickable(enabled = unit != null) {
                                                unit?.let { speaker.speak(it.ch) }
                                            }
                                            .testTag("compare_$ch"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            ch,
                                            fontSize = 36.sp,
                                            lineHeight = 42.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = c.textPrimary,
                                        )
                                    }
                                    Text(
                                        unit?.romaji ?: "",
                                        style = WaType.small.copy(fontWeight = FontWeight.Bold),
                                        color = c.textSecondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            confusableHint(g),
                            style = WaType.small.copy(fontWeight = FontWeight.Bold),
                            color = c.textPrimary,
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}

@Composable
private fun SegItem(label: String, kana: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Wa.c
    Box(
        modifier
            .height(48.dp)
            .background(if (active) c.brand else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                style = WaType.body.copy(fontWeight = FontWeight.ExtraBold),
                color = if (active) c.onBrand else c.textPrimary,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                kana,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (active) c.onBrand else c.textPlaceholder,
            )
        }
    }
}

@Composable
private fun KanaTile(
    u: KanaUnit,
    states: Map<String, CardState>,
    now: Long,
    tone: WaTone,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = Wa.c
    val st = states[cardIdOf(u.id, Skill.RECOG)]
    val isMastered = Fsrs.mastered(st, now, LearnPolicy.MASTERY_DAYS)
    val learned = st != null && st.reps > 0
    val fill = when {
        isMastered -> c.successLight
        learned -> toneBg(tone)
        else -> c.container
    }
    val fg = when {
        isMastered -> c.successText
        learned -> toneFg(tone)
        else -> c.textPrimary
    }
    val edge = if (isMastered) c.success else c.ink
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .height(70.dp)
            .drawBehind {
                val d = 2.dp.toPx()
                drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(18.dp.toPx()))
            }
            .background(fill, shape)
            .border(2.dp, edge, shape)
            .clickable(onClick = onClick)
            .padding(4.dp),
    ) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(u.ch, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = fg)
            Text(u.romaji, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, color = c.textSecondary)
        }
        if (isMastered) {
            Canvas(Modifier.align(Alignment.TopEnd).size(14.dp)) {
                sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.success)
            }
        }
    }
}

@Composable
private fun KanaDetailDialog(
    u: KanaUnit,
    states: Map<String, CardState>,
    now: Long,
    speaker: Speaker,
    onWrite: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(WaSize.radiusSheet)
    val en = !isChineseUi()
    val origin = remember(u.id, en) { originOf(u, en) }
    val group = remember(u.ch) { Confusables.of(u.ch) }
    LocalizedDialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .drawBehind {
                    val d = 4.dp.toPx()
                    drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                }
                .background(c.container, shape)
                .border(WaSize.stroke, c.ink, shape)
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                KawaiiTag(
                    rowLabel(u.row) + " · " + u.group,
                    tone = WaTone.Sky,
                )
                Spacer(Modifier.weight(1f))
                KawaiiIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.common_close),
                    onClick = onDismiss,
                    bg = c.containerAlt,
                    tint = c.textPrimary,
                    size = 48.dp,
                    borderColor = c.border,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(u.ch, fontSize = 64.sp, lineHeight = 72.sp, fontWeight = FontWeight.ExtraBold, color = c.textPrimary)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(u.romaji, style = WaType.h2, color = c.brandText)
                Spacer(Modifier.width(8.dp))
                Text(pluralStringResource(R.plurals.chart_strokes_count, u.strokes.size, u.strokes.size), style = WaType.small, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
            }
            if (origin != null) {
                Text(
                    origin.hint,
                    style = WaType.small,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            val padShape = RoundedCornerShape(20.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .background(c.containerAlt, padShape)
                    .border(WaSize.stroke, c.ink, padShape)
                    .padding(8.dp),
            ) {
                KanaTrace(
                    u.strokes,
                    Modifier.fillMaxSize(),
                    color = c.brand.copy(alpha = if (c.isDark) 0.7f else 0.55f),
                    strokeWidth = 8.dp,
                    showStartDots = true,
                    dotColor = c.sky,
                )
            }
            Spacer(Modifier.height(8.dp))
            val hit = remember(u.id) { Vocab.forUnit(u) }
            hit.first?.let { w ->
                VocabStrip(
                    word = w,
                    target = u.ch,
                    label = vocabLabel(hit.kind),
                    onSpeak = { speaker.speakWord(w.id) },
                )
                Spacer(Modifier.height(6.dp))
            }
            if (group != null) {
                Text(
                    stringResource(R.string.chart_confusable_inline, group.chars.filter { it != u.ch }.joinToString(" / "), confusableHint(group)),
                    style = WaType.small.copy(fontWeight = FontWeight.Bold),
                    color = c.sunText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("detailConfusableHint"),
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                statusLine(states[cardIdOf(u.id, Skill.RECOG)], states[cardIdOf(u.id, Skill.WRITE)], now),
                style = WaType.small,
                color = c.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KawaiiButton(
                    stringResource(R.string.chart_listen),
                    { speaker.speak(u.ch) },
                    modifier = Modifier.weight(1f),
                    variant = WaButtonVariant.Sky,
                    height = WaSize.primaryHeight,
                    enabled = speaker.available,
                )
                KawaiiButton(
                    stringResource(R.string.chart_write),
                    onWrite,
                    modifier = Modifier.weight(1f),
                    variant = WaButtonVariant.Primary,
                    height = WaSize.primaryHeight,
                )
            }
        }
    }
}

@Composable
private fun statusLine(recog: CardState?, write: CardState?, now: Long): String {
    val r = when {
        recog == null -> stringResource(R.string.chart_legend_rec_new)
        Fsrs.mastered(recog, now, LearnPolicy.MASTERY_DAYS) -> stringResource(R.string.chart_legend_rec_mastered)
        else -> stringResource(R.string.chart_legend_rec_due)
    }
    val w = when {
        write == null -> stringResource(R.string.chart_legend_write_new)
        Fsrs.mastered(write, now, LearnPolicy.MASTERY_DAYS) -> stringResource(R.string.chart_legend_write_mastered)
        else -> stringResource(R.string.chart_legend_write_due)
    }
    return "$r · $w"
}