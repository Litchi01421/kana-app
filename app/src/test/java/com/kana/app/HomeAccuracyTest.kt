package com.kana.app

import com.kana.app.ui.HomeUi
import com.kana.app.ui.todayAccuracyPercent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页「今日正确率」展示口径锁：
 * 1) 分母为 0 时必须是 null（界面显示「—」），不得编造数值；
 * 2) 有作答时必须与学习报告同源（correct * 100 / reviews）；
 * 3) HomeUi 不得再暴露 Double 型 accuracy 字段，防止有人把内部先验 0.85 重新接回 UI。
 *
 * 事故背景：真机 v0.3.2 上首页显示「85% · 6 题」，学习报告显示「100% · 6/6 题」，
 * 因为首页接了 KanaDb.recentAccuracy()，样本 <8 时返回 0.85 保守先验。
 */
class HomeAccuracyTest {

    @Test
    fun zero_reviews_shows_placeholder_not_fake_number() {
        assertNull(todayAccuracyPercent(reviews = 0, correct = 0))
    }

    @Test
    fun all_correct_today_is_100() {
        assertEquals(100, todayAccuracyPercent(reviews = 6, correct = 6))
    }

    @Test
    fun partial_today_matches_stats_screen_floor_math() {
        // 与 StatsScreen 的整数除法口径一致：5/6 = 83%
        assertEquals(83, todayAccuracyPercent(reviews = 6, correct = 5))
        assertEquals(0, todayAccuracyPercent(reviews = 6, correct = 0))
    }

    @Test
    fun home_ui_no_longer_exposes_prior_accuracy_field() {
        val names = HomeUi::class.java.declaredFields.map { it.name }
        assertFalse("HomeUi 不应再有 accuracy: Double 字段（那是内部规划先验）", names.contains("accuracy"))
        assertTrue("HomeUi 应暴露 todayAccuracy: Int?", names.contains("todayAccuracy"))
    }
}
