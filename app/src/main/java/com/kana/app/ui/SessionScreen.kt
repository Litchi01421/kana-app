package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.Card
import com.kana.app.core.CardState
import com.kana.app.core.DrillFeedback
import com.kana.app.core.Fsrs
import com.kana.app.core.KanaUnit
import com.kana.app.core.LearningScience
import com.kana.app.core.Rating
import com.kana.app.core.SessionBuilder
import com.kana.app.core.Skill
import com.kana.app.core.StrokeEvaluator
import com.kana.app.core.Vocab
import com.kana.app.core.VocabWord
import com.kana.app.data.Repo
import com.kana.app.data.Sfx
import com.kana.app.data.Speaker
import org.json.JSONObject
import kotlin.math.cos
import kotlin.math.sin

data class SessionResult(val correct: Int, val total: Int, val seconds: Long, val stars: Int = 0)

/**
 * 会话页（v0.4「和かわ」）：NavBar（退出 + 计数）+ 樱花进度 + 题目卡 + 底部反馈气泡。
 *
 * 业务逻辑（FSRS 落库、DTW 评分、事件上报）与 v0.3 完全一致，只重画视觉与激励层：
 * 小狐こん陪练、答对樱花雨（有限时长动画，不用无限循环，避免 UI 测试 waitForIdle 卡死）、
 * 字源提示（新字认读前 / 复习答完后 / 书写页常驻）、连对计数、樱花星级。
 */
