package com.kana.app.core

/**
 * 三通道掌握度（v3.5.0）：认读（RECOG）/ 听辨（AUDIO）/ 书写（WRITE）分开统计。
 *
 * 数据全部来自已有的 review_log（skill 列）与 card_state（cardId 的 ":SKILL" 后缀），
 * **不需要改表结构 / DB_VERSION / 备份 schema**。
 *
 * 口径（全部确定性纯函数）：
 * - [summaries]：每条通道的作答次数、答对次数、正确率、精熟数（[Fsrs.mastered]）与该通道练过的假名数；
 * - [rowWeaknesses]：每一行（あ行 / か行…）里准确率最低的通道；该行每条通道都不到 [MIN_ATTEMPTS] 次作答时不上榜；
 * - [weakestEntries]：跨通道最弱的 [WEAK_LIMIT] 个「假名 × 通道」机会点（正确率升序，样本多优先，再按 id 保证确定性）；
 * - 少于 [MIN_ATTEMPTS] 次作答的不参与排名，避免 1 次偶然错误上榜。
 */
object ChannelMastery {
    /** 展示顺序：认读 → 听辨 → 书写 */
    val CHANNELS = listOf(Skill.RECOG, Skill.AUDIO, Skill.WRITE)

    const val MIN_ATTEMPTS = 3
    const val WEAK_LIMIT = 5
    const val ROW_LIMIT = 10

    data class ChannelSummary(
        val skill: Skill,
        val attempts: Int,
        val correct: Int,
        val mastered: Int,
        val measured: Int,
    ) {
        val accuracyPercent: Int? get() = if (attempts == 0) null else correct * 100 / attempts
    }

    /** 一行的弱项：哪条通道最弱（[skill] / [accuracyPercent] 为 null 表示这一行还没有足够的作答样本） */
    data class RowWeakness(
        val row: String,
        val skill: Skill?,
        val accuracyPercent: Int?,
        val attempts: Int,
    )

    data class WeakEntry(
        val unitId: String,
        val ch: String,
        val skill: Skill,
        val attempts: Int,
        val correct: Int,
    ) {
        val accuracyPercent: Int get() = correct * 100 / attempts
        val cardId: String get() = cardIdOf(unitId, skill)
    }

    data class Report(
        val summaries: List<ChannelSummary>,
        val rowWeak: List<RowWeakness>,
        val weakest: List<WeakEntry>,
    )

    fun report(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        logs: List<WrongDrill.Log>,
        now: Long,
        minAttempts: Int = MIN_ATTEMPTS,
        limit: Int = WEAK_LIMIT,
    ): Report = Report(
        summaries = summaries(units, states, logs, now),
        rowWeak = rowWeaknesses(units, logs, minAttempts),
        weakest = weakestEntries(units, logs, minAttempts, limit),
    )

    fun summaries(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        logs: List<WrongDrill.Log>,
        now: Long,
    ): List<ChannelSummary> {
        val unitIds = units.map { it.id }.toSet()
        return CHANNELS.map { skill ->
            val rows = logs.filter { it.skill == skill && it.cardId.substringBeforeLast(':') in unitIds }
            val measured = rows.map { it.cardId.substringBeforeLast(':') }.distinct().size
            val mastered = units.count { Fsrs.mastered(states[cardIdOf(it.id, skill)], now, LearnPolicy.MASTERY_DAYS) }
            ChannelSummary(skill, rows.size, rows.count { it.correct }, mastered, measured)
        }
    }

    fun rowWeaknesses(
        units: List<KanaUnit>,
        logs: List<WrongDrill.Log>,
        minAttempts: Int = MIN_ATTEMPTS,
        limit: Int = ROW_LIMIT,
    ): List<RowWeakness> {
        if (limit <= 0) return emptyList()
        val unitRow = units.associate { it.id to it.row }
        val order = units.map { it.row }.distinct()
        val attempts = HashMap<String, IntArray>()
        val correct = HashMap<String, IntArray>()
        for (l in logs) {
            val row = unitRow[l.cardId.substringBeforeLast(':')] ?: continue
            val idx = CHANNELS.indexOf(l.skill)
            if (idx < 0) continue
            attempts.getOrPut(row) { IntArray(CHANNELS.size) }[idx]++
            if (l.correct) correct.getOrPut(row) { IntArray(CHANNELS.size) }[idx]++
        }
        val out = ArrayList<RowWeakness>()
        for (row in order) {
            val a = attempts[row] ?: continue
            val c = correct[row] ?: IntArray(CHANNELS.size)
            var bestIdx = -1
            var bestMilli = Int.MAX_VALUE
            var bestAttempts = 0
            for (i in CHANNELS.indices) {
                if (a[i] < minAttempts) continue
                val milli = c[i] * 1000 / a[i]
                // 准确率最低者胜；相同准确率时样本多的优先；再相同按 CHANNELS 顺序
                if (milli < bestMilli || (milli == bestMilli && a[i] > bestAttempts)) {
                    bestMilli = milli
                    bestIdx = i
                    bestAttempts = a[i]
                }
            }
            if (bestIdx >= 0) {
                out += RowWeakness(row, CHANNELS[bestIdx], bestMilli / 10, bestAttempts)
                if (out.size >= limit) break
            }
        }
        return out
    }

    fun weakestEntries(
        units: List<KanaUnit>,
        logs: List<WrongDrill.Log>,
        minAttempts: Int = MIN_ATTEMPTS,
        limit: Int = WEAK_LIMIT,
    ): List<WeakEntry> {
        if (limit <= 0) return emptyList()
        val unitById = units.associateBy { it.id }
        val byCard = HashMap<String, IntArray>()
        for (l in logs) {
            val uid = l.cardId.substringBeforeLast(':')
            if (uid !in unitById) continue
            if (CHANNELS.indexOf(l.skill) < 0) continue
            if (runCatching { Skill.valueOf(l.cardId.substringAfterLast(':')) }.getOrNull() != l.skill) continue
            val arr = byCard.getOrPut(l.cardId) { IntArray(2) }
            arr[0]++
            if (l.correct) arr[1]++
        }
        return byCard.entries
            .filter { it.value[0] >= minAttempts }
            .map { (cid, v) ->
                val uid = cid.substringBeforeLast(':')
                WeakEntry(uid, unitById.getValue(uid).ch, Skill.valueOf(cid.substringAfterLast(':')), v[0], v[1])
            }
            .sortedWith(
                compareBy<WeakEntry> { it.correct * 1000 / it.attempts }
                    .thenByDescending { it.attempts }
                    .thenBy { it.unitId }
                    .thenBy { it.skill.ordinal },
            )
            .take(limit)
    }

    /** 最弱项 → 专项会话卡片（由调用方以 `persistFsrs = false` 运行，不改卡片状态与今日正确率） */
    fun drillCards(weakest: List<WeakEntry>): List<Card> =
        weakest.distinctBy { it.cardId }.map { Card(it.cardId, it.unitId, it.skill, isNew = false) }
}
