package com.kana.app.core

/**
 * N5 汉字（v3.8.0）：含音读/训读、释义、例词与 KanjiVG 逐笔笔顺折线。
 *
 * 笔顺数据来自 assets/kanji.json（由 tools/gen_kanji.py 从 KanjiVG 真实 SVG 路径采样），
 * 仅打包所选 30 个汉字；KanjiVG © Ulrich Apel, CC BY-SA 3.0，署名见 README 与 kanji.json 头注。
 * 进度复用现有 `card_state`，cardId 前缀 `k:<id>:RECOG`。
 */
data class KanjiUnit(
    val id: String,
    val char: String,
    val on: String,
    val kun: String,
    val cn: String,
    val en: String,
    val ex: String,
    val exCn: String,
    val strokes: List<List<Pt>>,
)

object N5Kanji {

    const val PREFIX = "k:"

    fun cardId(kanji: KanjiUnit): String = "${PREFIX}${kanji.id}:RECOG"

    fun kanjiForCardId(cardId: String, all: List<KanjiUnit>): KanjiUnit? {
        if (!cardId.startsWith(PREFIX)) return null
        val kid = cardId.substringAfter(PREFIX).substringBeforeLast(':')
        return all.firstOrNull { it.id == kid }
    }
}
