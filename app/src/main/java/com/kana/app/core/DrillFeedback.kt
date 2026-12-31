package com.kana.app.core

import java.time.Instant
import java.time.ZoneId

/**
 * 错题专项作答的 FSRS 反馈（v4.4.0）。
 *
 * 边界（与普通复习会话区分开）：
 * - 只对**答错**（[Rating.AGAIN]）生效；答对不在专项里抬升稳定性，避免虚高；
 * - 结果只更新 `card_state`（弱项更早回来），**绝不写 `review_log`**：
 *   今日正确率 / 连续天数 / 自适应新卡量的统计口径保持不变；
 * - 同一日历日（按 [zone] 时区）内重复答错不重复打压（幂等）；
 * - 已精熟的卡不再被专项打压。
 *
 * 纯函数、无 Android 依赖；落库由调用方（Repo.upsert）完成，本对象不触碰数据库。
 */
object DrillFeedback {

    /**
     * 计算专项答错后的新卡片状态。
     * @return 应写入 `card_state` 的新状态；返回 null 表示本次不作状态变更（答对 / 同日重复 / 已精熟）。
     */
    fun apply(
        state: CardState?,
        cardId: String,
        rating: Rating,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): CardState? {
        val reusable = state == null ||
            (!sameCalendarDay(state.lastReviewedAt, now, zone) && !Fsrs.mastered(state, now))
        if (rating != Rating.AGAIN || !reusable) return null
        val scheduled = if (state == null) Fsrs.firstReview(rating, now, cardId) else Fsrs.review(state, rating, now)
        return CardState(
            cardId = cardId,
            d = scheduled.d,
            s = scheduled.s,
            dueAt = scheduled.dueAt,
            reps = (state?.reps ?: 0) + 1,
            lapses = (state?.lapses ?: 0) + 1,
            lastRating = rating.v,
            lastReviewedAt = now,
        )
    }

    private fun sameCalendarDay(a: Long, b: Long, zone: ZoneId): Boolean {
        if (a <= 0L) return false
        return Instant.ofEpochMilli(a).atZone(zone).toLocalDate() ==
            Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
    }
}
