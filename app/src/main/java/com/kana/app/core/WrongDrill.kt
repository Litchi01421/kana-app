package com.kana.app.core

import java.time.Instant
import java.time.ZoneId

/**
 * 错题定向复现（v3.5.0）：非 FSRS 的「错题小复习」专项会话队列。
 *
 * 选取规则（确定性纯函数，同输入同输出）：
 * 1. 隔天错题：近 [LOOKBACK_DAYS] 天（含今天）、且最后一次作答在**今天之前**（隔天再练，不在同一天连罚）
 *    的作答里答错的卡；窗口内后来又答对的不再入选；
 * 2. 顽固错题（leech）：card_state.lapses ≥ [LEECH_LAPSES] 的卡（不论是否到期）；
 * 3. 已精熟（[Fsrs.mastered]）的卡不再复现；
 * 4. 排序：S 大的在前当热身（同 S 按 cardId 保证确定性），最多 [MAX_CARDS] 张。
 *
 * 易混对（内容包 unit.confusables，见 [Confusables]）不另造卡：选项由 [SessionBuilder.options] 生成时
 * 已优先放形近字，错题复现时同一题的干扰项就是它的易混伙伴。
 *
 * 专项会话按 `persistFsrs = false` 运行：不写 card_state、不写 review_log（不污染正确率 / 连续天数 / 自适应新卡量），
 * 只在 events 出站队列追加带 `drill=true` 的 ANSWER 事件留痕。
 */
object WrongDrill {
    const val MAX_CARDS = 6
    const val LOOKBACK_DAYS = 3
    const val LEECH_LAPSES = 3
    const val DAY_MS = 24L * 60 * 60 * 1000

    /** 作答流水的最小投影（来自 review_log） */
    data class Log(val cardId: String, val skill: Skill, val ts: Long, val correct: Boolean)

    fun choose(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        logs: List<Log>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        lookbackDays: Int = LOOKBACK_DAYS,
        leechLapses: Int = LEECH_LAPSES,
        max: Int = MAX_CARDS,
    ): List<Card> {
        if (max <= 0) return emptyList()
        val unitIds = units.map { it.id }.toSet()
        val since = now - lookbackDays * DAY_MS
        val todayStart = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

        // 1) 窗口内每张卡的最后一次作答（按时间升序遍历，后写覆盖前写）
        val lastInWindow = LinkedHashMap<String, Log>()
        for (l in logs.sortedWith(compareBy({ it.ts }, { it.cardId }))) {
            if (l.ts < since || l.ts > now) continue
            if (l.cardId.substringBeforeLast(':') !in unitIds) continue
            // cardId 的 "单元:技能" 结构必须自洽（脏数据 / 未知技能行直接跳过）
            if (runCatching { Skill.valueOf(l.cardId.substringAfterLast(':')) }.getOrNull() != l.skill) continue
            lastInWindow[l.cardId] = l
        }
        val candidates = LinkedHashMap<String, Card>()
        for ((cid, l) in lastInWindow) {
            if (l.correct) continue                      // 窗口内后来又答对了
            if (l.ts >= todayStart) continue             // 今天刚错的留到隔天再复现
            if (isMastered(states[cid], now)) continue
            candidates[cid] = Card(cid, cid.substringBeforeLast(':'), l.skill, isNew = false)
        }

        // 2) leech：反复遗忘的顽固错题（未精熟、单元存在）
        for (st in states.values) {
            if (st.lapses < leechLapses) continue
            val cid = st.cardId
            if (cid in candidates) continue
            val uid = cid.substringBeforeLast(':')
            if (uid !in unitIds) continue
            val skill = runCatching { Skill.valueOf(cid.substringAfterLast(':')) }.getOrNull() ?: continue
            if (isMastered(st, now)) continue
            candidates[cid] = Card(cid, uid, skill, isNew = false)
        }

        // 3) 最稳定的（S 大）先当热身；同 S 按 cardId；截断
        return candidates.values
            .sortedWith(compareByDescending<Card> { states[it.cardId]?.s ?: 0.0 }.thenBy { it.cardId })
            .take(max)
    }

    private fun isMastered(st: CardState?, now: Long): Boolean =
        st != null && Fsrs.mastered(st, now, LearnPolicy.MASTERY_DAYS)
}
