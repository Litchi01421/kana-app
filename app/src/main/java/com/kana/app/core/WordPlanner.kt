package com.kana.app.core

/**
 * 单词会话编排（确定性纯函数，v3.7.0）。
 *
 * 与假名会话同构：到期优先、新卡补足、干扰项互不相同；同输入同输出，便于单测与中断恢复。
 * 单词进度存于现有 [card_state]，cardId 见 [N5Words.cardId]。
 */
object WordPlanner {

    /**
     * 选取本次单词会话的词序。
     * @param states 现有卡片状态（含单词卡 `w:<id>:RECOG`）
     * @param now 当前时间戳
     * @param size 目标卡数
     * @param newLimit 新卡上限
     */
    fun plan(
        words: List<N5Word>,
        states: Map<String, CardState>,
        now: Long,
        size: Int = 8,
        newLimit: Int = 6,
    ): List<N5Word> {
        val due = words.filter { states[N5Words.cardId(it)]?.let { s -> s.dueAt <= now } == true }
            .sortedWith(compareBy({ states[N5Words.cardId(it)]?.dueAt ?: Long.MAX_VALUE }, { it.id }))
        val fresh = words.filter { !states.containsKey(N5Words.cardId(it)) }

        val reviewCount = minOf(size * 4 / 5, due.size)
        val newCount = minOf(size - reviewCount, newLimit, fresh.size)

        val out = ArrayList<N5Word>(size)
        out += due.take(reviewCount)
        out += fresh.take(newCount)
        // 到期/新卡不足时，用其余词补齐到 size（已学且未到期的词可作为巩固复习）
        if (out.size < size) {
            val used = out.map { it.id }.toSet()
            words.filter { it.id !in used }.take(size - out.size).let { out += it }
        }
        return out
    }

    /**
     * 四选一干扰项：优先同类词，不足再按顺序补齐；返回含正确词在内的 count 个，稳定打散。
     * 干扰项与正确词 id 互不相同。
     */
    fun options(word: N5Word, words: List<N5Word>, count: Int = 4): List<N5Word> {
        val sameCategory = words.filter { it.category == word.category && it.id != word.id }
        val others = words.filter { it.category != word.category && it.id != word.id }
        val picked = LinkedHashMap<String, N5Word>()
        (sameCategory + others).forEach { if (picked.size < count - 1) picked.putIfAbsent(it.id, it) }
        val list = picked.values.toMutableList()
        list.add(word)
        return list.sortedBy { it.id.hashCode() * 31 + 7 }
    }

    /** 单词已学（存在状态卡）数量 */
    fun learnedCount(words: List<N5Word>, states: Map<String, CardState>): Int =
        words.count { states.containsKey(N5Words.cardId(it)) }

    /** 单词精熟数量：稳定性 ≥ 21 天且未到期（口径与假名掌握度一致） */
    fun masteredCount(words: List<N5Word>, states: Map<String, CardState>, now: Long): Int =
        words.count { Fsrs.mastered(states[N5Words.cardId(it)], now) }
}
