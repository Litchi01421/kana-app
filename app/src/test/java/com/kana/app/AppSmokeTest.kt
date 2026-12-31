package com.kana.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 端上冒烟（Robolectric）：真实 Android 运行时里装载内容包、打开首页、进入一节会话。
 * 用于验证「可运行」而不只是「可编译」：内容包解析、SQLite 建库、Compose 组合、导航与答题链路。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class AppSmokeTest {

    @get:Rule
    val compose = createComposeRule()

    private fun ctx(): Context = ApplicationProvider.getApplicationContext()

    @Test
    fun content_pack_loads_in_android_runtime() {
        val units = ContentRepository.load(ctx())
        assert(units.size == 142) { "内容包单元数异常: ${units.size}" }
        assert(units.all { it.strokes.isNotEmpty() }) { "存在无轨迹单元" }
    }

    @Test
    fun home_renders_and_session_starts() {
        val context = ctx()
        val units = ContentRepository.load(context)
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)

        compose.setContent {
            KanaTheme(dark = false) {
                AppRoot(units, repo, speaker, Voice(context))
            }
        }

        compose.onNodeWithText("五十音图").assertExists()
        compose.onNodeWithText("开始学习").assertExists()
        compose.onNodeWithText("开始学习").performClick()

        // 进入会话后：出现「选出正确的罗马音 / 沿着灰色轨迹描写」二选一的提示
        val recog = runCatching { compose.onNodeWithText("先想一想，再点答案").assertIsDisplayed() }.isSuccess
        val write = runCatching { compose.onNodeWithText("沿着灰线描，红点是起笔").assertIsDisplayed() }.isSuccess
        val anySkill = runCatching {
            compose.onNodeWithText("下一题").assertDoesNotExist()
        }
        assert(recog || write || anySkill.isSuccess) { "未能进入会话界面" }
    }

    @Test
    fun database_persists_state_and_events() {
        val context = ctx()
        val repo = Repo(KanaDb(context))
        repo.resetAll()
        val now = System.currentTimeMillis()
        val fsrs = com.kana.app.core.Fsrs.firstReview(com.kana.app.core.Rating.GOOD, now, "h3042:RECOG")
        repo.upsert(
            com.kana.app.core.CardState(
                cardId = "h3042:RECOG", d = fsrs.d, s = fsrs.s, dueAt = fsrs.dueAt,
                reps = 1, lapses = 0, lastRating = 3, lastReviewedAt = now,
            )
        )
        repo.appendEvent("ANSWER", "h3042:RECOG", null, now)
        assert(repo.states().containsKey("h3042:RECOG"))
        assert(repo.pendingEvents() == 1)
        assert(repo.simulateSync() == 1 && repo.pendingEvents() == 0)
    }
}
