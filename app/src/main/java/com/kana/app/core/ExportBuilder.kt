package com.kana.app.core

/**
 * v4.0.0 导出装配：把内置内容（假名 / 单词 / 短句 / 汉字）与本机卡片状态拼成 [Exporter.ExportRow] 与
 * [Exporter.ProgressRecord]。纯函数，输入列表由 UI / 测试层注入，便于 JVM 单测。
 *
 * 卡片 id 前缀规则与各内容阶梯一致：
 * - 假名：`<unitId>:<SKILL>`；单词：`w:<wordId>:RECOG`；短句：`s:<sentenceId>:RECOG`；汉字：`k:<kanjiId>:RECOG`。
 */
object ExportBuilder {

    /** 装配 Anki TSV 行（假名 + 单词 + 短句 + 汉字，附掌握度与错题次数）。 */
    fun ankiRows(
        units: List<KanaUnit>,
        words: List<N5Word>,
        sentences: List<N5Sentence>,
        kanji: List<KanjiUnit>,
        states: Map<String, CardState>,
        now: Long,
    ): List<Exporter.ExportRow> {
        val rows = ArrayList<Exporter.ExportRow>()

        units.forEach { u ->
            val state = states[cardIdOf(u.id, Skill.RECOG)]
            rows += Exporter.ExportRow(
                kind = "kana",
                kana = u.ch,
                romaji = u.romaji,
                write = "",
                cn = "",
                en = "",
                reading = u.ch,
                mastery = Exporter.masteryOf(state, now),
                wrong = state?.lapses ?: 0,
            )
        }
        words.forEach { w ->
            val state = states[N5Words.cardId(w)]
            rows += Exporter.ExportRow(
                kind = "word",
                kana = w.kana,
                romaji = w.romaji,
                write = w.write,
                cn = w.cn,
                en = w.en,
                reading = w.kana,
                mastery = Exporter.masteryOf(state, now),
                wrong = state?.lapses ?: 0,
            )
        }
        sentences.forEach { s ->
            val state = states[N5Sentences.cardId(s)]
            rows += Exporter.ExportRow(
                kind = "sentence",
                kana = s.kana,
                romaji = s.romaji,
                write = s.write,
                cn = s.cn,
                en = s.en,
                reading = s.kana,
                mastery = Exporter.masteryOf(state, now),
                wrong = state?.lapses ?: 0,
            )
        }
        kanji.forEach { k ->
            val state = states[N5Kanji.cardId(k)]
            rows += Exporter.ExportRow(
                kind = "kanji",
                kana = "${k.on} / ${k.kun}".trim(),
                romaji = "",
                write = k.char,
                cn = k.cn,
                en = k.en,
                reading = k.ex,
                mastery = Exporter.masteryOf(state, now),
                wrong = state?.lapses ?: 0,
            )
        }
        return rows
    }

    /** 装配本机进度记录（按 card_state 实际存在的卡片输出）。 */
    fun progressRecords(
        units: List<KanaUnit>,
        kanji: List<KanjiUnit>,
        states: Map<String, CardState>,
        now: Long,
    ): List<Exporter.ProgressRecord> {
        val unitMap = units.associateBy { it.id }
        return states.values.sortedBy { it.cardId }.map { st ->
            val r = resolveRecord(st.cardId, unitMap, kanji)
            Exporter.ProgressRecord(
                cardId = st.cardId,
                kind = r.kind,
                item = r.item,
                kana = r.kana,
                romaji = r.romaji,
                write = r.write,
                reps = st.reps,
                lapses = st.lapses,
                lastRating = st.lastRating,
                mastery = Exporter.masteryOf(st, now),
                wrong = st.lapses,
            )
        }
    }

    /** 由 cardId 前缀解析条目归属与展示字段。 */
    private fun resolveRecord(
        cardId: String,
        unitMap: Map<String, KanaUnit>,
        kanji: List<KanjiUnit>,
    ): RecordTuple = when {
        cardId.startsWith(N5Words.PREFIX) -> resolveWord(cardId)
        cardId.startsWith(N5Sentences.PREFIX) -> resolveSentence(cardId)
        cardId.startsWith(N5Kanji.PREFIX) -> resolveKanji(cardId, kanji)
        else -> resolveKana(cardId, unitMap)
    }

    private fun resolveWord(cardId: String): RecordTuple {
        val w = N5Words.wordForCardId(cardId)
        return RecordTuple(
            "word", w?.write ?: cardId, w?.kana ?: "", w?.romaji ?: "", w?.write ?: "",
        )
    }

    private fun resolveSentence(cardId: String): RecordTuple {
        val s = N5Sentences.sentenceForCardId(cardId)
        return RecordTuple(
            "sentence", s?.write ?: cardId, s?.kana ?: "", s?.romaji ?: "", s?.write ?: "",
        )
    }

    private fun resolveKanji(cardId: String, kanji: List<KanjiUnit>): RecordTuple {
        val k = N5Kanji.kanjiForCardId(cardId, kanji)
        val reading = "${k?.on ?: ""} / ${k?.kun ?: ""}".trim()
        return RecordTuple("kanji", k?.char ?: cardId, reading, "", k?.char ?: "")
    }

    private fun resolveKana(cardId: String, unitMap: Map<String, KanaUnit>): RecordTuple {
        val u = unitMap[cardId.substringBeforeLast(':')]
        return RecordTuple("kana", u?.ch ?: cardId, u?.ch ?: "", u?.romaji ?: "", "")
    }

    private data class RecordTuple(
        val kind: String,
        val item: String,
        val kana: String,
        val romaji: String,
        val write: String,
    )
}