@Composable
fun SessionScreen(
    cards: List<Card>,
    units: Map<String, KanaUnit>,
    allUnits: List<KanaUnit>,
    repo: Repo,
    speaker: Speaker,
    speakEnabled: Boolean,
    /**
     * v3.5.0 专项会话（错题小复习 / 家长报告弱项专项）传 false：不写 card_state、不写 review_log
     * （不改变卡片调度、今日正确率、连续天数与自适应新卡量），只在 events 追加带 drill=true 的 ANSWER 事件。
     */
    persistFsrs: Boolean = true,
    onExit: () -> Unit,
    onDone: (SessionResult) -> Unit,
) {
    val res = LocalContext.current.resources
    var index by remember { mutableIntStateOf(0) }
    var correctCount by remember { mutableIntStateOf(0) }
    var starTotal by remember { mutableIntStateOf(0) }
    var lastStars by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var answered by remember { mutableStateOf<Boolean?>(null) }
    var lastMessage by remember { mutableStateOf("") }
    var lastAdvice by remember { mutableStateOf("") }
    var lastShape by remember { mutableFloatStateOf(0f) }
    var lastDir by remember { mutableFloatStateOf(0f) }
    var lastLen by remember { mutableFloatStateOf(0f) }
    var lastStart by remember { mutableFloatStateOf(0f) }
    var lastHints by remember { mutableStateOf<List<StrokeEvaluator.StrokeHint>>(emptyList()) }
    var done by remember { mutableStateOf(false) }
    var burstKey by remember { mutableIntStateOf(0) }
    val startedAt = remember { System.currentTimeMillis() }
    val pendingStates = remember { HashMap<String, CardState>() }
    val learnedCount = remember { repo.states().size }
    val retention = remember { LearningScience.retentionFor(learnedCount, 0) }

    fun persist(card: Card, unit: KanaUnit, ok: Boolean, rating: Rating, extra: JSONObject?) {
        val now = System.currentTimeMillis()
        Sfx.play(if (ok) "correct" else "wrong")
        if (!persistFsrs) {
            // v4.4.0 专项会话：答错只更新 card_state（弱项更早回来），不写 review_log；
            // 答对 / 同日重复 / 已精熟由纯函数判定为不作变更。events 仍留 drill=true 的 ANSWER 痕迹。
            val prev = pendingStates[card.cardId] ?: repo.states()[card.cardId]
            DrillFeedback.apply(prev, card.cardId, rating, now)?.let { next ->
                repo.upsert(next)
                pendingStates[card.cardId] = next
            }
            repo.appendEvent(
                "ANSWER",
                card.cardId,
                JSONObject().put("correct", ok).put("skill", card.skill.name).put("drill", true),
                now,
            )
            return
        }
        val prev = pendingStates[card.cardId] ?: repo.states()[card.cardId]
        val sched = if (prev == null) Fsrs.firstReview(rating, now, card.cardId, retention)
        else Fsrs.review(prev, rating, now, retention)
        val next = CardState(
            cardId = card.cardId,
            d = sched.d,
            s = sched.s,
            dueAt = sched.dueAt,
            reps = (prev?.reps ?: 0) + 1,
            lapses = (prev?.lapses ?: 0) + if (ok) 0 else 1,
            lastRating = rating.v,
            lastReviewedAt = now,
        )
        repo.upsert(next)
        pendingStates[card.cardId] = next
        repo.logReview(card.cardId, card.skill.name, ok, rating.v, now)
        repo.appendEvent("ANSWER", card.cardId, JSONObject().put("correct", ok).put("skill", card.skill.name), now)
        repo.appendEvent(
            "VERDICT",
            card.cardId,
            JSONObject()
                .put("rating", rating.v)
                .put("new_d", sched.d)
                .put("new_s", sched.s)
                .put("next_due", sched.dueAt)
                .put("retention_target", retention)
                .put("extra", extra),
            now,
        )
    }

    if (done) {
        val seconds = (System.currentTimeMillis() - startedAt) / 1000
        SessionSummaryScreen(correctCount, cards.size, seconds, starTotal) {
            onDone(SessionResult(correctCount, cards.size, seconds, starTotal))
        }
        return
    }

    val card = cards.getOrNull(index)
    val unit = card?.let { units[it.unitId] }
    if (card == null || unit == null) {
        val seconds = (System.currentTimeMillis() - startedAt) / 1000
        SessionSummaryScreen(correctCount, index, seconds, starTotal) {
            onDone(SessionResult(correctCount, index, seconds, starTotal))
        }
        return
    }

    // 「自动发音」的真实语义：每张新卡片出现时自动读一遍（v0.6 修复——
    // v0.5 的开关只控制卡片角落那个 🔊 按钮显不显示，一次都没自动播过，用户自然觉得「开关完全无效」）
    LaunchedEffect(card.cardId) {
        if (speakEnabled) speaker.speak(unit.ch)
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize()) {
            KawaiiNavBar(stringResource(R.string.session_title), onBack = onExit, trailing = {
                Box(
                    Modifier
                        .background(Wa.c.sunLight, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        "${index + 1}/${cards.size}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Wa.c.sunText,
                    )
                }
            })
            KawaiiProgress(
                progress = (index + if (answered == true) 1 else 0).toFloat() / cards.size.coerceAtLeast(1),
                modifier = Modifier.padding(horizontal = WaSize.pagePadding),
                height = 12.dp,
            )

            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = WaSize.pagePadding)) {
                when (card.skill) {
                    Skill.WRITE -> WriteCard(
                        unit = unit,
                        answered = answered,
                        highlightStrokes = lastHints.map { it.index - 1 }.toSet(),
                        onScored = { result ->
                            val ok = result.passed
                            if (ok) correctCount++
                            lastStars = result.stars
                            starTotal += result.stars
                            lastAdvice = strokeAdviceText(res, result)
                            lastShape = result.shape
                            lastDir = result.direction
                            lastLen = result.length
                            lastStart = result.start
                            lastHints = StrokeEvaluator.worstHints(result.perStrokes)
                            lastMessage = res.getString(R.string.score_line, (result.score * 100).toInt(), strokeAdviceText(res, result))
                            persist(
                                card, unit, ok,
                                if (ok) Rating.GOOD else Rating.AGAIN,
                                JSONObject()
                                    .put("score", result.score.toDouble())
                                    .put("shape", result.shape.toDouble())
                                    .put("direction", result.direction.toDouble())
                                    .put("length", result.length.toDouble())
                                    .put("start", result.start.toDouble())
                                    .put("mode", "dtw_v2")
                                    .put("strokes_user", result.strokeCount)
                                    .put("strokes_guide", result.guideCount),
                            )
                            answered = ok
                            if (ok) {
                                combo++
                                burstKey++
                            } else {
                                combo = 0
                            }
                        },
                    )
                    Skill.AUDIO -> AudioCard(
                        unit = unit,
                        answered = answered,
                        allUnits = allUnits,
                        speaker = speaker,
                        isNew = card.isNew,
                        combo = combo,
                        speakEnabled = speakEnabled,
                        onAnswer = { picked ->
                            val ok = picked.id == unit.id
                            lastStars = if (ok) 3 else 1
                            starTotal += lastStars
                            if (ok) correctCount++
                            lastAdvice = if (ok) res.getString(R.string.session_advice_ok) else res.getString(R.string.session_advice_remember, unit.ch, unit.romaji)
                            lastShape = 0f; lastDir = 0f; lastLen = 0f; lastStart = 0f
                            lastMessage = if (ok) res.getString(R.string.session_correct, unit.ch, unit.romaji) else res.getString(R.string.session_answer_is, unit.romaji)
                            persist(card, unit, ok, if (ok) Rating.GOOD else Rating.HARD, null)
                            answered = ok
                            if (ok) {
                                combo++
                                burstKey++
                            } else {
                                combo = 0
                            }
                        },
                    )
                    else -> RecogCard(
                        unit = unit,
                        answered = answered,
                        allUnits = allUnits,
                        speaker = speaker,
                        isNew = card.isNew,
                        combo = combo,
                        onAnswer = { picked ->
                            val ok = picked.romaji == unit.romaji
                            lastStars = if (ok) 3 else 1
                            starTotal += lastStars
                            if (ok) correctCount++
                            lastAdvice = if (ok) res.getString(R.string.session_advice_ok) else res.getString(R.string.session_advice_remember, unit.ch, unit.romaji)
                            lastShape = 0f; lastDir = 0f; lastLen = 0f; lastStart = 0f
                            lastMessage = if (ok) res.getString(R.string.session_correct, unit.ch, unit.romaji) else res.getString(R.string.session_answer_is, unit.romaji)
                            persist(card, unit, ok, if (ok) Rating.GOOD else Rating.HARD, null)
                            answered = ok
                            if (ok) {
                                combo++
                                burstKey++
                            } else {
                                combo = 0
                            }
                        },
                    )
                }
            }

            FeedbackPanel(
                answered = answered,
                stars = lastStars,
                message = lastMessage,
                advice = lastAdvice,
                originHint = originOf(unit, !isChineseUi())?.hint,
                word = remember(unit.id) { Vocab.forUnit(unit).first },
                wordLabel = vocabLabel(remember(unit.id) { Vocab.forUnit(unit) }.kind),
                onSpeakWord = { word -> speaker.speakWord(word.id) },
                metrics = if (card.skill == Skill.WRITE && answered != null) listOf(lastShape, lastDir, lastLen, lastStart) else null,
                hints = if (card.skill == Skill.WRITE && answered == false) lastHints else emptyList(),
                isLast = index + 1 >= cards.size,
                skill = card.skill,
                unitChar = unit.ch,
                onNext = {
                    answered = null
                    lastMessage = ""
                    lastAdvice = ""
                    lastHints = emptyList()
                    if (index + 1 >= cards.size) done = true else index++
                },
            )
        }
        if (burstKey > 0) PetalBurst(burstKey, Modifier.fillMaxSize())
    }
}

