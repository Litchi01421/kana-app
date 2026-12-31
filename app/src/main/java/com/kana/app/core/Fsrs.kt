package com.kana.app.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * FSRS 引擎（纯函数，无 Android 依赖）。
 *
 * 公式与参数说明：
 * - 可提取性 R(t,S) = (1 + 19/81 · t/S)^(-0.5)，t 为距上次复习天数；
 * - 初始稳定性 S0 取 W[rating-1]，初始难度 D0 = W[4] - (rating-3)·W[5]；
 * - 成功后 S' = S·(1 + e^W8·(11-D)·S^(-W9)·(e^(W10·(1-R)) - 1))，评分=困难时乘 W15 惩罚；
 * - 遗忘后 S' = W11·D^(-W12)·((S+1)^W13 - 1)·e^(W14·(1-R))；
 * - 难度回归 D' = D - W6·(rating-3)，再向 D0(EASY) 回归：D'' = W7·D0(4) + (1-W7)·D'。
 *
 * 参数为社区默认初值（演示基线），正式版应在单用户复习事件 ≥ 1 万条后由离线拟合替换（ADR-004）。
 * 目标保持率固定 0.9：此时复习间隔 ≈ S（天）。
 */
object Fsrs {

    const val TARGET_RETENTION = 0.9
    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** FSRS-4.5 社区默认参数（17 个） */
    val W = doubleArrayOf(
        0.4, 0.6, 2.4, 5.8,      // W0..W3  初始稳定性
        4.93, 0.94,              // W4..W5  初始难度 / 难度斜率
        0.86, 0.01,              // W6..W7  难度更新 / 均值回归
        1.49, 0.14, 0.94,        // W8..W10 成功回忆的稳定性增长
        2.18, 0.05, 0.34, 1.26,  // W11..W14 遗忘后的稳定性
        0.29, 2.61,              // W15..W16 困难惩罚 / 简单奖励
        0.92                     // W17 保留位（区间映射系数）
    )

    fun retrievability(elapsedDays: Double, s: Double): Double {
        if (s <= 0.0) return 0.0
        val t = max(elapsedDays, 0.0)
        return (1.0 + 19.0 / 81.0 * t / s).pow(-0.5)
    }

    fun initialDifficulty(rating: Rating): Double =
        (W[4] - (rating.v - 3).toDouble() * W[5]).coerceIn(1.0, 10.0)

    fun initialStability(rating: Rating): Double = W[rating.v - 1].coerceIn(0.05, 3650.0)

    /** 目标保持率 → 间隔系数（R=0.9 → 1.0；R=0.95 → ≈0.46；R=0.85 → ≈1.64） */
    fun retentionFactor(retention: Double): Double {
        val r = retention.coerceIn(0.7, 0.99)
        return (r.pow(-2.0) - 1.0) * 81.0 / 19.0
    }

    /** 首次学习 */
    fun firstReview(rating: Rating, now: Long, cardId: String, retention: Double = TARGET_RETENTION): Scheduled {
        val s = initialStability(rating)
        val d = initialDifficulty(rating)
        val interval = intervalOf(s, rating, cardId, 0, retention)
        return Scheduled(d, s, dueAt(now, rating, interval), interval)
    }

    /** 到期复习 */
    fun review(state: CardState, rating: Rating, now: Long, retention: Double = TARGET_RETENTION): Scheduled {
        val last = if (state.lastReviewedAt > 0L) state.lastReviewedAt else now
        val elapsedDays = max(0.0, (now - last) / DAY_MS.toDouble())
        val r = retrievability(elapsedDays, state.s)
        val dPrev = state.d.coerceIn(1.0, 10.0)

        val sNew: Double = if (rating == Rating.AGAIN) {
            W[11] * dPrev.pow(-W[12]) * ((state.s + 1.0).pow(W[13]) - 1.0) *
                Math.exp(W[14] * (1.0 - r))
        } else {
            val hardPenalty = if (rating == Rating.HARD) W[15] else 1.0
            state.s * (1.0 + Math.exp(W[8]) * (11.0 - dPrev) * state.s.pow(-W[9]) *
                (Math.exp(W[10] * (1.0 - r)) - 1.0) * hardPenalty)
        }.coerceIn(0.05, 3650.0)

        val dRaw = dPrev - W[6] * (rating.v - 3)
        val dNew = (W[7] * initialDifficulty(Rating.EASY) + (1.0 - W[7]) * dRaw).coerceIn(1.0, 10.0)

        val interval = intervalOf(sNew, rating, state.cardId.ifEmpty { "card" }, state.reps + 1, retention)
        return Scheduled(dNew, sNew, dueAt(now, rating, interval), interval)
    }

    /**
     * 复习间隔（天）。
     * 目标保持率 0.9 且 R=(1+19/81·t/S)^-0.5 ⇒ t ≈ 0.9515·S，取 S·W17 作为映射系数；
     * 叠加 ±4% 的确定性抖动（由 cardId 哈希决定），避免全库同日到期。
     */
    fun intervalOf(
        s: Double,
        rating: Rating,
        cardId: String,
        reps: Int,
        retention: Double = TARGET_RETENTION,
    ): Double {
        var base = s * W[17] * retentionFactor(retention) * if (rating == Rating.EASY) 1.10 else 1.0
        val jitterSeed = abs((cardId.hashCode() * 31 + reps * 17)) % 100
        val jitter = 0.96 + 0.08 * (jitterSeed / 100.0)
        base *= jitter
        return when (rating) {
            Rating.AGAIN -> 10.0 / (24.0 * 60.0)     // 失败 → 10 分钟后重学
            else -> base.coerceIn(1.0, 365.0)
        }
    }

    private fun dueAt(now: Long, rating: Rating, intervalDays: Double): Long {
        return if (rating == Rating.AGAIN) now + 10L * 60L * 1000L
        else now + (intervalDays * DAY_MS).roundToLong()
    }

    /** 掌握度：稳定性 ≥ 21 天视为「已掌握」（入门阶段口径，可在设置中调整） */
    fun mastered(state: CardState?, now: Long = System.currentTimeMillis(), thresholdDays: Double = 21.0): Boolean {
        val s = state?.s ?: return false
        return s >= thresholdDays && !isDueSoon(state, now)
    }

    fun isDueSoon(state: CardState?, now: Long, windowMs: Long = 10L * 60L * 1000L): Boolean {
        if (state == null) return false
        return state.dueAt - now <= windowMs
    }

    fun clampDays(v: Double, lo: Double = 0.05, hi: Double = 3650.0) = min(max(v, lo), hi)
}
