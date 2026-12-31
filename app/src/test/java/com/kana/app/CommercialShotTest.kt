package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.KanaGate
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
 * v0.8.0 商业版新增界面走查（Robolectric 411×891dp / xhdpi）：
 * 38-consent 儿童隐私告知 / 39-home 小新首页 / 40-opensource 开源说明卡 / 41-parent-gate 家长验证 / 42-parent-report 家长报告
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class CommercialShotTest {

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
        println("commercial-shot: $name ${v.width}x${v.height}")
    }

    @Test
    fun shots() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        val speaker = Speaker(context)
        compose.setContent { KanaTheme { KanaGate(units, repo, speaker, Voice(context), onExit = {}) } }
        compose.waitForIdle()
        saveView("38-consent")

        compose.onNodeWithTag("consentCheck").performClick()
        compose.onNodeWithTag("consentAgree").performClick()
        compose.waitForIdle()
        saveView("39-home-shinchan")

        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        // v1.0 开源版：设置页只有「开源免费」说明卡，没有会员/内购入口
        compose.onNodeWithTag("settingsOpenSource").performScrollTo()
        compose.waitForIdle()
        saveView("40-opensource-card")

        // 仍在家长设置页内，直接点家长报告（不经过会员页）
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()
        saveView("41-parent-gate")

        val node = compose.onNodeWithTag("parentQuestion").fetchSemanticsNode()
        val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
        val m = Regex("(\\d+)\\s*×\\s*(\\d+)").find(text)!!
        val ans = m.groupValues[1].toInt() * m.groupValues[2].toInt()
        compose.onNodeWithTag("parentAnswer").performTextInput(ans.toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()
        saveView("42-parent-report")
    }
}