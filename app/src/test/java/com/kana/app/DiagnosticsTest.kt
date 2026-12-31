package com.kana.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.CardState
import com.kana.app.core.CrashLog
import com.kana.app.core.Diagnostics
import com.kana.app.core.Skill
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.6.0 诊断导出与崩溃落盘契约：
 * 1) [Diagnostics.collect] 采集版本 / 机型 / 系统 / 语言 / 学习数据计数 / 白名单设置，不含个人标识；
 * 2) [Diagnostics.render] 纯文本含各分区与崩溃摘录；
 * 3) [CrashLog] 写入 → 读回 → 清空；
 * 4) 设置页「导出诊断信息」走与 SAF 回调相同的代码路径（CreateDocument → 写出纯文本）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class DiagnosticsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var repo: Repo

    @Before
    fun setUp() {
        repo = Repo(KanaDb(context)).also { it.resetAll() }
        CrashLog.clear(context)
    }

    @Test
    fun collect_gathers_version_device_counts_settings_and_crash_excerpt() {
        val now = 1_800_000_000_000L
        repo.upsert(CardState("h3042:RECOG", 3.25, 18.5, now + 86_400_000L, 5, 1, 3, now - 5_000L))
        repo.logReview("h3042:RECOG", "RECOG", true, 3, at = now - 5_000L)
        repo.appendEvent("ANSWER", "h3042:RECOG", null, at = now - 5_000L)
        repo.setSetting("new_limit", "4")
        CrashLog.write(context, Thread.currentThread(), RuntimeException("boom-test"))

        val snap = Diagnostics.collect(context, repo, now = now)
        assertEquals(context.packageName, snap.packageName)
        assertEquals(1, snap.cardCount)
        assertEquals(1, snap.reviewCount)
        assertEquals(1, snap.eventCount)
        assertTrue("白名单设置应保留 new_limit", snap.settings.containsKey("new_limit"))
        assertNotNull("崩溃摘录应读到", snap.crashExcerpt)
        assertTrue("崩溃摘录应含异常类型", snap.crashExcerpt!!.contains("boom-test"))

        val text = Diagnostics.render(snap)
        assertTrue(text.contains("version:"))
        assertTrue(text.contains("code ${snap.versionCode}"))
        assertTrue(text.contains("device:"))
        assertTrue(text.contains("android:"))
        assertTrue(text.contains("locale:"))
        assertTrue(text.contains("cards: 1"))
        assertTrue(text.contains("reviews: 1"))
        assertTrue(text.contains("events: 1"))
        assertTrue(text.contains("mastered:"))
        assertTrue(text.contains("---- crash ----"))
        assertTrue(text.contains("boom-test"))
    }

    @Test
    fun render_without_crash_records_none() {
        val snap = Diagnostics.collect(context, repo, now = 1_800_000_000_000L)
        val text = Diagnostics.render(snap)
        assertTrue(text.contains("(no crash recorded)"))
    }

    @Test
    fun crash_log_writes_reads_and_clears() {
        assertNull(CrashLog.read(context))
        CrashLog.write(context, Thread.currentThread(), IllegalStateException("fix-me"))
        val back = CrashLog.read(context)
        assertNotNull(back)
        assertTrue(back!!.contains("app:"))
        assertTrue(back.contains("device:"))
        assertTrue(back.contains("android:"))
        assertTrue(back.contains("thread:"))
        assertTrue(back.contains("fix-me"))
        CrashLog.clear(context)
        assertNull(CrashLog.read(context))
    }

    @Test
    fun settings_export_diagnostics_writes_plaintext_report() {
        val now = 1_800_000_000_000L
        repo.upsert(CardState("h3042:RECOG", 3.25, 18.5, now + 86_400_000L, 4, 0, 3, now - 5_000L))
        repo.logReview("h3042:RECOG", Skill.RECOG.name, true, 3, at = now - 5_000L)
        repo.setSetting("new_limit", "4")

        compose.setContent {
            KanaTheme {
                AppRoot(ContentRepository.load(context), repo, Speaker(context), Voice(context))
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("settingsDiagnostics").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("diagnosticsExport").performScrollTo().performClick()
        compose.waitForIdle()

        val shadow = shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult
        assertNotNull("点「导出诊断信息」应发起系统 CreateDocument", started)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, started.intent.action)
        assertEquals("text/plain", started.intent.type)
        val title = started.intent.getStringExtra(Intent.EXTRA_TITLE) ?: ""
        assertTrue("建议文件名应为 kana-diagnostics-YYYY-MM-DD.txt，实际：$title",
            Regex("^kana-diagnostics-\\d{4}-\\d{2}-\\d{2}\\.txt$").matches(title))

        val uri = Uri.parse("content://kana.test/diagnostics.txt")
        val out = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, out)
        shadow.receiveResult(started.intent, Activity.RESULT_OK, Intent().setData(uri))
        compose.waitForIdle()

        val report = out.toString(Charsets.UTF_8.name())
        assertTrue(report.contains("version:"))
        assertTrue(report.contains("cards: 1"))
        assertTrue(report.contains("reviews: 1"))
        assertTrue(report.contains("new_limit=4"))
        assertTrue(report.contains("---- crash ----"))
        compose.onNodeWithTag("diagnosticsMessage").performScrollTo().assertIsDisplayed()
            .assertTextContains("诊断信息已导出", substring = true)
    }

    @Test
    fun cancelled_diagnostics_picker_changes_nothing() {
        compose.setContent {
            KanaTheme {
                AppRoot(ContentRepository.load(context), repo, Speaker(context), Voice(context))
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("diagnosticsExport").performScrollTo().performClick()
        compose.waitForIdle()
        val shadow = shadowOf(compose.activity)
        val intent = shadow.nextStartedActivityForResult.intent
        shadow.receiveResult(intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        compose.onNodeWithTag("diagnosticsMessage").assertDoesNotExist()
        assertEquals(0, repo.totalEvents())
    }
}
