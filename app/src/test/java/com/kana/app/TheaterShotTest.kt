package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Anime2
import com.kana.app.core.KanaUnit
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v1.0 小剧场截图走查（开源版 · 矢量角色 · 中文优先字幕）。
 *
 * 覆盖链路：首页活体 hero → 剧场目录（3 列 46 格 · 全部免费 · 已看进度） → 第 1 集 5 拍手动推进 →
 * SHOUT 互动 → 结束页 → 退出 → 第 5 集换场景 → 第 12 集直接可看（无会员墙） →
 * 第 2 集 FIND 找字互动 → 自动播放自主推进。
 *
 * 与 v0.9 脚本的差别：
 * - 入口标题改为「蜡笔小新小剧场」；目录格子用 testTag `ep_eNN` 定位（不再按「あさ · 早上」文字）；
 * - 「下一拍」→「下一句」；「できた！」→「太棒了！」；「つぎの はなし」→「下一集」；
 * - 删除 vip_gate 用例，改为「第 12 集免费直开」。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class TheaterShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)
    private val dir = File("build/screenshots")

    private fun saveView(name: String) {
        compose.waitForIdle()
        dir.mkdirs()
        val bmp = compose.activity.window.decorView.let { v ->
            val b = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            b
        }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsPart(text: String): Boolean =
        compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun enterTheater() {
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openEpisode(no: Int) {
        val ep = Anime2.episodes[no - 1]
        compose.onNodeWithTag("theaterGrid").performScrollToNode(hasTestTag("ep_${ep.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("ep_${ep.id}").performClick()
        compose.waitForIdle()
    }

    /**
     * 点「下一句」后把虚拟时钟推过去：一句 = 真实语音时长（实测 0.3~2s）+ 退场；
     * 若只 waitForIdle，Compose 的 delay 还没走完，下一拍台词还没渲染出来。
     */
    private fun tapNext(ms: Long = 4000) {
        compose.onNodeWithText("下一句").performClick()
        compose.mainClock.advanceTimeBy(ms)
        compose.waitForIdle()
    }

    private fun waitForText(text: String, timeout: Long = 6000) {
        compose.waitUntil(timeoutMillis = timeout) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun waitForDesc(desc: String, timeout: Long = 6000) {
        compose.waitUntil(timeoutMillis = timeout) {
            compose.onAllNodesWithContentDescription(desc).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
    }

    private fun boot(autoplay: Boolean = false): Repo {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        repo.setSetting("consent_onboarding_done", "1")
        repo.setSetting("consent_v1", "1")
        repo.setSetting("theater_autoplay", if (autoplay) "1" else "0")
        val speaker = Speaker(context)
        val voice = Voice(context)
        return repo.also {
            compose.setContent { KanaTheme { AppRoot(units, repo, speaker, voice) } }
            compose.waitForIdle()
        }
    }

    @Test
    fun home_and_hub() {
        boot()
        saveView("40-home-hero")
        enterTheater()
        assertTrue("目录应有开源免费标签", existsPart("开源免费"))
        assertTrue("目录应有全部免费标注", existsPart("全部免费"))
        assertFalse("开源版目录不应出现会员字样", existsPart("会员"))
        saveView("41-theater-hub")
    }

    @Test
    fun episode_walkthrough() {
        val repo = boot()
        enterTheater()
        openEpisode(1)
        // 播放页：中文标题 + 本集新字牌 + 三行字幕
        assertTrue(exists("第 1 集「あ」"))
        assertTrue("应显示中文台词", existsPart("打招呼"))
        saveView("42-ep01-beat1")

        tapNext()
        saveView("43-ep01-beat2")

        tapNext()
        waitForDesc("一起喊 1")
        saveView("44-ep01-beat3-shout")
        compose.onNodeWithContentDescription("一起喊 1").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()

        // 第 4 拍：拆音节
        tapNext()
        assertTrue("拆音节拍应有中文提示", existsPart("拼一拼"))
        saveView("45-ep01-beat4-spell")
        // 第 5 拍：短语
        tapNext()
        saveView("46-ep01-beat5-phrase")
        // 第 6 拍：互动②（ep01 为 FIND 找一找）
        tapNext()
        waitForDesc("选音 あ")
        saveView("46b-ep01-beat6-find")
        compose.onNodeWithContentDescription("选音 あ").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        // 第 7 拍：跟读
        tapNext()
        saveView("47-ep01-beat7-repeat")
        // 第 8 拍：告别
        tapNext()
        saveView("48a-ep01-beat8-bye")
        tapNext()
        waitForText("太棒了")
        assertTrue("结束页应显示学会的字", existsPart("你学会了「あ」"))
        assertTrue("结束页应有下一集按钮", exists("下一集"))
        saveView("48-ep01-end")
        assertEquals("看完后 theater_done 应落库", "e01", repo.getSetting("theater_done", ""))

        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
        assertTrue("目录应更新已看进度", existsPart("已看 1/46"))
        openEpisode(5)
        saveView("49-ep05-scene")
        compose.onNodeWithContentDescription("退出剧场").performClick()
        compose.waitForIdle()
    }

    @Test
    fun episode_12_is_free_no_vip_wall() {
        boot()
        enterTheater()
        openEpisode(12)
        val ep = Anime2.episodes[11]
        assertTrue("第 12 集应直接进入播放页（无会员墙）", exists("第 12 集「${ep.kana}」"))
        assertFalse("播放页不应出现会员字样", existsPart("会员"))
        assertFalse(existsPart("解锁"))
        saveView("50-ep12-free")
    }

    @Test
    fun find_interaction_ep02() {
        val repo = boot()
        enterTheater()
        openEpisode(2)
        tapNext()
        tapNext()
        waitForText("找出今天学的「い」")
        saveView("44b-ep02-find")
        compose.onNodeWithContentDescription("选音 い").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        // 第 4 拍拆音节 → 第 5 拍短语 → 第 6 拍互动②（TAP 点亮星星）
        tapNext()
        tapNext()
        tapNext()
        waitForDesc("点亮 1")
        compose.onNodeWithContentDescription("点亮 1").performClick()
        compose.mainClock.advanceTimeBy(400)
        compose.waitForIdle()
        tapNext()
        tapNext()
        tapNext()
        waitForText("太棒了")
        saveView("48b-ep02-end")
        assertTrue(repo.getSetting("theater_done", "").contains("e02"))
    }

    @Test
    fun autoplay() {
        boot(autoplay = true)
        enterTheater()
        openEpisode(2)
        compose.mainClock.advanceTimeBy(1500)
        saveView("51-ep02-autoplay-a")
        compose.mainClock.advanceTimeBy(6000)
        saveView("52-ep02-autoplay-b")
    }

    @Test
    fun home_cast_strip() {
        boot()
        compose.onNodeWithText("离线可用", substring = true).performScrollTo()
        compose.waitForIdle()
        saveView("40b-home-cast")
    }
}
