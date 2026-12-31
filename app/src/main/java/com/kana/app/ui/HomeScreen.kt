package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Create
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 今日正确率（整数百分比）。仅用于展示，分母为 0 时返回 null，避免把「保守先验 0.85」
 * 之类的内部规划参数当成用户成绩显示出来。
 */
fun todayAccuracyPercent(reviews: Int, correct: Int): Int? =
    if (reviews <= 0) null else correct * 100 / reviews

data class HomeUi(
    val due: Int,
    val newAvailable: Int,
    val learned: Int,
    val total: Int,
    val mastered: Int,
    val streak: Int,
    val todayReviews: Int,
    val todayCorrect: Int,
    val pending: Int,
    val packId: String,
    val planNote: String,
    val minutes: Float,
    val milestone: String,
    val rank: Int,
    /** 今日正确率（整数百分比）；今天还没有作答时为 null，界面显示占位而不是编造数值 */
    val todayAccuracy: Int?,
)

/**
 * 首页（v0.4「和かわ」日系卡通风）：
 * 标题区（连续天数 + 设置）→ 富士山 & 小狐こん hero → 今日课程贴纸卡（唯一主行动）
 * → 两个数据卡 → 继续学习四入口 → 上次会话 → 页脚。
 *
 * 首屏高度预算（411×891dp，Robolectric E2E 门禁要求四个入口与「上次会话」都不滚动可见）：
 * top 8 + 标题 52 + 8 + hero 104 + 8 + 今日卡 186 + 6 + 计划说明 18 + 8 + 数据卡 92 + 10
 * + 区块标题 24 + 4 + 四行 219 + 8 + 页脚 36 + 上次会话 48 + bottom 12 ≈ 851dp < 891dp。
 */
