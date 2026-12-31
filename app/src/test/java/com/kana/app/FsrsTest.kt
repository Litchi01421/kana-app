package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.Fsrs
import com.kana.app.core.Rating
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {

    private val now = 1_700_000_000_000L

    @Test
    fun retrievability_at_stability_is_ninety_percent() {
        val r = Fsrs.retrievability(10.0, 10.0)
        assertEquals(0.9, r, 0.01)
    }

    @Test
    fun retrievability_decays_with_time() {
        val near = Fsrs.retrievability(2.0, 10.0)
        val far = Fsrs.retrievability(30.0, 10.0)
        assertTrue("越久越难回忆", near > far)
    }

    @Test
    fun first_review_orders_intervals_by_rating() {
        val again = Fsrs.firstReview(Rating.AGAIN, now, "h3042:RECOG")
        val good = Fsrs.firstReview(Rating.GOOD, now, "h3042:RECOG")
        val easy = Fsrs.firstReview(Rating.EASY, now, "h3042:RECOG")
        assertTrue(again.dueAt <= good.dueAt)
        assertTrue(good.dueAt < easy.dueAt)
        assertEquals(10L * 60L * 1000L, again.dueAt - now)
    }

    @Test
    fun success_increases_stability_and_failure_reduces_it() {
        val state = CardState("h3042:RECOG", d = 5.0, s = 4.0, dueAt = now, reps = 1, lastReviewedAt = now - 4L * 86400000L)
        val good = Fsrs.review(state, Rating.GOOD, now)
        val again = Fsrs.review(state, Rating.AGAIN, now)
        assertTrue("成功复习后稳定性应增大", good.s > state.s)
        assertTrue("遗忘后稳定性应明显下降", again.s < state.s)
        assertTrue("难度应在合法区间", good.d in 1.0..10.0 && again.d in 1.0..10.0)
    }

    @Test
    fun scheduling_is_deterministic() {
        val state = CardState("k30ab:WRITE", d = 4.0, s = 6.0, dueAt = now, reps = 2, lastReviewedAt = now - 6L * 86400000L)
        val a = Fsrs.review(state, Rating.GOOD, now)
        val b = Fsrs.review(state, Rating.GOOD, now)
        assertEquals(a.dueAt, b.dueAt)
        assertEquals(a.s, b.s, 0.0)
    }

    @Test
    fun interval_is_capped() {
        val state = CardState("h3042:RECOG", d = 1.0, s = 3000.0, dueAt = now, reps = 20, lastReviewedAt = now - 3000L * 86400000L)
        val easy = Fsrs.review(state, Rating.EASY, now)
        assertTrue("间隔不得超过 365 天", easy.intervalDays <= 365.0)
    }

    @Test
    fun mastered_requires_stability_and_not_due() {
        val fresh = CardState("x", 5.0, 30.0, now + 3 * 86400000L)
        assertTrue(Fsrs.mastered(fresh, now))
        val dueSoon = CardState("y", 5.0, 30.0, now + 60_000L)
        assertTrue("即将到期的卡不算掌握", !Fsrs.mastered(dueSoon, now))
        assertTrue("未学卡不算掌握", !Fsrs.mastered(null, now))
    }
}
