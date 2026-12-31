package com.kana.app.ui

import com.kana.app.R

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.CardState
import com.kana.app.core.N5Word
import com.kana.app.core.WordCategory
import com.kana.app.core.WordPlanner
import com.kana.app.data.Repo
import com.kana.app.data.Speaker

/** 类别枚举 → 本地化标签 */
@Composable
fun categoryLabel(cat: WordCategory): String = stringResource(
    when (cat) {
        WordCategory.FAMILY -> R.string.words_cat_family
        WordCategory.FOOD -> R.string.words_cat_food
        WordCategory.DRINK -> R.string.words_cat_drink
        WordCategory.TIME -> R.string.words_cat_time
        WordCategory.ANIMAL -> R.string.words_cat_animal
        WordCategory.NATURE -> R.string.words_cat_nature
        WordCategory.PLACE -> R.string.words_cat_place
        WordCategory.BODY -> R.string.words_cat_body
        WordCategory.OBJECT -> R.string.words_cat_object
        WordCategory.VERB -> R.string.words_cat_verb
        WordCategory.ADJECTIVE -> R.string.words_cat_adjective
    },
)

/**
 * N5 单词浏览页（v3.7.0）：类别筛选 + 词表行（书写形/假名/罗马音/中英释义），点喇叭听读音；
 * 顶部入口按钮进入单词复习会话。进度徽标复用现有 card_state（cardId `w:<id>:RECOG`）。
 */
@Composable
fun WordScreen(
    words: List<N5Word>,
    states: Map<String, CardState>,
    speaker: Speaker,
    onStartSession: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Wa.c
    var category by remember { mutableStateOf<WordCategory?>(null) }
    val filtered = remember(words, category) {
        if (category == null) words else words.filter { it.category == category }
    }
    val learned = remember(words, states) { WordPlanner.learnedCount(words, states) }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.words_title), onBack = onBack, trailing = {
                KawaiiTag(stringResource(R.string.words_progress, learned, words.size), tone = WaTone.Neutral)
            })

            Spacer(Modifier.height(WaSize.gapSm))
            Text(stringResource(R.string.words_sub), style = WaType.small, color = c.textSecondary)

            Spacer(Modifier.height(WaSize.gapMd))
            KawaiiButton(
                stringResource(R.string.words_start),
                onStartSession,
                modifier = Modifier.fillMaxWidth().testTag("wordStartSession"),
                variant = WaButtonVariant.Primary,
                height = WaSize.primaryHeight,
            )

            Spacer(Modifier.height(WaSize.gapMd))

            // 类别筛选 chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    CategoryChip(stringResource(R.string.words_category_all), category == null) { category = null }
                }
                items(WordCategory.ordered) { cat ->
                    CategoryChip(categoryLabel(cat), category == cat) { category = cat }
                }
            }

            Spacer(Modifier.height(WaSize.gapMd))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = WaSize.gapLg),
            ) {
                items(filtered, key = { it.id }) { word ->
                    WordRow(
                        word = word,
                        learned = states.containsKey(wordCardId(word)),
                        onListen = { runCatching { speaker.speak(word.kana) } },
                    )
                }
            }
        }
    }
}

/** 单词卡 cardId 的本地helper（避免在 UI 层拼前缀） */
private fun wordCardId(word: N5Word): String = com.kana.app.core.N5Words.cardId(word)

@Composable
private fun CategoryChip(label: String, active: Boolean, onClick: () -> Unit) {
    val c = Wa.c
    val shape = RoundedCornerShape(16.dp)
    Box(
        Modifier
            .height(44.dp)
            .background(if (active) c.brandLight else c.container, shape)
            .border(2.dp, if (active) c.brand else c.ink, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WaType.body.copy(fontWeight = FontWeight.ExtraBold, fontSize = 14.sp),
            color = if (active) c.brandText else c.textPrimary,
        )
    }
}

@Composable
private fun WordRow(
    word: N5Word,
    learned: Boolean,
    onListen: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(word.write, style = WaType.h2, color = c.textPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text(word.kana, style = WaType.body, color = c.textSecondary)
                    Spacer(Modifier.width(8.dp))
                    KawaiiTag(word.romaji, tone = WaTone.Neutral)
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    if (isChineseUi()) word.cn else word.en,
                    style = WaType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!isChineseUi()) {
                    Text(word.cn, style = WaType.small, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            KawaiiIconButton(
                icon = Icons.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.words_listen),
                onClick = onListen,
                modifier = Modifier.testTag("word-listen-${word.id}"),
            )
        }
        if (learned) {
            Spacer(Modifier.height(6.dp))
            Text("✓", style = WaType.small, color = c.success, fontWeight = FontWeight.Bold)
        }
    }
}