@Composable
fun HomeScreen(
    ui: HomeUi,
    onStart: () -> Unit,
    onChart: () -> Unit,
    onStats: () -> Unit,
    onWrite: () -> Unit,
    onGames: () -> Unit,
    onTheater: () -> Unit,
    onSettings: () -> Unit,
    onWords: () -> Unit,
    onDictate: () -> Unit,
    onSentences: () -> Unit,
    onKanji: () -> Unit,
    lastSession: SessionResult? = null,
) {
    val c = Wa.c
    KawaiiBackground {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = WaSize.pagePadding)
                .padding(top = 8.dp, bottom = 12.dp),
        ) {

            // ---------- 标题区 ----------
            Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.app_name),
                        fontSize = 25.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = c.textPrimary,
                    )
                    Text(
                        stringResource(R.string.home_subtitle),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.textSecondary,
                        overflow = TextOverflow.Visible,
                    )
                }
                // 连续天数：山吹黄胶囊 + 樱花
                Row(
                    Modifier
                        .background(c.sunLight, CircleShape)
                        .border(1.5.dp, c.ink, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Canvas(Modifier.size(16.dp)) {
                        sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.sun)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.home_streak, ui.streak), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = c.sunText)
                }
                Spacer(Modifier.width(8.dp))
                KawaiiIconButton(
                    icon = Icons.Rounded.Settings,
                    contentDescription = stringResource(R.string.a11y_settings),
                    onClick = onSettings,
                    bg = c.container,
                    tint = c.textPrimary,
                    size = 48.dp,
                )
            }

            Spacer(Modifier.height(8.dp))

            // ---------- hero：春日部街景 + 呼吸中的小新 + 跑来跑去的小白 ----------
            HomeHero(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(178.dp)
                    .drawBehind {
                        val d = WaSize.shadow.toPx()
                        drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusCard.toPx()))
                    },
            )

            Spacer(Modifier.height(8.dp))

            // ---------- 今日课程（粉→黄渐变贴纸卡，唯一主行动） ----------
            KawaiiCard(
                brush = Brush.verticalGradient(listOf(c.brandLight, c.sunLight)),
                padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KawaiiTag(stringResource(R.string.home_today_tag), tone = WaTone.Brand)
                    Spacer(Modifier.weight(1f))
                    Text(stringResource(R.string.home_about_minutes, fmtMinutes(ui.minutes)), style = WaType.small, color = c.brandText, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${ui.due}", fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = c.brandText)
                    Spacer(Modifier.width(3.dp))
                    Text(stringResource(R.string.home_due_unit), style = WaType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.padding(bottom = 4.dp))
                    Spacer(Modifier.width(14.dp))
                    Text("${ui.newAvailable}", fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold, color = c.brandText)
                    Spacer(Modifier.width(3.dp))
                    Text(stringResource(R.string.home_new_unit), style = WaType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary, modifier = Modifier.padding(bottom = 4.dp))
                }
                Spacer(Modifier.height(6.dp))
                KawaiiProgress(
                    progress = ui.learned.toFloat() / ui.total.coerceAtLeast(1),
                    height = 12.dp,
                    track = c.container,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.home_learned_progress, ui.learned, ui.total, fmtMinutes(ui.minutes)),
                    style = WaType.small,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                KawaiiButton(
                    stringResource(R.string.home_start),
                    onStart,
                    modifier = Modifier.fillMaxWidth(),
                    variant = WaButtonVariant.Primary,
                    height = 52.dp,
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(ui.planNote, style = WaType.small, color = c.textSecondary)

            Spacer(Modifier.height(8.dp))

            // ---------- 数据卡 ----------
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeStatCard(
                    Modifier.weight(1f),
                    label = stringResource(R.string.label_today_accuracy),
                    value = if (ui.todayAccuracy == null) "—" else "${ui.todayAccuracy}%",
                    hint = if (ui.todayReviews == 0) stringResource(R.string.home_acc_none) else pluralStringResource(R.plurals.home_acc_questions, ui.todayReviews, ui.todayReviews),
                    tone = WaTone.Success,
                )
                HomeStatCard(
                    Modifier.weight(1f),
                    label = stringResource(R.string.home_mastered),
                    value = "${ui.mastered}",
                    hint = stringResource(R.string.label_hint_stable),
                    tone = WaTone.Brand,
                )
            }

            Spacer(Modifier.height(10.dp))
            KawaiiSectionTitle(stringResource(R.string.home_section_continue), subtitle = ui.milestone)
            Spacer(Modifier.height(4.dp))

            KawaiiCard(padding = PaddingValues(0.dp)) {
                KawaiiCell(stringResource(R.string.entry_chart_title), subtitle = stringResource(R.string.entry_chart_sub), icon = Icons.Rounded.GridView, tone = WaTone.Sky, onClick = onChart)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_stats_title), subtitle = stringResource(R.string.entry_stats_sub), icon = Icons.Rounded.BarChart, tone = WaTone.Success, onClick = onStats)
                KawaiiDivider()
                // v0.3 缺陷修复：书写练习必须进入书写界面（此前误接 onChart，点进去只是五十音图）
                KawaiiCell(stringResource(R.string.entry_write_title), subtitle = stringResource(R.string.entry_write_sub), icon = Icons.Rounded.Edit, tone = WaTone.Brand, onClick = onWrite)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_games_title), subtitle = stringResource(R.string.entry_games_sub), icon = Icons.Rounded.SportsEsports, tone = WaTone.Sky, onClick = onGames)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_theater_title), subtitle = stringResource(R.string.entry_theater_sub), icon = Icons.Rounded.AutoAwesome, tone = WaTone.Brand, onClick = onTheater)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_words_title), subtitle = stringResource(R.string.entry_words_sub), icon = Icons.Rounded.MenuBook, tone = WaTone.Success, modifier = Modifier.testTag("entry_words"), onClick = onWords)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_dictate_title), subtitle = stringResource(R.string.entry_dictate_sub), icon = Icons.Rounded.Create, tone = WaTone.Sky, modifier = Modifier.testTag("entry_dictate"), onClick = onDictate)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_sentence_title), subtitle = stringResource(R.string.entry_sentence_sub), icon = Icons.Rounded.MenuBook, tone = WaTone.Brand, modifier = Modifier.testTag("entry_sentence"), onClick = onSentences)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_kanji_title), subtitle = stringResource(R.string.entry_kanji_sub), icon = Icons.Rounded.GridView, tone = WaTone.Success, modifier = Modifier.testTag("entry_kanji"), onClick = onKanji)
                KawaiiDivider()
                KawaiiCell(stringResource(R.string.entry_settings_title), subtitle = stringResource(R.string.entry_settings_sub), icon = Icons.Rounded.Settings, tone = WaTone.Sun, modifier = Modifier.testTag("homeSettingsEntry"), onClick = onSettings)
            }

            // ---------- 春日部的小伙伴（v2.0：蜡笔小新全员在场，不只是两个点缀） ----------
            Spacer(Modifier.height(10.dp))
            KawaiiSectionTitle(stringResource(R.string.home_cast_title), subtitle = stringResource(R.string.home_cast_sub))
            Spacer(Modifier.height(4.dp))
            KawaiiCard(padding = PaddingValues(vertical = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    CAST_STRIP.forEach { (actor, nameRes) ->
                        Column(
                            Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            KanaActor(actor, Act.IDLE, Modifier.size(37.dp, 46.dp))
                            Text(stringResource(nameRes), fontSize = 8.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = c.textSecondary, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(c.success, CircleShape))
                Spacer(Modifier.width(6.dp))
                Text(pluralStringResource(R.plurals.home_offline, ui.pending, ui.pending), style = WaType.small, color = c.textSecondary)
            }
            Spacer(Modifier.height(2.dp))
            Text(ui.packId, style = WaType.small, color = c.textPlaceholder)

            // ---------- 上次会话（最近一次练习的回显） ----------
            lastSession?.let { r ->
                Spacer(Modifier.height(8.dp))
                KawaiiCard(padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Canvas(Modifier.size(18.dp)) {
                            sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.brand)
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.home_last_session), style = WaType.small.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        Text(pluralStringResource(R.plurals.home_last_session_stat, r.stars, r.correct, r.total, r.stars), style = WaType.small, color = c.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeStatCard(modifier: Modifier, label: String, value: String, hint: String, tone: WaTone) {
    val c = Wa.c
    KawaiiCard(modifier = modifier, padding = PaddingValues(10.dp)) {
        Text(label, style = WaType.small, color = c.textSecondary)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        KawaiiTag(hint, tone = tone)
    }
}

@Composable
private fun fmtMinutes(m: Float): String {
    val v = if (m < 10f) String.format(java.util.Locale.US, "%.1f", m) else m.toInt().toString()
    return stringResource(R.string.home_minutes_value, v)
}
/** 首页「春日部的小伙伴」横条：除小新外的全员（小新在 hero 主视觉里） */
private val CAST_STRIP: List<Pair<Actor, Int>> = listOf(
    Actor.SHIRO to R.string.cast_shiro,
    Actor.KAZAMA to R.string.cast_kazama,
    Actor.NENE to R.string.cast_nene,
    Actor.MASAO to R.string.cast_masao,
    Actor.BO to R.string.cast_bo,
    Actor.HIMAWARI to R.string.cast_himawari,
    Actor.MISAE to R.string.cast_misae,
    Actor.HIROSHI to R.string.cast_hiroshi,
    Actor.YOSHINAGA to R.string.cast_yoshinaga,
)
