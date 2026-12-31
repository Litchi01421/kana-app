package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.Backup
import com.kana.app.core.CardState
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.BackupHooks
import com.kana.app.ui.KanaTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * v3.2.0 新界面走查截图（Robolectric 411×891dp / xhdpi），输出到 app/build/screenshots/：
 * 50-chart-confusable-entry / 51-confusable-dialog-hiragana / 52-confusable-dialog-katakana /
 * 53-settings-backup（含「减少动画」与「学习进度备份」两张卡）/ 55-backup-import-confirm
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class V320ShotTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units by lazy { ContentRepository.load(context) }

    private fun saveView(name: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val v: View = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("v320-shot: $name ${v.width}x${v.height}")
    }

    /**
     * 对话框截图：Robolectric 下 `captureToImage()` 对 Dialog 窗口会超时（旧 16-chart-dialog 一直没截出来），
     * 改为直接绘制 Dialog 自己的 decorView（必要时按屏幕尺寸强制 measure/layout 一次），底下垫一层半透明遮罩。
     */
    private fun saveDialog(name: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog()
        if (dialog == null) {
            println("v320-shot dialog $name: 没有可见 Dialog")
            return
        }
        val v: View = dialog.window?.decorView ?: return
        val screen = compose.activity.window.decorView
        if (v.width <= 0 || v.height <= 0) {
            v.measure(
                View.MeasureSpec.makeMeasureSpec(screen.width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(screen.height, View.MeasureSpec.AT_MOST),
            )
            v.layout(0, 0, v.measuredWidth, v.measuredHeight)
        }
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(android.graphics.Color.argb(110, 30, 20, 20))
        v.draw(canvas)
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("v320-shot: dialog $name ${bmp.width}x${bmp.height}")
    }

    @Test
    fun shots() {
        val now = 1_800_000_000_000L
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        repo.setSetting("consent_v1", "1")
        repo.setSetting("new_limit", "4")
        repo.setSetting("bgm", "1")
        repo.setSetting("theater_done", "e01,e02,e03")
        repeat(23) { i ->
            repo.upsert(CardState("h${3042 + i * 2}:RECOG", 3.2 + i * 0.1, 12.0 + i, now - i * 3_600_000L, 3 + i % 4, i % 2, 3, now - i * 3_600_000L))
        }
        val hooks = BackupHooks()
        compose.setContent { KanaTheme { AppRoot(units, repo, Speaker(context), Voice(context), hooks) } }
        compose.waitForIdle()

        // 五十音图：易混对比卡入口 + 平/片假名对比弹窗
        compose.onNodeWithText("五十音图").performClick()
        compose.waitForIdle()
        saveView("50-chart-confusable-entry")
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        saveDialog("51-confusable-dialog-hiragana")
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("片假名").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("confusableEntry").performClick()
        compose.waitForIdle()
        saveDialog("52-confusable-dialog-katakana")
        compose.onNodeWithContentDescription("关闭对比卡").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 家长设置：减少动画开关 + 学习进度备份卡
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("reduceMotionSwitch").performScrollTo()
        compose.waitForIdle()
        compose.onNodeWithTag("settingsBackup").performScrollTo()
        compose.waitForIdle()
        saveView("53-settings-backup")

        // 导入确认框（用测试桥把一份导出的备份喂给与 SAF 回调相同的解析/确认流程）
        val json = Backup.encode(repo.exportBackup(now = now))
        hooks.importText?.invoke(json, "kana-backup-2026-12-25.json")
        compose.waitForIdle()
        saveDialog("55-backup-import-confirm")
        compose.onNodeWithTag("backupCancel").performClick()
        compose.waitForIdle()
    }
}