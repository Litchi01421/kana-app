package com.kana.app.ui

import com.kana.app.R

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kana.app.core.CardState
import com.kana.app.core.N5Sentence
import com.kana.app.core.N5Sentences
import com.kana.app.data.Speaker

/**
 * N5 短句浏览页（v3.8.0）：逐条展示书写形（含汉字）、假名全读、罗马音与中英释义；
 * 点喇叭读假名（离线发音，缺失时静默，不依赖网络/TTS）。进度徽标复用现有 card_state（`s:<id>:RECOG`）。
 */
@Composable
fun SentenceScreen(
    sentences: List<N5Sentence>,
    states: Map<String, CardState>,
    speaker: Speaker,
    onBack: () -> Unit,
) {
    val c = Wa.c
    val learned = androidx.compose.runtime.remember(sentences, states) {
        sentences.count { states.containsKey(N5Sentences.cardId(it)) }
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(stringResource(R.string.sentences_title), onBack = onBack, trailing = {
                KawaiiTag(stringResource(R.string.sentences_progress, learned, sentences.size), tone = WaTone.Neutral)
            })

            Spacer(Modifier.height(WaSize.gapSm))
            Text(stringResource(R.string.sentences_sub), style = WaType.small, color = c.textSecondary)

            Spacer(Modifier.height(WaSize.gapMd))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = WaSize.gapLg),
            ) {
                items(sentences, key = { it.id }) { sentence ->
                    SentenceRow(
                        sentence = sentence,
                        learned = states.containsKey(N5Sentences.cardId(sentence)),
                        onListen = { runCatching { speaker.speak(sentence.kana) } },
                    )
                }
            }
        }
    }
}

@Composable
private fun SentenceRow(
    sentence: N5Sentence,
    learned: Boolean,
    onListen: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(sentence.write, style = WaType.h2, color = c.textPrimary)
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sentence.kana, style = WaType.body, color = c.textSecondary)
                    Spacer(Modifier.width(8.dp))
                    KawaiiTag(sentence.romaji, tone = WaTone.Neutral)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (isChineseUi()) sentence.cn else sentence.en,
                    style = WaType.body.copy(fontWeight = FontWeight.SemiBold),
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!isChineseUi()) {
                    Text(sentence.cn, style = WaType.small, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            KawaiiIconButton(
                icon = Icons.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.sentences_listen),
                onClick = onListen,
                modifier = Modifier.testTag("sentence-listen-${sentence.id}"),
            )
        }
        if (learned) {
            Spacer(Modifier.height(6.dp))
            Text("✓", style = WaType.small, color = c.success, fontWeight = FontWeight.Bold)
        }
    }
}
