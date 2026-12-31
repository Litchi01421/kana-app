package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.VocabWord

/**
 * 例词组件：把「这个字」放进「一个真词」里。
 * 设计要点（儿童向）：词里出现目标字时**必须变色加粗**，孩子一眼看到「字 → 词」的对应关系，
 * 否则例词只是装饰。所有发音都可点，不做「自动读」以外的隐藏交互。
 */
@Composable
@ReadOnlyComposable
private fun highlighted(text: String, target: String?): AnnotatedString = buildAnnotatedString {
    if (target == null || target.isEmpty() || !text.contains(target)) {
        append(text)
        return@buildAnnotatedString
    }
    var i = 0
    while (i < text.length) {
        if (text.startsWith(target, i)) {
            withStyle(
                SpanStyle(
                    color = Wa.c.brandText,
                    background = Wa.c.brandLight,
                    fontWeight = FontWeight.ExtraBold,
                ),
            ) { append(target) }
            i += target.length
        } else {
            append(text[i])
            i++
        }
    }
}

/** 卡片下方的紧凑例词条：`あさ 朝 · 早晨 🔊`，整行可点，点击发音 */
@Composable
fun VocabStrip(
    word: VocabWord,
    target: String?,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(WaSize.radiusTag + 4.dp)
    Row(
        modifier
            .fillMaxWidth()
            .testTag("vocabStrip")
            .background(if (enabled) c.brandLight else c.containerAlt, shape)
            .border(1.5.dp, c.ink.copy(alpha = 0.85f), shape)
            .then(if (enabled) Modifier.clickable(onClick = onSpeak) else Modifier)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KawaiiTag(label ?: stringResource(R.string.vocab_label_word), tone = WaTone.Brand)
        Spacer(Modifier.width(8.dp))
        Text(
            highlighted(word.kana, target),
            fontSize = 16.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold,
            color = c.textPrimary,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            word.write,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            color = c.textSecondary,
            maxLines = 1,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            "· ${vocabMeaning(word)}",
            style = WaType.small,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(30.dp)
                .background(c.container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.VolumeUp, contentDescription = stringResource(R.string.common_play_audio, word.kana), tint = c.brandText, modifier = Modifier.size(18.dp))
        }
    }
}

/** 完整例词卡（剧场第二步 / 五十音图详情用）：大字 + 读音 + 表记 + 释义 + 发音 */
@Composable
fun VocabBigCard(
    word: VocabWord,
    target: String?,
    onSpeak: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Wa.c.containerAlt,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .fillMaxWidth()
            .background(fill, shape)
            .border(2.dp, c.ink, shape)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                highlighted(word.kana, target),
                fontSize = 30.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.ExtraBold,
                color = c.textPrimary,
            )
            Spacer(Modifier.width(10.dp))
            KawaiiIconButton(
                icon = Icons.Rounded.VolumeUp,
                contentDescription = stringResource(R.string.common_play_audio, word.kana),
                onClick = onSpeak,
                size = 44.dp,
                bg = c.brandLight,
                tint = c.brandText,
                borderColor = c.ink,
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Text(word.write, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
            Spacer(Modifier.width(8.dp))
            Text(word.romaji, style = WaType.small, color = c.brandText)
        }
        Spacer(Modifier.height(6.dp))
        Text(vocabMeaning(word), style = WaType.body, color = c.textPrimary)
    }
}
