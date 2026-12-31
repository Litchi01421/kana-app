package com.kana.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * v3.4.0 国际化二期（1a）：英文界面下走「备份/导入失败」路径，弹窗与原因必须是英文（不出现中文硬编码）。
 * 覆盖：整句级错误（不是本应用备份）+ 带占位符的错误（来自更新版本 schema）。
 * 截图：63-backup-error-en。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class V340BackupI18nTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun bootEnglish() {
        val r = Repo(KanaDb(context)).also { it.resetAll() }
        r.setSetting("consent_v1", "1")
        r.setSetting("language", "en")
        compose.setContent {
            KanaTheme { AppRoot(ContentRepository.load(context), r, Speaker(context), Voice(context)) }
        }
        compose.waitForIdle()
    }

    private fun hasText(text: String, substring: Boolean = false): Boolean =
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    private fun saveView(name: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val v: View = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun deliverImport(json: String) {
        compose.onNodeWithTag("backupImport").performScrollTo().performClick()
        compose.waitForIdle()
        val shadow = shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult
        assertNotNull("点「Import progress」应发起系统 OpenDocument", started)
        val uri = Uri.parse("content://kana.test/backup-${System.nanoTime()}.json")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        shadow.receiveResult(started.intent, ActivityResultOk, Intent().setData(uri))
        compose.waitForIdle()
    }

    @Test
    fun english_backup_error_dialog_is_fully_english() {
        bootEnglish()
        compose.onNodeWithText("Parent Settings").performScrollTo().performClick()
        compose.waitForIdle()

        // 1) 整句级错误：不是本应用的备份
        deliverImport("{\"hello\":\"world\"}")
        compose.onNodeWithTag("backupErrorDialog").assertIsDisplayed()
        compose.onNodeWithText("Import failed").assertExists()
        compose.onNodeWithText("This is not a Kana Adventure progress backup file.").assertExists()
        assertFalse("英文弹窗里出现了中文「这不是」", hasText("这不是", substring = true))
        assertFalse("英文弹窗里出现了中文「备份文件」", hasText("备份文件", substring = true))
        saveView("63-backup-error-en")
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backupErrorDialog").assertDoesNotExist()

        // 2) 带占位符的错误：来自更新版本的备份
        val newer = JSONObject().put("app", "kana-app").put("schema", 99).toString()
        deliverImport(newer)
        compose.onNodeWithTag("backupErrorDialog").assertIsDisplayed()
        compose.onNodeWithText(
            "This backup comes from a newer app version (schema 99; this build supports up to 2). Please update the app first.",
        ).assertExists()
        assertFalse("英文弹窗里出现了中文「更新版本」", hasText("更新版本", substring = true))
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()

        // 3) 校验和失败（篡改内容）也是英文
        deliverImport("{\"app\":\"kana-app\",\"schema\":1,\"data\":{\"cards\":[],\"reviews\":[],\"settings\":[]},\"checksum\":\"sha256:00\"}")
        compose.onNodeWithTag("backupErrorDialog").assertIsDisplayed()
        compose.onNodeWithText("Backup verification failed: the content was modified or is corrupted. Please export again and retry.").assertExists()
        assertTrue("失败原因应是英文", hasText("verification failed", substring = true))
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()
    }

    /**
     * v3.4.0 修复回归：Compose Dialog 内容在独立窗口的根组合里，外层 ProvideAppLanguage 的 LocalContext
     * 原本继承不进弹窗（英文界面下弹窗标题会变成中文）。[LocalizedDialog] 修复后，五十音图详情弹窗
     * 的标题 / 字源 / 易混要点全部为英文，且五十音图不再显示「内容仍为简体中文」提示。
     */
    @Test
    fun english_chart_detail_dialog_and_content_are_english() {
        bootEnglish()
        compose.onNodeWithText("Kana chart", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(
            "五十音图内容已英文，不该再出现「currently in Simplified Chinese」提示",
            hasText("currently in Simplified Chinese", substring = true),
        )
        compose.onNodeWithText("Katakana").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("ツ").performScrollTo().performClick()
        compose.waitForIdle()
        // 弹窗内的 stringResource（Dialog 内解析）：笔画数走 plurals，必须是英文 rather than「4 画」
        assertTrue("英文详情弹窗缺英文笔画数（plurals）", hasText(" strokes", substring = true))
        assertFalse("英文详情弹窗仍出现中文笔画数「笔」", hasText("笔", substring = true))
        assertTrue("英文详情弹窗缺英文字源", hasText("comes from a part of the kanji 「川」", substring = true))
        assertTrue("英文详情弹窗缺英文易混要点", hasText("the two marks are mostly vertical", substring = true))
        assertFalse("英文详情弹窗仍出现中文「易混」", hasText("易混", substring = true))
        assertFalse("英文详情弹窗仍出现中文字源「来自汉字」", hasText("来自汉字", substring = true))
        saveView("64-chart-detail-en")
        compose.onNodeWithContentDescription("Close").performClick()
        compose.waitForIdle()
    }

    private companion object {
        /** Activity.RESULT_OK == -1（避免额外 import） */
        const val ActivityResultOk = -1
    }
}