/** 答对时的一小把樱花雨：有限时长 700ms，播完即停（不持有无限动画） */
@Composable
private fun PetalBurst(trigger: Int, modifier: Modifier = Modifier) {
    val c = Wa.c
    val t = remember(trigger) { Animatable(0f) }
    LaunchedEffect(trigger) { t.animateTo(1f, tween(durationMillis = 700)) }
    Canvas(modifier) {
        val center = Offset(size.width / 2f, size.height * 0.42f)
        val colors = listOf(c.brand, c.brand.copy(alpha = 0.8f), c.sun, c.sky, c.brand.copy(alpha = 0.65f), c.sun)
        colors.forEachIndexed { i, col ->
            val angle = Math.toRadians((-90.0 + (i - 2.5) * 26.0)) + 0.0
            val speed = size.minDimension * (0.34f + 0.06f * (i % 3))
            val k = t.value
            val dist = speed * (1f - (1f - k) * (1f - k))
            val x = center.x + cos(angle).toFloat() * dist * 1.3f
            val y = center.y + sin(angle).toFloat() * dist + k * k * size.height * 0.10f
            val alpha = (1f - k).coerceIn(0f, 1f)
            sakuraPetal(Offset(x, y), size.minDimension * 0.032f, col.copy(alpha = alpha), angleDeg = i * 47f + k * 180f)
        }
    }
}

