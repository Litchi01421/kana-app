package com.kana.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Card
import com.kana.app.core.CardState
import com.kana.app.core.SessionBuilder
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.ChartScreen
import com.kana.app.ui.KanaMotion
import com.kana.app.ui.KanaTheme
import com.kana.app.ui.SessionScreen
import com.kana.app.ui.SessionSummaryScreen
import com.kana.app.ui.StatsScreen
import com.kana.app.ui.WriteScreen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/** 截图（View.draw 渲染，用于交付预览与视觉回归基线） */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class ScreenshotTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun render(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view)
        view.setContent { KanaTheme(dark = dark) { content() } }
        ShadowLooper.idleMainLooper()
        val w = (411 * context.resources.displayMetrics.density).toInt()
        val h = (891 * context.resources.displayMetrics.density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("screenshot: ${File(dir, "$name.png").absolutePath} ${w}x$h")
    }

    @Test
    fun capture_screens() {
        // v1.0 角色/hero 是无限帧动画；传统 View.draw 截图（无 ComposeTestRule 控帧）需停在固定相位
        KanaMotion.animated = false
        try {
            captureScreens()
        } finally {
            KanaMotion.animated = true
        }
    }

    private fun captureScreens() {
        val units = ContentRepository.load(context)
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        val unitMap = units.associateBy { it.id }
        val now = System.currentTimeMillis()

        // 造一点学习痕迹，避免六屏全是 0
        // 注意：内容包的单元 id 是码位（h3042…），不是 hira-a 这类别名，早前的样例数据全部落空
        val sample = units.take(7).mapIndexed { i, u -> u.id to listOf(12.0, 30.0, 26.0, 8.0, 40.0, 22.0, 15.0)[i] }
        sample.forEachIndexed { i, (id, s) ->
            for (sk in listOf(Skill.RECOG, Skill.WRITE)) {
                repo.upsert(
                    CardState(
                        cardId = cardIdOf(id, sk),
                        d = 4.0 + i * 0.2,
                        s = s,
                        dueAt = if (i % 3 == 0) now - 2 * 24 * 3600_000L + i * 3600_000L else now + 3 * 24 * 3600_000L,
                        reps = 4,
                        lapses = 0,
                        lastRating = 3,
                        lastReviewedAt = now - 3 * 24 * 3600_000L,
                    ),
                )
            }
        }
        repo.logReview(cardIdOf(units[0].id, Skill.RECOG), "RECOG", true, 3, now - 3600_000L)
        repo.logReview(cardIdOf(units[2].id, Skill.RECOG), "RECOG", false, 2, now - 1800_000L)

        // 1) 首页
        render("01-home") { AppRoot(units, repo, speaker, Voice(context)) }

        // 2) 五十音图
        render("02-chart") { ChartScreen(units, repo.states(), speaker) {} }

        // 3) 学习会话（认读）
        val cards = SessionBuilder.build(units, repo.states(), now, 6, 30)
        render("03-session") {
            SessionScreen(cards, unitMap, units, repo, speaker, speakEnabled = true, onExit = {}, onDone = {})
        }

        // 4) 书写描红
        val writeCards: List<Card> = cards.filter { it.skill == Skill.WRITE }.ifEmpty {
            listOf(Card(cardIdOf(units.first().id, Skill.WRITE), units.first().id, Skill.WRITE, true))
        }
        render("04-writing") {
            SessionScreen(writeCards, unitMap, units, repo, speaker, speakEnabled = true, onExit = {}, onDone = {})
        }

        // 5) 学习报告
        render("05-stats") {
            StatsScreen(
                units = units,
                states = repo.states(),
                todayReviews = 12,
                todayCorrect = 10,
                streak = 3,
                last7 = listOf(
                    "12-15" to 6, "12-16" to 9, "12-17" to 0, "12-18" to 12,
                    "12-19" to 7, "12-20" to 14, "12-21" to 12,
                ),
                onBack = {},
            )
        }

        // 6) 本节完成
        render("06-summary") { SessionSummaryScreen(6, 8, 95, 15) {} }

        // 7~12) 深色模式对照（证明「黑底黑字」已消除：文字走 textPrimary/Secondary，强调走 *Light+*Text 成对）
        render("07-home-dark", dark = true) { AppRoot(units, repo, speaker, Voice(context)) }
        render("08-chart-dark", dark = true) { ChartScreen(units, repo.states(), speaker) {} }
        render("09-session-dark", dark = true) {
            SessionScreen(cards, unitMap, units, repo, speaker, speakEnabled = true, onExit = {}, onDone = {})
        }
        render("10-writing-dark", dark = true) {
            SessionScreen(writeCards, unitMap, units, repo, speaker, speakEnabled = true, onExit = {}, onDone = {})
        }
        render("11-stats-dark", dark = true) {
            StatsScreen(
                units = units,
                states = repo.states(),
                todayReviews = 12,
                todayCorrect = 10,
                streak = 3,
                last7 = listOf(
                    "12-15" to 6, "12-16" to 9, "12-17" to 0, "12-18" to 12,
                    "12-19" to 7, "12-20" to 14, "12-21" to 12,
                ),
                onBack = {},
            )
        }
        render("12-summary-dark", dark = true) { SessionSummaryScreen(6, 8, 95, 15) {} }

        // 13~14) 书写道场（v0.4 新增，昼 / 夜）
        val a = units.first { it.ch == "あ" }
        render("13-write") { WriteScreen(units, a, speaker, onBack = {}) }
        render("14-write-dark", dark = true) { WriteScreen(units, a, speaker, onBack = {}) }
    }
}
