package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.DrillFeedback
import com.kana.app.core.Rating
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v4.4.0 专项答错落库边界（Robolectric DB）：
 * - 专项答错只 upsert `card_state`，**不写 `review_log`**：复习流水行数不变、今日统计口径不变；
 * - 同日重复答错不再写状态（幂等）。
 */
@RunWith(RobolectricTestRunner::class)
class DrillFeedbackRepoTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var repo: Repo
    private val cardId = "w:w01:RECOG"
    private val now = System.currentTimeMillis()

    @Before
    fun setUp() {
        repo = Repo(KanaDb(context)).also { it.resetAll() }
    }

    @Test
    fun drill_wrong_updates_card_state_without_touching_review_log() {
        // 先有一条普通复习流水（口径基线）
        repo.logReview(cardId, "RECOG", correct = false, rating = 1, at = now - 86_400_000L)
        val reviewsBefore = repo.exportReviews().size
        val prev = repo.states()[cardId]

        val next = DrillFeedback.apply(prev, cardId, Rating.AGAIN, now)
        assertNotNull(next)
        repo.upsert(next!!)

        assertEquals("review_log 行数不应因专项答错增加", reviewsBefore, repo.exportReviews().size)
        val state = repo.states()[cardId]
        assertNotNull(state)
        assertEquals(1, state!!.lapses)
        assertEquals(1, state.reps)
        assertEquals(1, state.lastRating)
    }

    @Test
    fun drill_same_day_repeat_does_not_write_state_or_review_log() {
        repo.logReview(cardId, "RECOG", correct = false, rating = 1, at = now)
        val reviewsBefore = repo.exportReviews().size

        // 第一次答错落一条今天的初态
        val first = DrillFeedback.apply(null, cardId, Rating.AGAIN, now)
        assertNotNull(first)
        repo.upsert(first!!)
        val statesAfterFirst = repo.states().size

        // 同日再次答错：幂等，不再产生新状态，也不写 review_log
        val again = DrillFeedback.apply(first, cardId, Rating.AGAIN, now)
        assertTrue("同日重复答错应判定为不作变更", again == null)

        assertEquals("review_log 行数不变", reviewsBefore, repo.exportReviews().size)
        assertEquals("card_state 条数不变", statesAfterFirst, repo.states().size)
    }

    @Test
    fun drill_correct_answer_writes_nothing() {
        repo.logReview(cardId, "RECOG", correct = true, rating = 3, at = now)
        val reviewsBefore = repo.exportReviews().size

        val next = DrillFeedback.apply(null, cardId, Rating.GOOD, now)
        assertTrue("答对在专项里不应抬升状态", next == null)

        assertEquals("review_log 行数不变", reviewsBefore, repo.exportReviews().size)
        assertTrue("card_state 不应被答对写入", repo.states().isEmpty())
    }
}
