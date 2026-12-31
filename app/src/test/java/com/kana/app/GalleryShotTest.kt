package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.down
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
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
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream

/**
 * 交互态全链路走查（真触摸）：首页→闯关→答对反馈→返回→五十音图→弹窗「写一写」→书写道场真实书写 あ→完成评分→返回→家长设置。
 * 顺带把 15-session-answered / 17-write-drawn / 18-write-result / 19-settings 落盘供视觉复核。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class GalleryShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    private fun saveView(name: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val v: View = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("gallery: $name ${v.width}x${v.height}")
    }

    @Test
    fun shots() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        compose.setContent { KanaTheme { AppRoot(units, repo, speaker, Voice(context)) } }
        compose.waitForIdle()

        // 1) 会话答对反馈
        compose.onNodeWithText("开始学习").performClick()
        compose.waitForIdle()
        val ch = compose.onAllNodes(
            SemanticsMatcher("kana") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.length == 1 && it.text[0] in '\u3041'..'\u30F6' } == true
            },
        ).fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.Text)!!.first().text
        val u = units.first { it.ch == ch }
        compose.onNodeWithText(u.romaji, useUnmergedTree = true).performClick()
        saveView("15-session-answered")
        compose.onNodeWithText("继续").performClick()
        compose.waitForIdle()

        // 回到首页
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 2) 五十音图弹窗
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("あ").performClick()
        compose.waitForIdle()
        runCatching {
            val bmp = compose.onNode(isDialog()).captureToImage().asAndroidBitmap()
            val dir = File("build/screenshots").apply { mkdirs() }
            FileOutputStream(File(dir, "16-chart-dialog.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("gallery: dialog ${bmp.width}x${bmp.height}")
        }.onFailure { println("gallery dialog capture failed: $it") }

        // 3) 从弹窗进书写道场：写满「あ」并完成评分
        compose.onNodeWithText("写一写").performClick()
        compose.waitForIdle()
        val a = units.first { it.ch == "あ" }
        val node = compose.onNodeWithTag("write-canvas")
        val size = node.fetchSemanticsNode().size
        val w = size.width.toFloat()
        val h = size.height.toFloat()
        val s = minOf(w, h) / 255f
        val ox = (w - 255f * s) / 2f
        val oy = (h - 255f * s) / 2f
        a.strokes.forEach { stroke ->
            val pts = stroke.map { Offset(ox + it.x * s, oy + it.y * s) }
            val sampled = pts.chunked((pts.size / 24).coerceAtLeast(1)).map { it.first() } + pts.last()
            node.performTouchInput {
                down(sampled.first())
                sampled.drop(1).forEach { moveTo(it) }
                up()
            }
        }
        compose.waitForIdle()
        saveView("17-write-drawn")
        compose.onNodeWithText("完成").performClick()
        saveView("18-write-result")

        // 4) 返回首页 → 家长设置
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        saveView("19-settings")
    }
}