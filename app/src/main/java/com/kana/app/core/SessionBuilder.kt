package com.kana.app.core

/**
 * 会话生成（确定性）：同输入必得同输出，便于「中断恢复」与单元测试复现。
 * 规则见架构 5.6：复习:新卡 ≈ 4:1，交错排列，避免同单元的两种技能相邻。
 */
object SessionBuilder {

    private val SKILLS = listOf(Skill.RECOG, Skill.WRITE)

    fun build(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        now: Long,
        newLimit: Int,
        reviewLimit: Int,
        size: Int = 20,
    ): List<Card> {
        val unitById = units.associateBy { it.id }

        val due = mutableListOf<Card>()
        for ((cardId, st) in states) {
            if (st.dueAt > now) continue
            val unitId = cardId.substringBeforeLast(':')
            val skillName = cardId.substringAfterLast(':')
            val skill = runCatching { Skill.valueOf(skillName) }.getOrNull() ?: continue
            if (unitById[unitId] == null) continue
            due += Card(cardId, unitId, skill, isNew = false)
        }
        due.sortWith(compareBy({ states[it.cardId]?.dueAt ?: Long.MAX_VALUE }, { it.cardId }))

        val fresh = mutableListOf<Card>()
        for (u in units) {
            for (s in SKILLS) {
                val cid = cardIdOf(u.id, s)
                if (states.containsKey(cid)) continue
                fresh += Card(cid, u.id, s, isNew = true)
            }
        }

        // 复习优先占 4/5；复习不足时用新卡补足（首日无到期卡时即为新卡上限一张一节）
        val reviewCount = minOf(size * 4 / 5, reviewLimit.coerceAtLeast(0), due.size)
        val newCount = minOf(size - reviewCount, newLimit.coerceAtLeast(0), fresh.size)

        val rq = ArrayDeque(due.take(reviewCount))
        val nq = ArrayDeque(fresh.take(newCount))

        val out = mutableListOf<Card>()
        var slot = 0
        while (out.size < size && (rq.isNotEmpty() || nq.isNotEmpty())) {
            val preferNew = slot % 5 == 4
            val pick = when {
                preferNew && nq.isNotEmpty() -> nq.removeFirst()
                rq.isNotEmpty() -> rq.removeFirst()
                nq.isNotEmpty() -> nq.removeFirst()
                else -> break
            }
            if (out.isNotEmpty() && out.last().unitId == pick.unitId) {
                val alt = if (nq.isNotEmpty()) nq else rq
                if (alt.isNotEmpty()) {
                    val other = alt.removeFirst()
                    if (other.unitId != out.last().unitId) {
                        out.add(other)
                        out.add(pick)
                        slot++
                        continue
                    }
                    alt.addFirst(other)
                }
            }
            out.add(pick)
            slot++
        }
        return out
    }

    /** 首页「今日任务」统计 */
    fun snapshot(
        units: List<KanaUnit>,
        states: Map<String, CardState>,
        now: Long,
    ): Snapshot {
        var due = 0
        var learned = 0
        var mastered = 0
        for (u in units) {
            for (s in SKILLS) {
                val st = states[cardIdOf(u.id, s)]
                if (st == null) continue
                learned++
                if (st.dueAt <= now) due++
                if (Fsrs.mastered(st, now)) mastered++
            }
        }
        val total = units.size * SKILLS.size
        val newAvailable = total - learned
        return Snapshot(due = due, newAvailable = newAvailable, learned = learned, mastered = mastered, total = total)
    }

    data class Snapshot(val due: Int, val newAvailable: Int, val learned: Int, val mastered: Int, val total: Int) {
        val progress: Float get() = if (total == 0) 0f else learned.toFloat() / total
    }

    /**
     * 选择题干扰项：优先取形近字（内容包内的 IoU 最近邻），不足则按顺序补齐。
     * @param distinctRomaji v3.5.0 听音选假名（AUDIO）传 true：选项不能出现同音字（お/を、じ/ぢ、ず/づ），
     *   否则「听到 o 选お还是を」无解；认读卡（RECOG）保持 false 不改变既有行为。
     */
    fun options(unit: KanaUnit, units: List<KanaUnit>, count: Int = 4, distinctRomaji: Boolean = false): List<KanaUnit> {
        val byId = units.associateBy { it.id }
        val conf = unit.confusables.mapNotNull { byId[it] }
            .filter { it.romaji != unit.romaji || it.ch == unit.ch }
        val sameScript = units.filter { it.script == unit.script && it.id != unit.id }
        val picked = LinkedHashMap<String, KanaUnit>()
        conf.forEach { picked.putIfAbsent(it.id, it) }
        val pool = (conf + sameScript.sortedBy { it.id })
        for (u in pool) {
            if (picked.size >= count - 1) break
            if (u.id == unit.id) continue
            if (distinctRomaji && u.romaji == unit.romaji) continue
            picked.putIfAbsent(u.id, u)
        }
        val list = picked.values.take(count - 1).toMutableList()
        list.add(unit)
        // 稳定打散（按 ch 哈希），保证同一题两次运行顺序一致
        return list.sortedBy { it.ch.hashCode() * 31 + 7 }
    }
}
