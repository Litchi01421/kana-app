package com.kana.app.core

/**
 * 会话编排 v2（替代 SessionBuilder.build 的生产路径；旧实现保留为回归基线）。
 *
 * 相比 v1 的五处升级：
 * 1. 热身（warm-up）：首卡固定为「最容易的到期卡」（S 最大），用一次必成功的提取开场降低启动阻力。
 * 2. 精熟闸门（mastery gate）：清音精熟 < 24 个时，浊音/半浊音不出新卡，避免「半会」堆积。
 * 3. 自适应新卡量：按近 20 次正确率在 [3,6] 区间调整，把正确率维持在 0.80~0.90 的合意困难带。
 * 4. 交错约束（interleaving）：同单元两卡不相邻；同一技能不连续 3 张。
 * 5. 时长约束：单节 ≤ min(20 张, 6 分钟)，按 18 s/卡估算。
 *
 * v3.5.0 听辨通道（Skill.AUDIO，「听音选假名」）：
 * 6. 只考「已经认读过的字」（存在 RECOG 状态、尚无 AUDIO 状态），不占新字名额（不消耗 newLimit）；
 * 7. 每节配额 ≤ 容量 ÷ 4 且 ≤ [AUDIO_MAX_PER_SESSION]，优先消耗到期的 AUDIO 卡，不足再补新 AUDIO 卡；
 * 8. 不计入精熟闸门与精熟计数（countMastered 只看认读 + 书写），不稀释老用户的进度口径；
 * 9. 听辨卡每 5 张基础卡后插 1 张（热身仍在首位），并沿用「同单元不相邻 / 同技能不连三张」的交换收尾。
 *
 * 全部规则确定性：同输入同输出，可被单元测试断言，也支持中断恢复重算。
 */
object SessionPlanner {

    /** 基础双通道（认读 + 书写）：闸门 / 精熟计数 / 首页进度的口径 */
    private val SKILLS = listOf(Skill.RECOG, Skill.WRITE)

    /** 听辨（AUDIO）单节上限：容量 20 时按 1/4 = 5，再被 4 压住 → 最多 4 张（≤20%） */
    const val AUDIO_MAX_PER_SESSION = 4
    const val AUDIO_QUOTA_DIVISOR = 4

    enum class Focus { WARMUP, REVIEW, BALANCED, NEW }

    /** @property audio 本节听辨（AUDIO）卡数（v3.5.0）；review 已包含听辨卡（它们都是已学字的复习） */
    data class Mix(val review: Int, val fresh: Int, val gatedUnits: Int, val audio: Int = 0)

    data class Plan(
        val cards: List<Card>,
        val mix: Mix,
        val focus: Focus,
        val note: String,
        val newRemaining: Int,
    ) {
        val minutes: Float get() = LearningScience.estimatedMinutes(cards.size)
        val isEmpty: Boolean get() = cards.isEmpty()
    }

