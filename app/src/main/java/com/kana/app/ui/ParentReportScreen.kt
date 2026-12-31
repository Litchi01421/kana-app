package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.Card
import com.kana.app.core.CardState
import com.kana.app.core.ChannelMastery
import com.kana.app.core.KanaUnit
import com.kana.app.core.Skill
import com.kana.app.core.SessionPlanner
import com.kana.app.core.Anime2
import com.kana.app.core.Theater
import com.kana.app.data.Repo

/**
 * 家长报告（v0.8.0 商业化）：
 * 需先通过家长验证，再查看孩子的每周学习概览、正确率、番剧进度与给家长的学习建议。
 * 所有数字都来自本机数据库的真实记录，不编造。
 */
@Composable
fun ParentReportScreen(
    units: List<KanaUnit>,
    states: Map<String, CardState>,
    repo: Repo,
    wrongDrill: List<Card> = emptyList(),
    onStartDrill: () -> Unit = {},
    onStartWeakDrill: (List<Card>) -> Unit = {},
    onBack: () -> Unit,
) {
    var passed by remember { mutableStateOf(false) }
    val c = Wa.c
    if (!passed) {
        KawaiiBackground {
            Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
                KawaiiNavBar(stringResource(R.string.settings_report_title), onBack = onBack, trailing = { KawaiiTag(stringResource(R.string.gate_title), tone = WaTone.Neutral) })
                Spacer(Modifier.height(8.dp))
                KawaiiCard(padding = PaddingValues(16.dp)) {
                    ParentGatePanel(
                        qa = ParentGate.question(units.size),
                        onVerified = { passed = true },
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.report_gate_hint),
                    style = WaType.small,
                    color = c.textSecondary,
                )
            }
        }
        return
    }

    val now = System.currentTimeMillis()
    val snapshot = SessionPlanner.snapshot(units, states, now)
    val last7 = repo.last7Days()
    val weekTotal = last7.sumOf { it.second }
    val today = repo.todayStats()
    val todayAcc = if (today.first > 0) today.second * 100 / today.first else null
    val streak = repo.streakDays()
    // v1.0：小剧场进度统一读 Anime2 + theater_done，不再有会员/试看概念
    val theaterDone = repo.getSetting("theater_done", "").split(",").filter { it.isNotBlank() }.toSet()
    val seen = Anime2.episodes.count { it.id in theaterDone }
    val maxDay = last7.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    // v3.5.0 三通道掌握度：认读 / 听辨 / 书写分开统计（纯读 review_log + card_state，无新表）
    val channelReport = remember(units, states, repo) {
        ChannelMastery.report(units, states, repo.reviewsSince(0), now)
    }

    val tips = buildList {
        if (streak >= 3) add(pluralStringResource(R.plurals.report_tip_streak_ok, streak, streak))
        else add(stringResource(R.string.report_tip_streak_low, streak))
        if (today.first == 0) add(stringResource(R.string.report_tip_today_none))
        if (todayAcc != null && todayAcc < 60) add(stringResource(R.string.report_tip_low_acc, todayAcc))
        if (seen >= Anime2.episodes.size) add(pluralStringResource(R.plurals.report_tip_all_watched, Anime2.episodes.size, Anime2.episodes.size))
        else add(pluralStringResource(R.plurals.report_tip_watch, Anime2.episodes.size, seen, Anime2.episodes.size))
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.settings_report_title), onBack = onBack, trailing = { KawaiiTag(stringResource(R.string.report_tag_local), tone = WaTone.Success) })
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("parentReport")) {

                // 总览
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.report_overview), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReportStat(stringResource(R.string.report_stat_learned), "${snapshot.learned}/${snapshot.total}", stringResource(R.string.home_streak, streak), Modifier.weight(1f))
                        ReportStat(stringResource(R.string.report_stat_mastered), "${snapshot.mastered}", stringResource(R.string.label_hint_stable), Modifier.weight(1f))
                        ReportStat(stringResource(R.string.label_today_accuracy), todayAcc?.let { "$it%" } ?: "—", pluralStringResource(R.plurals.report_hint_today_q, today.first, today.first), Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 错题小复习（v3.5.0）：隔天错题 + lapses≥3 的顽固错题 → 非 FSRS 专项会话（不改卡片进度与今日正确率）
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.report_drill_title), style = WaType.title, color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        KawaiiTag(
                            if (wrongDrill.isEmpty()) stringResource(R.string.report_drill_tag_none)
                            else stringResource(R.string.report_drill_tag_ready),
                            tone = if (wrongDrill.isEmpty()) WaTone.Neutral else WaTone.Sun,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (wrongDrill.isEmpty()) stringResource(R.string.report_drill_none)
                        else pluralStringResource(R.plurals.report_drill_count, wrongDrill.size, wrongDrill.size),
                        style = WaType.caption,
                        color = c.textPrimary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.report_drill_note), style = WaType.small, color = c.textSecondary)
                    if (wrongDrill.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        KawaiiButton(
                            text = stringResource(R.string.report_drill_start),
                            onClick = onStartDrill,
                            modifier = Modifier.fillMaxWidth().testTag("wrongDrillBtn"),
                            variant = WaButtonVariant.Primary,
                            height = 48.dp,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 三通道掌握（v3.5.0）：认读 / 听辨 / 书写 分开统计 + 每行最弱通道
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.report_channels_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.report_channels_hint), style = WaType.small, color = c.textSecondary)
                    Spacer(Modifier.height(8.dp))
                    channelReport.summaries.forEach { s ->
                        val channelCd = if (s.attempts == 0) {
                            "${channelName(s.skill)} · ${stringResource(R.string.report_channel_empty)}"
                        } else {
                            "${channelName(s.skill)} · ${stringResource(R.string.report_channel_accuracy, s.accuracyPercent ?: 0)} · " +
                                pluralStringResource(R.plurals.report_channel_attempts, s.attempts, s.attempts)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .semantics { contentDescription = channelCd },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KawaiiTag(
                                channelName(s.skill),
                                tone = when (s.skill) {
                                    Skill.RECOG -> WaTone.Brand
                                    Skill.AUDIO -> WaTone.Sky
                                    else -> WaTone.Sun
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            if (s.attempts == 0) {
                                Text(stringResource(R.string.report_channel_empty), style = WaType.small, color = c.textSecondary)
                            } else {
                                Text(
                                    stringResource(R.string.report_channel_accuracy, s.accuracyPercent ?: 0) + " · " +
                                        pluralStringResource(R.plurals.report_channel_attempts, s.attempts, s.attempts) + " · " +
                                        stringResource(R.string.report_channel_mastered, s.mastered),
                                    style = WaType.small,
                                    color = c.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.report_rows_weak_title),
                        style = WaType.small.copy(fontWeight = FontWeight.ExtraBold),
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (channelReport.rowWeak.isEmpty()) {
                        Text(stringResource(R.string.report_row_weak_none), style = WaType.small, color = c.textSecondary)
                    } else {
                        channelReport.rowWeak.forEach { w ->
                            Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    rowLabel(w.row),
                                    style = WaType.small.copy(fontWeight = FontWeight.ExtraBold),
                                    color = c.textSecondary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    stringResource(R.string.report_row_weak_line, channelName(w.skill ?: Skill.RECOG), w.accuracyPercent ?: 0),
                                    style = WaType.small,
                                    color = c.textPrimary,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 最弱 5 个假名 + 一键专项练习（v3.5.0，非 FSRS 专项会话）
                KawaiiCard(fill = c.sunLight, padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.report_weak_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    if (channelReport.weakest.isEmpty()) {
                        Text(stringResource(R.string.report_weak_empty), style = WaType.caption, color = c.textSecondary)
                    } else {
                        channelReport.weakest.forEach { w ->
                            val weakCd = "${w.ch} ${channelName(w.skill)} ${w.accuracyPercent}% · " +
                                pluralStringResource(R.plurals.report_channel_attempts, w.attempts, w.attempts)
                            Row(
                                Modifier
                                    .padding(vertical = 3.dp)
                                    .semantics { contentDescription = weakCd },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(w.ch, fontSize = 20.sp, fontWeight = FontWeight.Black, color = c.textPrimary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        stringResource(R.string.report_weak_item, channelName(w.skill), w.accuracyPercent),
                                        style = WaType.caption.copy(fontWeight = FontWeight.Bold),
                                        color = c.textPrimary,
                                    )
                                    Text(
                                        pluralStringResource(R.plurals.report_channel_attempts, w.attempts, w.attempts),
                                        style = WaType.small,
                                        color = c.textSecondary,
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        KawaiiButton(
                            text = stringResource(R.string.report_weak_start),
                            onClick = { onStartWeakDrill(ChannelMastery.drillCards(channelReport.weakest)) },
                            modifier = Modifier.fillMaxWidth().testTag("weakDrillBtn"),
                            variant = WaButtonVariant.Primary,
                            height = 48.dp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.report_weak_note), style = WaType.small, color = c.textSecondary)
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 近 7 天
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.report_week), style = WaType.title, color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        Text(pluralStringResource(R.plurals.report_week_total, weekTotal, weekTotal), style = WaType.small, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().height(110.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        last7.forEach { (day, n) ->
                            Column(
                                Modifier.weight(1f).fillMaxHeight(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                Text("$n", style = WaType.small, color = c.textSecondary)
                                Spacer(Modifier.height(2.dp))
                                val frac = (n.toFloat() / maxDay).coerceIn(0.06f, 1f)
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(frac * 0.72f)
                                        .background(if (n > 0) c.brand else c.containerAlt, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(day.takeLast(2), style = WaType.small, color = c.textSecondary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                // 番剧进度
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(if (isChineseUi()) stringResource(R.string.report_series_progress, Anime2.SERIES_CN) else stringResource(R.string.report_series_progress_en), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.report_watched, seen, Anime2.episodes.size), style = WaType.caption, color = c.textPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    KawaiiProgress(progress = seen.toFloat() / Anime2.episodes.size.coerceAtLeast(1), height = 12.dp, track = c.containerAlt)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        pluralStringResource(R.plurals.report_all_free, Anime2.episodes.size, Anime2.episodes.size),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                }
                Spacer(Modifier.height(10.dp))

                // 给家长的建议
                KawaiiCard(fill = c.skyLight, padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.report_advice_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    tips.forEach { t ->
                        Row(Modifier.padding(vertical = 3.dp)) {
                            Text("·", style = WaType.body, color = c.skyText, fontWeight = FontWeight.Black)
                            Spacer(Modifier.width(6.dp))
                            Text(t, style = WaType.caption, color = c.textPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

                Text(
                    stringResource(R.string.report_data_note),
                    style = WaType.small,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ReportStat(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    val c = Wa.c
    Column(
        modifier
            .background(c.containerAlt, RoundedCornerShape(14.dp))
            .border(1.5.dp, c.ink, RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = WaType.small, color = c.textSecondary)
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Black, color = c.textPrimary, maxLines = 1)
        Text(hint, style = WaType.small, color = c.textSecondary, maxLines = 1)
    }
}