@Composable
private fun RecogCard(
    unit: KanaUnit,
    answered: Boolean?,
    allUnits: List<KanaUnit>,
    speaker: Speaker,
    isNew: Boolean,
    combo: Int,
    onAnswer: (KanaUnit) -> Unit,
) {
    val c = Wa.c
    val options = remember(unit.id) { SessionBuilder.options(unit, allUnits) }
    var picked by remember(unit.id) { mutableStateOf<String?>(null) }
    val en = !isChineseUi()
    val origin = remember(unit.id, en) { originOf(unit, en) }
    val hit = remember(unit.id) { Vocab.forUnit(unit) }
    val word = hit.first
    val headerHint = when {
        isNew && origin != null -> stringResource(R.string.session_prompt_new_origin, origin.hint)
        isNew -> stringResource(R.string.session_prompt_new)
        else -> stringResource(R.string.session_prompt_read)
    }

    // v3.3.0 横屏 / 矮屏（可用高度 < 520dp）：假名大卡不再用 weight 抢占剩余空间（会被压成 0 高、
    // 发音按钮被裁掉、选项被压到 44dp 以下），改为整卡可滚动 + 大卡保底 212dp、选项保持 66dp。
    val compact = LocalConfiguration.current.screenHeightDp < 520
    Column(
        Modifier.fillMaxSize().then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoxMascot(
                Modifier.size(46.dp),
                mood = when (answered) {
                    true -> FoxMood.CHEER
                    false -> FoxMood.THINK
                    null -> if (isNew) FoxMood.HAPPY else FoxMood.THINK
                },
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KawaiiTag(stringResource(if (isNew) R.string.session_tag_new else R.string.session_tag_review), tone = if (isNew) WaTone.Brand else WaTone.Sky)
                    if (combo >= 2) {
                        Spacer(Modifier.width(6.dp))
                        KawaiiTag(stringResource(R.string.session_combo, combo), tone = WaTone.Sun)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    headerHint,
                    style = WaType.small.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // 假名大卡（贴纸风：粉→黄渐变 + 可可棕描边 + 硬投影）。
        // 高度用 weight(1f) 吃掉剩余空间：底部反馈面板展开/收起、或小屏（真机 800dp 可用高）时自动伸缩，永不把选项挤出屏幕
        KawaiiCard(
            modifier = Modifier.fillMaxWidth().then(if (compact) Modifier.height(212.dp) else Modifier.weight(1f)),
            brush = Brush.verticalGradient(listOf(c.brandLight, c.sunLight)),
            padding = PaddingValues(0.dp),
        ) {
            Box(Modifier.fillMaxSize()) {
                // 四角樱花点缀
                Canvas(Modifier.align(Alignment.TopStart).padding(12.dp).size(30.dp)) {
                    sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.brand.copy(alpha = 0.45f))
                }
                Canvas(Modifier.align(Alignment.TopEnd).padding(14.dp).size(20.dp)) {
                    sakuraPetal(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.46f, c.brand.copy(alpha = 0.38f), angleDeg = 30f)
                }
                Canvas(Modifier.align(Alignment.BottomStart).padding(14.dp).size(18.dp)) {
                    sakuraPetal(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.46f, c.sky.copy(alpha = 0.38f), angleDeg = -35f)
                }
                // 淡色田字格，帮助看字形结构
                Canvas(Modifier.fillMaxSize().padding(22.dp)) {
                    val grid = c.ink.copy(alpha = 0.08f)
                    drawLine(grid, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.5.dp.toPx())
                    drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx())
                }
                Text(
                    unit.ch,
                    fontSize = 124.sp,
                    lineHeight = 132.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    modifier = Modifier.align(Alignment.Center),
                )
                // 手动发音按钮常驻：自动发音关掉后仍然可以点，不能把「手动听」一起收走
                KawaiiIconButton(
                    icon = Icons.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.session_a11y_sound),
                    onClick = { speaker.speak(unit.ch) },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    bg = c.brand,
                    tint = c.onBrand,
                    size = 52.dp,
                )
                // 结果小印章
                if (answered != null) {
                    val stamp = if (answered) "✓" else "✗"
                    val bg = if (answered) c.success else c.error
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(40.dp)
                            .background(bg, CircleShape)
                            .border(2.dp, c.ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stamp, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        // 例词条：把刚学的这个字挂进一个真词（あ → あさ 朝），点击即发音
        if (word != null) {
            VocabStrip(
                word = word,
                target = unit.ch,
                onSpeak = { speaker.speakWord(word.id) },
                label = vocabLabel(hit.kind),
            )
            Spacer(Modifier.height(10.dp))
        } else {
            Spacer(Modifier.height(2.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.session_what_reads), style = WaType.title, color = c.textPrimary)
            Spacer(Modifier.weight(1f))
            if (answered == null) {
                Text(stringResource(R.string.session_pick_reading), style = WaType.small, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val letters = listOf("A", "B", "C", "D")
            val tones = listOf(WaTone.Sky, WaTone.Sun, WaTone.Success, WaTone.Brand)
            options.chunked(2).forEachIndexed { rowIdx, rowUnits ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowUnits.forEachIndexed { colIdx, opt ->
                        val idx = rowIdx * 2 + colIdx
                        val isPicked = picked == opt.id
                        val isCorrect = opt.romaji == unit.romaji
                        val bg = when {
                            answered == null -> c.container
                            isCorrect -> c.successLight
                            isPicked -> c.errorLight
                            else -> c.containerAlt
                        }
                        val borderColor = when {
                            answered == null -> c.ink
                            isCorrect -> c.success
                            isPicked -> c.error
                            else -> c.border
                        }
                        val fg = when {
                            answered == null -> c.textPrimary
                            isCorrect -> c.successText
                            isPicked -> c.errorText
                            else -> c.textPlaceholder
                        }
                        val badgeBg = when {
                            answered == null -> toneBg(tones[idx % 4])
                            isCorrect -> c.success
                            isPicked -> c.error
                            else -> c.border
                        }
                        val badgeFg = when {
                            answered != null && isCorrect -> Color.White
                            answered != null && isPicked -> Color.White
                            answered == null -> toneFg(tones[idx % 4])
                            else -> c.textSecondary
                        }
                        val shape = RoundedCornerShape(WaSize.radiusControl)
                        Row(
                            Modifier
                                .weight(1f)
                                .height(66.dp)
                                .drawBehind {
                                    val d = 3.dp.toPx()
                                    drawRoundRect(
                                        color = c.shadow,
                                        topLeft = Offset(d, d),
                                        size = size,
                                        cornerRadius = CornerRadius(WaSize.radiusControl.toPx()),
                                    )
                                }
                                .background(bg, shape)
                                .border(2.dp, borderColor, shape)
                                .clickable(enabled = answered == null) {
                                    picked = opt.id
                                    onAnswer(opt)
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(30.dp).background(badgeBg, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                val mark = when {
                                    answered != null && isCorrect -> "✓"
                                    answered != null && isPicked -> "✗"
                                    else -> letters[idx % 4]
                                }
                                Text(mark, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = badgeFg)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(
                                opt.romaji,
                                fontSize = 25.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = fg,
                            )
                            Spacer(Modifier.weight(1f))
                            Spacer(Modifier.size(30.dp))
                        }
                    }
                    if (rowUnits.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * 听音选假名（v3.5.0，Skill.AUDIO）：不露字形，只播内置假名发音（142 条 ogg，离线），
 * 孩子从 4 个**同文字、不同发音**的假名里选出听到的那一个。
 * - 自动发音开启时由外层 LaunchedEffect 自动播一遍；关闭时中央大按钮（「点我听一听」）必须常驻可点；
 * - 选项排除同音字（お/を、じ/ぢ、ず/づ），否则「听到 o」无唯一解；
 * - 选项 ≥ 44dp（76dp 高），带 testTag `audio-card` / `audio-option-<unitId>` 供 E2E 使用。
 */
@Composable
private fun AudioCard(
    unit: KanaUnit,
    answered: Boolean?,
    allUnits: List<KanaUnit>,
    speaker: Speaker,
    isNew: Boolean,
    combo: Int,
    speakEnabled: Boolean,
    onAnswer: (KanaUnit) -> Unit,
) {
    val c = Wa.c
    val options = remember(unit.id) { SessionBuilder.options(unit, allUnits, distinctRomaji = true) }
    var picked by remember(unit.id) { mutableStateOf<String?>(null) }
    val compact = LocalConfiguration.current.screenHeightDp < 520
    Column(
        Modifier.fillMaxSize().testTag("audio-card").then(if (compact) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    ) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoxMascot(
                Modifier.size(46.dp),
                mood = when (answered) {
                    true -> FoxMood.CHEER
                    false -> FoxMood.THINK
                    null -> FoxMood.HAPPY
                },
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    KawaiiTag(stringResource(R.string.session_audio_tag), tone = WaTone.Brand)
                    Spacer(Modifier.width(6.dp))
                    KawaiiTag(stringResource(if (isNew) R.string.session_tag_new else R.string.session_tag_review), tone = WaTone.Sky)
                    if (combo >= 2) {
                        Spacer(Modifier.width(6.dp))
                        KawaiiTag(stringResource(R.string.session_combo, combo), tone = WaTone.Sun)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.session_audio_prompt),
                    style = WaType.small.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        // 听音大卡：答案藏在选项里，卡面只给一个醒目的「再听一遍」按钮
        KawaiiCard(
            modifier = Modifier.fillMaxWidth().then(if (compact) Modifier.height(212.dp) else Modifier.weight(1f)),
            brush = Brush.verticalGradient(listOf(c.skyLight, c.brandLight)),
            padding = PaddingValues(0.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.align(Alignment.TopStart).padding(12.dp).size(30.dp)) {
                    sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.brand.copy(alpha = 0.45f))
                }
                Canvas(Modifier.align(Alignment.BottomEnd).padding(14.dp).size(20.dp)) {
                    sakuraPetal(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.46f, c.sky.copy(alpha = 0.4f), angleDeg = 30f)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    KawaiiIconButton(
                        icon = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.session_a11y_sound),
                        onClick = { speaker.speak(unit.ch) },
                        bg = c.brand,
                        tint = c.onBrand,
                        size = 108.dp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        stringResource(if (speakEnabled) R.string.session_audio_replay else R.string.session_audio_play),
                        style = WaType.caption.copy(fontWeight = FontWeight.Bold),
                        color = c.brandText,
                    )
                }
                if (answered != null) {
                    val stamp = if (answered) "✓" else "✗"
                    val bg = if (answered) c.success else c.error
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(40.dp)
                            .background(bg, CircleShape)
                            .border(2.dp, c.ink, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stamp, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.session_audio_pick), style = WaType.title, color = c.textPrimary)
            Spacer(Modifier.weight(1f))
            if (answered == null) {
                Text(stringResource(R.string.session_audio_hint), style = WaType.small, color = c.textSecondary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val letters = listOf("A", "B", "C", "D")
            val tones = listOf(WaTone.Sky, WaTone.Sun, WaTone.Success, WaTone.Brand)
            options.chunked(2).forEachIndexed { rowIdx, rowUnits ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowUnits.forEachIndexed { colIdx, opt ->
                        val idx = rowIdx * 2 + colIdx
                        val isPicked = picked == opt.id
                        val isCorrect = opt.id == unit.id
                        val bg = when {
                            answered == null -> c.container
                            isCorrect -> c.successLight
                            isPicked -> c.errorLight
                            else -> c.containerAlt
                        }
                        val borderColor = when {
                            answered == null -> c.ink
                            isCorrect -> c.success
                            isPicked -> c.error
                            else -> c.border
                        }
                        val fg = when {
                            answered == null -> c.textPrimary
                            isCorrect -> c.successText
                            isPicked -> c.errorText
                            else -> c.textPlaceholder
                        }
                        val badgeBg = when {
                            answered == null -> toneBg(tones[idx % 4])
                            isCorrect -> c.success
                            isPicked -> c.error
                            else -> c.border
                        }
                        val badgeFg = when {
                            answered != null && isCorrect -> Color.White
                            answered != null && isPicked -> Color.White
                            answered == null -> toneFg(tones[idx % 4])
                            else -> c.textSecondary
                        }
                        val shape = RoundedCornerShape(WaSize.radiusControl)
                        Row(
                            Modifier
                                .weight(1f)
                                .height(76.dp)
                                .testTag("audio-option-${opt.id}")
                                .drawBehind {
                                    val d = 3.dp.toPx()
                                    drawRoundRect(
                                        color = c.shadow,
                                        topLeft = Offset(d, d),
                                        size = size,
                                        cornerRadius = CornerRadius(WaSize.radiusControl.toPx()),
                                    )
                                }
                                .background(bg, shape)
                                .border(2.dp, borderColor, shape)
                                .clickable(enabled = answered == null) {
                                    picked = opt.id
                                    onAnswer(opt)
                                }
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(30.dp).background(badgeBg, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                val mark = when {
                                    answered != null && isCorrect -> "✓"
                                    answered != null && isPicked -> "✗"
                                    else -> letters[idx % 4]
                                }
                                Text(mark, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = badgeFg)
                            }
                            Spacer(Modifier.weight(1f))
                            Text(opt.ch, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = fg)
                            Spacer(Modifier.weight(1f))
                            Spacer(Modifier.size(30.dp))
                        }
                    }
                    if (rowUnits.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun WriteCard(
    unit: KanaUnit,
    answered: Boolean?,
    highlightStrokes: Set<Int> = emptySet(),
    onScored: (StrokeEvaluator.Result) -> Unit,
) {
    val c = Wa.c
    val state = remember(unit.id) { WritingState() }
    var demoNonce by remember(unit.id) { mutableIntStateOf(0) }
    val reveal = remember(unit.id) { Animatable(1f) }
    val en = !isChineseUi()
    val origin = remember(unit.id, en) { originOf(unit, en) }

    LaunchedEffect(demoNonce) {
        if (demoNonce == 0) return@LaunchedEffect
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(durationMillis = 900 + unit.strokes.size * 260))
        reveal.snapTo(1f)
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoxMascot(Modifier.size(42.dp), mood = if (answered == true) FoxMood.CHEER else FoxMood.HAPPY)
            Spacer(Modifier.width(8.dp))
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
                )
            }
            KawaiiButton(stringResource(R.string.trace_show_strokes), { demoNonce++ }, variant = WaButtonVariant.Sky, height = 44.dp)
        }
        Spacer(Modifier.height(10.dp))

        // 练字格吃满剩余高度（比 v0.3 的 1:1 留白更大，手指更好写）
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
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                { state.clear() },
                variant = WaButtonVariant.Secondary,
                height = WaSize.controlHeight,
                enabled = answered == null,
            )
            KawaiiButton(
                stringResource(R.string.trace_finish),
                { if (answered == null) onScored(state.evaluate(unit)) },
                variant = WaButtonVariant.Primary,
                height = WaSize.controlHeight,
                enabled = state.strokes.isNotEmpty() && answered == null,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FeedbackPanel(
    answered: Boolean?,
    stars: Int,
    message: String,
    advice: String,
    originHint: String?,
    word: VocabWord?,
    wordLabel: String,
    onSpeakWord: (VocabWord) -> Unit,
    metrics: List<Float>?,
    hints: List<StrokeEvaluator.StrokeHint> = emptyList(),
    isLast: Boolean,
    skill: Skill,
    unitChar: String,
    onNext: () -> Unit,
) {
    val c = Wa.c
    val bg = when (answered) {
        null -> c.container
        true -> c.successLight
        false -> c.errorLight
    }
    val shape = RoundedCornerShape(topStart = WaSize.radiusSheet, topEnd = WaSize.radiusSheet)
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                // 顶边一缕硬投影，让底部气泡从背景里浮起来
                drawRect(color = c.shadow, topLeft = Offset(0f, -3.dp.toPx()), size = Size(size.width, 3.dp.toPx()))
            }
            .background(bg, shape)
            .border(WaSize.stroke, c.ink, shape)
            .padding(horizontal = WaSize.pagePadding, vertical = 12.dp),
    ) {
        if (answered == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FoxMascot(Modifier.size(34.dp), mood = FoxMood.THINK)
                Spacer(Modifier.width(8.dp))
                Text(
                    when (skill) {
                        Skill.WRITE -> stringResource(R.string.trace_hint_line)
                        Skill.AUDIO -> stringResource(R.string.session_audio_hint)
                        else -> stringResource(R.string.session_hint_think)
                    },
                    style = WaType.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                if (skill == Skill.WRITE) KawaiiTag(stringResource(R.string.session_tag_per_stroke), tone = WaTone.Brand)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FoxMascot(Modifier.size(46.dp), mood = if (answered) FoxMood.CHEER else FoxMood.THINK)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (answered) stringResource(R.string.trace_pass) else stringResource(R.string.trace_retry),
                            style = WaType.h2,
                            color = if (answered) c.successText else c.errorText,
                        )
                        Spacer(Modifier.width(8.dp))
                        KawaiiStars(stars, total = 3, size = 20)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(message, style = WaType.caption.copy(fontWeight = FontWeight.SemiBold), color = c.textPrimary)
                }
                // 本次练习的字：圆形贴纸
                Box(
                    Modifier.size(44.dp).background(c.container, CircleShape).border(2.dp, c.ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(unitChar, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                }
            }
            if (hints.isNotEmpty()) {
                // v3.5.0 逐笔指错：用具体到「第 N 笔」的提示替代泛泛的全局建议
                Spacer(Modifier.height(4.dp))
                hints.forEach { h ->
                    Text("• " + strokeHint(h), style = WaType.small, color = c.textPrimary)
                }
            } else if (advice.isNotEmpty() && advice != message) {
                Spacer(Modifier.height(4.dp))
                Text(advice, style = WaType.small, color = c.textSecondary)
            }
            if (!originHint.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.trace_origin_plain, originHint), style = WaType.small, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            // 答完之后再挂一次例词：把「答对」这件事升级成「会用」，也给孩子一个可点可听的正反馈
            if (word != null) {
                Spacer(Modifier.height(6.dp))
                VocabStrip(word = word, target = unitChar, label = wordLabel, onSpeak = { onSpeakWord(word) })
            }
            metrics?.let {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricBar(stringResource(R.string.metric_shape), it[0])
                    MetricBar(stringResource(R.string.metric_direction), it[1])
                    MetricBar(stringResource(R.string.metric_length), it[2])
                    MetricBar(stringResource(R.string.metric_start), it[3])
                }
            }
            Spacer(Modifier.height(10.dp))
            KawaiiButton(
                if (isLast) stringResource(R.string.session_finish_section) else stringResource(R.string.session_continue),
                onNext,
                modifier = Modifier.fillMaxWidth(),
                height = WaSize.primaryHeight,
            )
        }
    }
}

@Composable
private fun RowScope.MetricBar(label: String, value: Float) {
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

@Composable
fun SessionSummaryScreen(correct: Int, total: Int, seconds: Long, stars: Int, onDone: () -> Unit) {
    val c = Wa.c
    val accuracy = if (total == 0) 0 else correct * 100 / total
    KawaiiBackground {
        Column(
            Modifier
                .fillMaxSize()
                .padding(WaSize.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.8f))
            Box(contentAlignment = Alignment.BottomCenter) {
                FujiScene(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 20.dp))
                FoxMascot(Modifier.size(96.dp).padding(bottom = 2.dp), mood = FoxMood.CHEER)
            }
            Spacer(Modifier.height(6.dp))
            KawaiiCard(padding = PaddingValues(horizontal = 18.dp, vertical = 18.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.session_section_done), style = WaType.h1, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    KawaiiStars((stars / 3).coerceIn(1, 3), total = 3, size = 40)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        SummaryStat(stringResource(R.string.session_sum_answered), "$correct", "/$total")
                        SummaryStat(stringResource(R.string.session_sum_accuracy), "$accuracy", "%")
                        SummaryStat(stringResource(R.string.session_sum_time), "${seconds / 60}′${seconds % 60}″", null)
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        encouragementText(LocalContext.current.resources, correct + total),
                        style = WaType.body,
                        color = c.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.session_saved_note),
                        style = WaType.small,
                        color = c.textPlaceholder,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            KawaiiButton(stringResource(R.string.common_home), onDone, modifier = Modifier.fillMaxWidth(), height = WaSize.primaryHeight)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SummaryStat(label: String, value: String, unit: String?) {
    val c = Wa.c
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = WaType.number, color = c.textPrimary)
            if (unit != null) Text(unit, style = WaType.small, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(label, style = WaType.small, color = c.textSecondary)
    }
}