    fun plan(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        now: Long,
        newLimit: Int,
        reviewLimit: Int,
        size: Int = 20,
        recentAccuracy: Double = 0.85,
    ): Plan {
        val unitById = units.associateBy { it.id }

        // ---------- 到期队列（认读/书写 与 听辨 分池：听辨有独立配额） ----------
        val allDue = states.values.filter { it.dueAt <= now && unitById[it.cardId.substringBeforeLast(':')] != null }
            .sortedWith(compareBy({ it.dueAt }, { it.cardId }))
            .mapNotNull { st ->
                val skill = runCatching { Skill.valueOf(st.cardId.substringAfterLast(':')) }.getOrNull() ?: return@mapNotNull null
                Card(st.cardId, st.cardId.substringBeforeLast(':'), skill, isNew = false)
            }
        val due = allDue.filter { it.skill != Skill.AUDIO }
        val dueAudio = allDue.filter { it.skill == Skill.AUDIO }

        // ---------- 精熟闸门（只看认读 + 书写；听辨不参与） ----------
        val masteredClear = countMastered(units, states, now, group = "basic")
        val gateOpen = masteredClear >= LearnPolicy.CLEAR_GATE

        // ---------- 新卡队列 ----------
        val fresh = ArrayList<Card>()
        var gated = 0
        for (u in units) {
            if (u.group != "basic" && !gateOpen) {
                if (!states.containsKey(cardIdOf(u.id, Skill.RECOG)) || !states.containsKey(cardIdOf(u.id, Skill.WRITE))) {
                    gated++
                }
                continue
            }
            for (s in SKILLS) {
                val cid = cardIdOf(u.id, s)
                if (states.containsKey(cid)) continue
                fresh += Card(cid, u.id, s, isNew = true)
            }
        }

        // ---------- 听辨队列（v3.5.0）：只考已经认读过的字；没有任何认读记录的新用户不出听力题 ----------
        val freshAudio = units.asSequence()
            .filter { states.containsKey(cardIdOf(it.id, Skill.RECOG)) && !states.containsKey(cardIdOf(it.id, Skill.AUDIO)) }
            .map { Card(cardIdOf(it.id, Skill.AUDIO), it.id, Skill.AUDIO, isNew = true) }
            .toList()

        // ---------- 配比 ----------
        val adaptiveNew = LearningScience.adaptiveNewLimit(newLimit, recentAccuracy)
        val capacity = capacityFor(size)
        val audioQuota = minOf(capacity / AUDIO_QUOTA_DIVISOR, AUDIO_MAX_PER_SESSION)
        val audioPicked = if (audioQuota <= 0) emptyList() else {
            val dueTaken = dueAudio.take(audioQuota)
            dueTaken + freshAudio.take(audioQuota - dueTaken.size)
        }
        val baseCapacity = capacity - audioPicked.size
        val reviewCount = minOf(baseCapacity * 4 / 5, reviewLimit.coerceAtLeast(0), due.size)
        val freshCount = minOf(adaptiveNew, LearnPolicy.NEW_PER_SESSION_MAX, baseCapacity - reviewCount, fresh.size)

        // ---------- 热身 ----------
        val warmOrder = due.sortedByDescending { states[it.cardId]?.s ?: 0.0 }
        val warmup = warmOrder.firstOrNull()

        // ---------- 交错排列 ----------
        val rq = ArrayDeque(due.filter { it.cardId != warmup?.cardId }.take(maxOf(reviewCount - 1, 0)))
        val nq = ArrayDeque(fresh.take(freshCount))

        val out = ArrayList<Card>(capacity)
        warmup?.let { out += it }

        var newPlaced = 0
        var slot = 0
        while (out.size < baseCapacity && (rq.isNotEmpty() || nq.isNotEmpty())) {
            // 每 5 张插 1 张新卡，且新卡不排在首位（首位留给热身）
            val preferNew = out.isNotEmpty() && slot % 5 == 4 && newPlaced < freshCount
            val pick = when {
                preferNew && nq.isNotEmpty() -> nq.removeFirst().also { newPlaced++ }
                rq.isNotEmpty() -> rq.removeFirst()
                nq.isNotEmpty() -> nq.removeFirst().also { newPlaced++ }
                else -> break
            }
            if (out.isNotEmpty() && out.last().unitId == pick.unitId) {
                val alt = if (nq.isNotEmpty()) nq else rq
                if (alt.isNotEmpty()) {
                    val other = alt.removeFirst()
                    if (other.unitId != out.last().unitId) {
                        out += other
                        out += pick
                        slot++
                        continue
                    }
                    alt.addFirst(other)
                }
            }
            out += pick
            slot++
        }

        // ---------- 听辨卡插位（v3.5.0）：均匀插进基础卡之间（第 k 张听辨卡放在第 floor(k*(base+1)/(audio+1)) 张基础卡之后） ----------
        // 热身（首位）仍是基础卡；基础卡充足时听辨卡彼此不相邻，不足时收尾交给下面的「同技能不连三张」交换
        if (audioPicked.isNotEmpty()) {
            val baseCount = out.size
            val merged = ArrayList<Card>(capacity)
            var nextAudio = 0
            for ((idx, c) in out.withIndex()) {
                merged += c
                while (nextAudio < audioPicked.size &&
                    (idx + 1) >= ((nextAudio + 1) * (baseCount + 1)) / (audioPicked.size + 1)
                ) {
                    merged += audioPicked[nextAudio]
                    nextAudio++
                }
            }
            while (nextAudio < audioPicked.size) merged += audioPicked[nextAudio++]
            out.clear()
            out.addAll(merged)
        }

        // 同一技能不连续 3 张：与后一张交换
        var i = 0
        while (i + 2 < out.size) {
            if (out[i].skill == out[i + 1].skill && out[i].skill == out[i + 2].skill) {
                var j = -1
                for (k in i + 3 until out.size) {
                    if (out[k].skill != out[i].skill) {
                        j = k
                        break
                    }
                }
                if (j > 0) {
                    val tmp = out[i + 2]
                    out[i + 2] = out[j]
                    out[j] = tmp
                }
            }
            i++
        }

        // 收尾：把仍相邻的同单元卡与后面的异单元卡交换（队列尾部容易残留）
        for (i in 1 until out.size) {
            if (out[i].unitId != out[i - 1].unitId) continue
            var j = -1
            for (k in i + 1 until out.size) {
                val nextOk = (k + 1 >= out.size) || out[k + 1].unitId != out[i - 1].unitId
                if (out[k].unitId != out[i - 1].unitId && nextOk) {
                    j = k
                    break
                }
            }
            if (j > 0) {
                val tmp = out[i]
                out[i] = out[j]
                out[j] = tmp
            }
        }

        // 听辨卡（无论到期还是新 AUDIO）都算「已学字的复习」：不计入新字名额，也不进 mix.fresh
        val freshUsed = out.count { it.isNew && it.skill != Skill.AUDIO }
        val audioUsed = out.count { it.skill == Skill.AUDIO }
        val reviewUsed = out.size - freshUsed
        val focus = when {
            out.isEmpty() -> Focus.BALANCED
            warmup != null && reviewUsed >= capacity - 1 -> Focus.REVIEW
            freshUsed > reviewUsed -> Focus.NEW
            else -> Focus.BALANCED
        }
        val note = when {
            out.isEmpty() -> "今天没有到期的卡片，去五十音图里翻翻新字"
            !gateOpen && gated > 0 -> "清音精熟 $masteredClear/${LearnPolicy.CLEAR_GATE} 后解锁浊音"
            freshUsed == 0 && rq.isNotEmpty() -> "今天先把到期卡清完"
            else -> "复习 $reviewUsed · 新卡 $freshUsed"
        }
        return Plan(
            cards = out,
            mix = Mix(reviewUsed, freshUsed, gated, audioUsed),
            focus = focus,
            note = note,
            newRemaining = (fresh.size - freshUsed).coerceAtLeast(0),
        )
    }

    /** 首页「今日任务」快照（沿用 v1 口径：按技能卡计数） */
    fun snapshot(units: List<KanaUnit>, states: Map<String, CardState>, now: Long): SessionBuilder.Snapshot =
        SessionBuilder.snapshot(units, states, now)

    private fun capacityFor(size: Int): Int {
        val byTime = (LearnPolicy.SESSION_MINUTES.toFloat() * 60f / LearnPolicy.SECONDS_PER_CARD).toInt()
        return minOf(size, maxOf(byTime, 6))
    }

    /** 精熟单元数：认读与书写两张卡都精熟才算（v3.5.0 起听辨卡不参与此口径，保持老用户进度不变） */
    fun countMastered(units: List<KanaUnit>, states: Map<String, CardState>, now: Long, group: String? = null): Int {
        var n = 0
        for (u in units) {
            if (group != null && u.group != group) continue
            var all = true
            for (s in SKILLS) {
                val st = states[cardIdOf(u.id, s)]
                if (st == null || !Fsrs.mastered(st, now, LearnPolicy.MASTERY_DAYS)) {
                    all = false
                    break
                }
            }
            if (all) n++
        }
        return n
    }
}
