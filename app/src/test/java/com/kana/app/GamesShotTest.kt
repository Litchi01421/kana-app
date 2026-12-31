package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
 * 小游戏乐园视觉走查截图（Robolectric，822×1782）：
 * 20-games-hub / 21-mole / 22-mole-result / 23-memory / 24-match / 25-games-hub-dark。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class GamesShotTest {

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
        println("games-shot: $name ${v.width}x${v.height}")
    }

    private fun exists(text: String): Boolean =
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun nodeText(tag: String): String {
        val root = runCatching { compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode() }.getOrNull()
        assertTrue("找不到节点 $tag", root != null)
        fun collect(n: SemanticsNode): List<String> {
            val own = n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()
            return own + n.children.flatMap { collect(it) }
        }
        return collect(root!!).joinToString("")
    }

    @Test
    fun shots() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        var dark by mutableStateOf(false)
        compose.setContent { KanaTheme(dark = dark) { AppRoot(units, repo, speaker, Voice(context)) } }
        compose.waitForIdle()

        // 首页 → 小游戏乐园 hub
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        compose.waitForIdle()
        saveView("20-games-hub")

        // 打地鼠进行中
        compose.onNodeWithText("小新打地鼠").performClick()
        compose.waitForIdle()
        saveView("21-mole")

        // 全对通关（3 星）结算
        val unitByCh = units.associateBy { it.ch }
        var guard = 0
        var shotNext = false
        while (!exists("通关！") && !exists("全对通关！") && guard++ < 30) {
            val tags = compose.onAllNodes(
                SemanticsMatcher("moleTag") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("mole-option-") == true },
            ).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }
            assertEquals(4, tags.size)
            val chars = tags.map { it.removePrefix("mole-option-") }
            val romajis = chars.map { unitByCh[it]?.romaji ?: error("未知字 $it") }
            val shown = romajis.filter { exists(it) }
            assertEquals(1, shown.size)
            val answerCh = chars[romajis.indexOf(shown.first())]
            compose.onNodeWithTag("mole-option-$answerCh").performClick()
            compose.waitForIdle()
            if (!shotNext && guard == 1) { saveView("21b-mole-next"); shotNext = true }
        }
        compose.onNodeWithText("全对通关！").assertExists()
        saveView("22-mole-result")

        // 返回乐园 → 记忆翻牌（翻两张牌展示背面/正面）
        compose.onNodeWithText("返回乐园").performClick()
        compose.waitForIdle()
        saveView("25-games-hub-after")

        compose.onNodeWithText("记忆翻牌").performClick()
        compose.waitForIdle()
        saveView("23-memory")

        // 返回乐园 → 假名消消乐（点中一个平假名展示选中态）
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("假名消消乐").performClick()
        compose.waitForIdle()
        saveView("24-match")

        // 返回乐园 → 返回首页 → 切深色再进乐园
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        dark = true
        compose.waitForIdle()
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        compose.waitForIdle()
        saveView("26-games-hub-dark")
    }
}