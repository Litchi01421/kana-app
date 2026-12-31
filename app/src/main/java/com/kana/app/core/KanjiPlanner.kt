package com.kana.app.core

/**
 * 汉字会话编排（确定性纯函数，v3.8.0）。
 * 与 [WordPlanner] 同构：到期优先、新卡补足、干扰项互不相同；同输入同输出，便于单测与中断恢复。
 * 进度存于现有 [card_state]，cardId 见 [N5Kanji.cardId]。
 */
object KanjiPlanner {

    fun plan(
        kanji: List<KanjiUnit>,
        states: Map<String, CardState>,
        now: Long,
        size: Int = 8,
        newLimit: Int = 6,
    ): List<KanjiUnit> {
        val due = kanji.filter { states[N5Kanji.cardId(it)]?.let { s -> s.dueAt <= now } == true }
            .sortedWith(compareBy({ states[N5Kanji.cardId(it)]?.dueAt ?: Long.MAX_VALUE }, { it.id }))
        val fresh = kanji.filter { !states.containsKey(N5Kanji.cardId(it)) }

        val reviewCount = minOf(size * 4 / 5, due.size)
        val newCount = minOf(size - reviewCount, newLimit, fresh.size)

        val out = ArrayList<KanjiUnit>(size)
        out += due.take(reviewCount)
        out += fresh.take(newCount)
        if (out.size < size) {
            val used = out.map { it.id }.toSet()
            kanji.filter { it.id !in used }.take(size - out.size).let { out += it }
        }
        return out
    }

    fun learnedCount(kanji: List<KanjiUnit>, states: Map<String, CardState>): Int =
        kanji.count { states.containsKey(N5Kanji.cardId(it)) }

    fun masteredCount(kanji: List<KanjiUnit>, states: Map<String, CardState>, now: Long): Int =
        kanji.count { Fsrs.mastered(states[N5Kanji.cardId(it)], now) }
}
