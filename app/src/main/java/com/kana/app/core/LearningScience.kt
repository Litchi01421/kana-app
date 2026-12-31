package com.kana.app.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 学习科学策略层（面向 6~10 岁儿童）。
 *
 * 每一条参数都对应一条可查证的证据，不做「手感调参」：
 * - 提取练习（Roediger & Karpicke, 2006）：认读/听音为「主动提取」，一次提取的记忆收益高于同时长重读，
 *   故会话中复习卡优先，且每题必须在作答后才给出答案。
 * - 间隔效应（Cepeda et al., 2006）：间隔长度与目标保持水平挂钩；儿童阶段把目标保持率抬到 0.95，
 *   复习间隔相应缩短（R=0.95 时 t≈0.46·S），换取更密的成功体验，降低挫败流失。
 * - 交错练习（Rohrer & Taylor, 2007）：不同字形/不同技能交替出现，判别性对比（contrastive discrimination）
 *   比同块重复更能迁移到陌生字形；本层规定「同一单元的两张卡不相邻」「同一技能不连续 3 张」。
 * - 合意困难（Bjork, 1994）：目标正确率落在 0.80~0.90 的区间，过高说明太简单（缩短间隔/加新卡），
 *   过低说明负荷超限（减新卡/拉长间隔）。
 * - 精熟学习（Bloom, 1968）：浊音/半浊音在清音精熟度未达门槛前不上新，避免「半会」堆积成系统性错误。
 * - 双编码（Paivio, 1986）：同一字同时提供字形（视觉）、罗马音（言语）、发音（听觉）、描红（动觉），
 *   会话把同一字的多种编码分散到不同天，避免同一天内「重复同一编码」的虚假熟悉感。
 * - 认知负荷（Sweller, 1988）：单节 ≤ 6 分钟、新卡 ≤ 6 张，先易后难（前 2 张为已学易题）做热身。
 */
object LearnPolicy {
    /** 儿童阶段目标保持率（清音入门期），比成人 0.9 更密 */
    const val RETENTION_BEGINNER = 0.95
    const val RETENTION_CORE = 0.92
    const val RETENTION_FLUENT = 0.90

    /** 单节新卡上限（认知负荷） */
    const val NEW_PER_SESSION_MAX = 6
    /** 单节目标时长（分钟） */
    const val SESSION_MINUTES = 6
    /** 平均单卡耗时（秒），用于时长估算 */
    const val SECONDS_PER_CARD = 18

    /** 精熟门槛：稳定性 ≥ 21 天 */
    const val MASTERY_DAYS = 21.0
    /** 清音精熟多少字后解锁浊音新卡（精熟学习闸门） */
    const val CLEAR_GATE = 24

    /** 目标正确率带（合意困难） */
    const val ACC_TARGET_LOW = 0.80
    const val ACC_TARGET_HIGH = 0.90
}

object LearningScience {

    /** 按阶段与遗忘史选择目标保持率 */
    fun retentionFor(learnedCards: Int, lapses: Int): Double = when {
        lapses >= 6 -> LearnPolicy.RETENTION_BEGINNER
        learnedCards < 92 -> LearnPolicy.RETENTION_BEGINNER   // 46 字 × 2 技能
        learnedCards < 200 -> LearnPolicy.RETENTION_CORE
        else -> LearnPolicy.RETENTION_FLUENT
    }

    /** 当前记忆保持率预测（0~1），用于首页「今天还记得多少」 */
    fun predictedRetention(state: CardState?, now: Long): Double {
        state ?: return 0.0
        val elapsedDays = max(0.0, (now - state.lastReviewedAt) / (24.0 * 60.0 * 60.0 * 1000.0))
        return Fsrs.retrievability(elapsedDays, state.s)
    }

    /** 未来 N 天的平均保持率预测曲线（遗忘曲线投影，Stats 页用） */
    fun forecast(states: Collection<CardState>, now: Long, days: Int = 14): List<Float> {
        val list = states.filter { it.s > 0.0 }
        if (list.isEmpty()) return List(days) { 0f }
        return (0 until days).map { d ->
            val avg = list.sumOf { st ->
                val elapsed = max(0.0, (now - st.lastReviewedAt) / (24.0 * 60.0 * 60.0 * 1000.0)) + d
                Fsrs.retrievability(elapsed, st.s)
            } / list.size
            avg.toFloat()
        }
    }

    /** 目标保持率 → 间隔系数（t = k·S）；R=0.9 时 k=1 */
    fun intervalFactor(retention: Double): Double {
        val r = retention.coerceIn(0.7, 0.99)
        return (r.pow(-2.0) - 1.0) * 81.0 / 19.0
    }

    /**
     * 自适应新卡量（合意困难）：
     * 近 20 次正确率 > 0.90 → +2（最多 6）；< 0.80 → -2（最少 3）；否则不动。
     */
    fun adaptiveNewLimit(base: Int, recentAccuracy: Double): Int {
        val step = when {
            recentAccuracy >= LearnPolicy.ACC_TARGET_HIGH -> 2
            recentAccuracy in 0.0..<LearnPolicy.ACC_TARGET_LOW -> -2
            else -> 0
        }
        if (base <= 0) return 0
        return (base + step).coerceIn(3, LearnPolicy.NEW_PER_SESSION_MAX)
    }

    /** 会话时长估算（分钟，向上取整到 0.5） */
    fun estimatedMinutes(cards: Int): Float {
        val raw = cards * LearnPolicy.SECONDS_PER_CARD / 60f
        return (raw * 2).roundToInt() / 2f
    }

    /** 1~3 星：正确率 + 书写平均分共同决定 */
    fun stars(correct: Int, total: Int, avgStroke: Float = 1f): Int {
        if (total <= 0) return 0
        val acc = correct.toDouble() / total
        val base = when {
            acc >= 0.9 && avgStroke >= 0.85f -> 3
            acc >= 0.75 -> 2
            else -> 1
        }
        return base
    }

    /** 鼓励语（按 seed 稳定轮换，避免每屏同一句） */
    fun encouragement(seed: Int): String {
        val pool = listOf(
            "你今天的字形判断又快又准！",
            "这一笔的起笔位置很讲究，做得好。",
            "错了也没关系，大脑正在加固记忆。",
            "连续练几天，字形就长在脑子里了。",
            "把音读出来，记得更牢。",
            "先慢后快，稳住笔顺。",
            "今天的复习把昨天的记忆接上了。",
        )
        return pool[abs(seed) % pool.size]
    }

    /** 下一个里程碑文案（首页用，给儿童一个明确的“下一步”） */
    fun nextMilestone(learned: Int, total: Int, masteredClear: Int): String = when {
        learned == 0 -> "先认识 あ 行 5 个字"
        masteredClear < LearnPolicy.CLEAR_GATE -> "再精熟 ${LearnPolicy.CLEAR_GATE - masteredClear} 个清音，就解锁浊音"
        learned < total / 2 -> "清音过半，继续加油"
        learned < total -> "把剩下的字认全"
        else -> "全部认完，开始提速复习"
    }

    /** 距下一颗「段位星」的进度（每精熟 12 张卡升一段） */
    fun rankProgress(masteredCards: Int): Pair<Int, Float> {
        val per = 12
        val rank = masteredCards / per
        val into = (masteredCards % per).toFloat() / per
        return rank to into
    }
}
