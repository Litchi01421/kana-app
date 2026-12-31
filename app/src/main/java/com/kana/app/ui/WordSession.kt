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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.CardState
import com.kana.app.core.Fsrs
import com.kana.app.core.N5Word
import com.kana.app.core.N5Words
import com.kana.app.core.Rating
import com.kana.app.core.WordPlanner
import com.kana.app.data.Repo
import com.kana.app.data.Sfx
import com.kana.app.data.Speaker
import org.json.JSONObject

/**
 * 单词复习会话（v3.7.0）：给单词书写形/假名，四选一读音（罗马音）。
 * 复用现有 FSRS 调度与反馈语义；进度落 `card_state` / `review_log`（cardId `w:<id>:RECOG`），
 * 不新建表、不改备份 schema。
 */
@Composable
fun WordSessionScreen(
    words: List<N5Word>,
    repo: Repo,
    speaker: Speaker,
    speakEnabled: Boolean,
    onExit: () -> Unit,
    onDone: (SessionResult) -> Unit,
) {
    val c = Wa.c
    var index by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var starTotal by remember { mutableIntStateOf(0) }
    var lastStars by remember { mutableIntStateOf(0) }
    var answered by remember { mutableStateOf<Boolean?>(null) }
    var done by remember { mutableStateOf(false) }
    val startedAt = remember { System.currentTimeMillis() }

    if (done) {
        WordSessionComplete(
            correct = correct,
            total = words.size,
            stars = starTotal,
            onExit = onExit,
            onFinish = {
                onDone(SessionResult(correct, words.size, (System.currentTimeMillis() - startedAt) / 1000L, starTotal))
            },
        )
        return
    }

    val current = words.getOrNull(index) ?: run {
        WordSessionComplete(0, 0, 0, onExit, { onDone(SessionResult(0, 0, 0, 0)) })
        return
    }
    val options = remember(current.id) { WordPlanner.options(current, words) }

    LaunchedEffect(current.id, speakEnabled) {
        if (speakEnabled) runCatching { speaker.speak(current.kana) }
    }

    fun persist(word: N5Word, ok: Boolean, rating: Rating) {
        val now = System.currentTimeMillis()
        Sfx.play(if (ok) "correct" else "wrong")
        val cardId = N5Words.cardId(word)
        val prev = repo.states()[cardId]
        val sched = if (prev == null) Fsrs.firstReview(rating, now, cardId) else Fsrs.review(prev, rating, now)
        val next = CardState(
            cardId = cardId,
            d = sched.d,
            s = sched.s,
            dueAt = sched.dueAt,
            reps = (prev?.reps ?: 0) + 1,
            lapses = (prev?.lapses ?: 0) + if (ok) 0 else 1,
            lastRating = rating.v,
            lastReviewedAt = now,
        )
        repo.upsert(next)
        repo.logReview(cardId, "RECOG", ok, rating.v, now)
        repo.appendEvent("ANSWER", cardId, JSONObject().put("correct", ok).put("skill", "RECOG"), now)
    }

    fun answer(picked: N5Word) {
        val ok = picked.id == current.id
        lastStars = if (ok) 3 else 1
        starTotal += lastStars
        if (ok) correct++
        persist(current, ok, if (ok) Rating.GOOD else Rating.HARD)
        answered = ok
    }

    val feedbackMessage = when (answered) {
        true -> stringResource(R.string.session_correct, current.kana, current.romaji)
        false -> stringResource(R.string.session_answer_is, current.romaji)
        null -> ""
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.words_session_title), onBack = onExit)
            Spacer(Modifier.height(WaSize.gapMd))

            // 题面大卡
            KawaiiCard(
                fill = c.brandLight,
                padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            ) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.words_card_hint), style = WaType.small, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Text(current.write, style = WaType.display, color = c.textPrimary, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    Text(current.kana, style = WaType.h2, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    KawaiiButton(
                        stringResource(R.string.dictate_listen),
                        { runCatching { speaker.speak(current.kana) } },
                        variant = WaButtonVariant.Sky,
                        height = 44.dp,
                    )
                }
            }

            Spacer(Modifier.height(WaSize.gapLg))

            // 四选一
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.forEach { opt ->
                    val showEn = !isChineseUi()
                    KawaiiButton(
                        text = if (showEn) opt.en else opt.cn,
                        onClick = { if (answered == null) answer(opt) },
                        modifier = Modifier.fillMaxWidth().testTag("word-option-${opt.id}"),
                        variant = WaButtonVariant.Soft,
                        height = WaSize.controlHeight,
                        fillWidth = true,
                    )
                }
            }

            Spacer(Modifier.height(WaSize.gapMd))

            if (answered != null) {
                FeedbackMessage(
                    answered = answered!!,
                    stars = lastStars,
                    message = feedbackMessage,
                    onNext = {
                        answered = null
                        if (index + 1 >= words.size) done = true else index++
                    },
                    isLast = index + 1 >= words.size,
                )
            }
        }
    }
}

@Composable
private fun FeedbackMessage(
    answered: Boolean,
    stars: Int,
    message: String,
    isLast: Boolean,
    onNext: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(
        fill = if (answered) c.successLight else c.errorLight,
        padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoxMascot(Modifier.size(48.dp), mood = if (answered) FoxMood.CHEER else FoxMood.THINK)
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (answered) "过关！" else "再试一次", style = WaType.h2, color = if (answered) c.successText else c.errorText)
                Text(message, style = WaType.caption, color = c.textPrimary)
            }
            KawaiiStars(stars, total = 3, size = 20)
        }
        Spacer(Modifier.height(10.dp))
        KawaiiButton(
            if (isLast) stringResource(R.string.words_session_done) else stringResource(R.string.common_done),
            onNext,
            modifier = Modifier.fillMaxWidth(),
            variant = WaButtonVariant.Primary,
            height = WaSize.primaryHeight,
            fillWidth = true,
        )
    }
}

@Composable
private fun WordSessionComplete(
    correct: Int,
    total: Int,
    stars: Int,
    onExit: () -> Unit,
    onFinish: () -> Unit,
) {
    val c = Wa.c
    KawaiiBackground {
        Column(
            Modifier.fillMaxSize().padding(WaSize.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            FoxMascot(Modifier.size(96.dp), mood = FoxMood.CHEER)
            Spacer(Modifier.height(WaSize.gapLg))
            Text(stringResource(R.string.words_session_done), style = WaType.h1, color = c.textPrimary)
            Spacer(Modifier.height(WaSize.gapSm))
            Text("$correct / $total", style = WaType.number, color = c.brandText)
            Spacer(Modifier.height(WaSize.gapSm))
            KawaiiStars(stars, total = 3, size = 28)
            Spacer(Modifier.height(WaSize.gapXl))
            KawaiiButton(
                stringResource(R.string.common_done),
                onFinish,
                modifier = Modifier.fillMaxWidth().testTag("wordSessionFinish"),
                variant = WaButtonVariant.Primary,
                height = WaSize.primaryHeight,
                fillWidth = true,
            )
            Spacer(Modifier.height(WaSize.gapSm))
            KawaiiButton(
                stringResource(R.string.common_back),
                onExit,
                modifier = Modifier.fillMaxWidth(),
                variant = WaButtonVariant.Secondary,
                height = WaSize.controlHeight,
                fillWidth = true,
            )
        }
    }
}
