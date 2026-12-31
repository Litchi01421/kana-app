package com.kana.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import com.kana.app.ui.KanaTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v3.2.0 学习进度备份的 **SAF 全链路** UI 测试（Robolectric + Compose + ActivityResultRegistry）：
 *
 * 家长设置 → 点「导出进度」→ 系统 CreateDocument Intent → 回一个 content:// URI → 写出 JSON →
 *   「已导出…」文案；
 * 家长设置 → 点「导入进度」→ 系统 OpenDocument Intent → 回一个含 JSON 的 content:// URI →
 *   校验通过 → 弹「导入学习进度？」二次确认 → 合并导入 / 覆盖导入 / 取消；
 * 坏文件 / 更新版本 → 「导入失败」弹窗。
 *
 * 只有系统 DocumentsUI 那个界面本身不在测试里（它属于另一个 App）；Intent 的 action/mime/标题、
 * content URI 的读写、解析校验、二次确认、落库全部是真代码。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class BackupUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var repo: Repo
    private var epoch by mutableIntStateOf(0)

    private fun boot(): Repo {
        val r = Repo(KanaDb(context)).also { it.resetAll() }
        r.setSetting("new_limit", "6")
        r.setSetting("bgm", "1")
        r.setSetting("theater_done", "")
        repo = r
        compose.setContent {
            KanaTheme {
                androidx.compose.runtime.key(epoch) { AppRoot(ContentRepository.load(context), repo, Speaker(context), Voice(context)) }
            }
        }
        compose.waitForIdle()
        return r
    }

    private fun openSettings() {
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun backupSnapshot() = Backup.Snapshot(
        exportedAt = 1_800_000_000_000L,
        appVersion = "3.3.0",
        cards = listOf(CardState("h3042:RECOG", 3.25, 18.5, 1_800_086_400_000L, 5, 0, 3, 1_800_000_000_000L)),
        reviews = listOf(Backup.Review(1_800_000_000_000L, "2026-12-25", "h3042:RECOG", "RECOG", true, 3)),
        settings = mapOf("new_limit" to "4", "bgm" to "0"),
    )

    /** 点「导入进度」→ 断言 OpenDocument Intent → 回一个带 [json] 的 content URI */
    private fun deliverImport(json: String) {
        compose.onNodeWithTag("backupImport").performScrollTo().performClick()
        compose.waitForIdle()
        val shadow = shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult
        assertNotNull("点「导入进度」应发起系统 OpenDocument", started)
        val intent = started.intent
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertEquals(
            setOf("application/json", "text/plain", "application/octet-stream"),
            intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toSet(),
        )
        val uri = Uri.parse("content://kana.test/backup-${System.nanoTime()}.json")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(json.toByteArray(Charsets.UTF_8)))
        shadow.receiveResult(intent, Activity.RESULT_OK, Intent().setData(uri))
        compose.waitForIdle()
    }

    // ------------------------------------------------------------ 导出

    @Test
    fun export_entry_launches_create_document_and_writes_decodable_backup() {
        val r = boot()
        val now = 1_800_000_000_000L
        r.upsert(CardState("h3042:RECOG", 3.25, 18.5, now + 86_400_000L, 4, 1, 3, now - 5_000L))
        r.logReview("h3042:RECOG", "RECOG", true, 3, at = now)
        r.setSetting("new_limit", "4")
        r.setSetting("bgm", "0")
        r.setSetting("theater_done", "e01,e02")

        openSettings()
        compose.onNodeWithTag("backupExport").performScrollTo().performClick()
        compose.waitForIdle()

        val shadow = shadowOf(compose.activity)
        val started = shadow.nextStartedActivityForResult
        assertNotNull("点「导出进度」应发起系统 CreateDocument", started)
        val intent = started.intent
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertEquals("application/json", intent.type)
        val title = intent.getStringExtra(Intent.EXTRA_TITLE) ?: ""
        assertTrue("建议文件名应为 kana-backup-YYYY-MM-DD.json，实际：$title", Regex("^kana-backup-\\d{4}-\\d{2}-\\d{2}\\.json$").matches(title))

        val uri = Uri.parse("content://kana.test/export.json")
        val out = ByteArrayOutputStream()
        shadowOf(context.contentResolver).registerOutputStream(uri, out)
        shadow.receiveResult(intent, Activity.RESULT_OK, Intent().setData(uri))
        compose.waitForIdle()

        val json = out.toString(Charsets.UTF_8.name())
        val back = Backup.decode(json)
        assertEquals(listOf("h3042:RECOG"), back.cards.map { it.cardId })
        assertEquals(4, back.cards.single().reps)
        assertEquals(1, back.reviews.size)
        // logReview 按「当天」落 day（LocalDate.now()），不能写死日期，否则跨零点必挂
        assertEquals(java.time.LocalDate.now().toString(), back.reviews.single().day)
        assertEquals("4", back.settings["new_limit"])
        assertEquals("0", back.settings["bgm"])
        assertEquals("e01,e02", back.settings["theater_done"])
        assertEquals(com.kana.app.core.AppInfo.VERSION, back.appVersion)

        compose.onNodeWithTag("backupMessage").performScrollTo().assertIsDisplayed()
            .assertTextContains("已导出学习进度：1 张卡片 · 1 条复习记录", substring = true)
    }

    // ------------------------------------------------------------ 导入：合并

    @Test
    fun import_merge_keeps_local_settings_and_takes_newer_card_then_is_idempotent() {
        val r = boot()
        val json = Backup.encode(backupSnapshot())
        // 本机（设备 B）：同一张卡更旧，设置与备份不同
        r.upsert(CardState("h3042:RECOG", 1.0, 1.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        r.upsert(CardState("h3051:RECOG", 2.0, 2.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        r.logReview("h3051:RECOG", "RECOG", false, 1, at = 1_700_000_000_000L)

        openSettings()
        deliverImport(json)

        // 二次确认框：讲清楚来源、内容、两种导入的后果
        compose.onNodeWithTag("backupImportDialog").assertIsDisplayed()
        compose.onNodeWithText("导入学习进度？").assertExists()
        compose.onNodeWithText("备份内容：1 张卡片 · 1 条复习记录 · 2 项设置").assertExists()
        compose.onNodeWithText("合并导入：保留本机较新的进度，只补上缺少的卡片与记录（家长设置保持本机不变）。").assertExists()
        compose.onNodeWithText("覆盖导入：清空本机的卡片进度与复习记录，再完全恢复成备份里的状态（设置也按备份恢复）。").assertExists()

        compose.onNodeWithTag("backupMerge").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backupImportDialog").assertDoesNotExist()

        val states = r.states()
        assertEquals("备份里更新的同一张卡应胜出", 5, states["h3042:RECOG"]!!.reps)
        assertEquals("本机多出来的卡必须保留", 2, states.size)
        assertEquals("合并后应有两张卡的复习记录", 2, r.exportReviews().size)
        assertEquals("合并模式不能覆盖家长设置", "6", r.getSetting("new_limit", ""))
        assertEquals("1", r.getSetting("bgm", ""))
        compose.onNodeWithText("已合并导入：新增 0 张卡片、更新 1 张、保留本机较新 0 张；新增 1 条复习记录（设置保持本机不变）", substring = true).assertExists()
        assertEquals("合并应写一条 BACKUP_IMPORT 审计事件", 1, r.totalEvents())

        // 幂等：同一份文件再合并一次，卡片与复习记录都不翻倍
        deliverImport(json)
        compose.onNodeWithTag("backupMerge").performClick()
        compose.waitForIdle()
        assertEquals(5, r.states()["h3042:RECOG"]!!.reps)
        assertEquals(2, r.states().size)
        assertEquals(2, r.exportReviews().size)
    }

    // ------------------------------------------------------------ 导入：覆盖

    @Test
    fun import_replace_restores_backup_exactly_but_never_touches_consent() {
        val r = boot()
        val json = Backup.encode(backupSnapshot())
        r.setSetting("consent_v1", "1")
        r.setSetting("new_limit", "6")
        r.setSetting("bgm", "1")
        r.upsert(CardState("h3051:RECOG", 2.0, 2.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        r.logReview("h3051:RECOG", "RECOG", false, 1, at = 1_700_000_000_000L)

        openSettings()
        deliverImport(json)
        compose.onNodeWithTag("backupReplace").performClick()
        compose.waitForIdle()

        assertEquals(setOf("h3042:RECOG"), r.states().keys)
        val card = r.states()["h3042:RECOG"]!!
        assertEquals(5, card.reps)
        assertEquals(3.25, card.d, 0.0)
        assertEquals(listOf("RECOG"), r.exportReviews().map { it.skill })
        assertEquals("覆盖模式应按备份恢复设置", "4", r.getSetting("new_limit", ""))
        assertEquals("0", r.getSetting("bgm", ""))
        assertEquals("覆盖导入不替用户重新同意隐私政策", "1", r.getSetting("consent_v1", ""))
        compose.onNodeWithText("已覆盖导入：1 张卡片 · 1 条复习记录 · 2 项设置", substring = true).assertExists()
    }

    // ------------------------------------------------------------ 取消 / 坏文件

    @Test
    fun cancel_closes_dialog_without_touching_anything() {
        val r = boot()
        val json = Backup.encode(backupSnapshot())
        r.upsert(CardState("h3051:RECOG", 2.0, 2.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        val before = r.states()

        openSettings()
        deliverImport(json)
        compose.onNodeWithTag("backupCancel").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("backupImportDialog").assertDoesNotExist()
        assertEquals(before, r.states())
        assertEquals(0, r.totalEvents())
    }

    @Test
    fun corrupt_file_shows_error_dialog_and_changes_nothing() {
        val r = boot()
        r.upsert(CardState("h3051:RECOG", 2.0, 2.0, 1_700_000_000_000L, 1, 0, 1, 1_700_000_000_000L))
        openSettings()

        deliverImport("{\"hello\":\"world\"}")
        compose.onNodeWithTag("backupErrorDialog").assertIsDisplayed()
        compose.onNodeWithText("导入失败").assertExists()
        compose.onNodeWithText("这不是「小新假名大冒险」的进度备份文件").assertExists()
        compose.onNodeWithTag("backupImportDialog").assertDoesNotExist()
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("backupErrorDialog").assertDoesNotExist()
        assertEquals(setOf("h3051:RECOG"), r.states().keys)
    }

    @Test
    fun newer_schema_file_shows_upgrade_hint() {
        boot()
        openSettings()
        deliverImport("{\"app\":\"kana-app\",\"schema\":3,\"data\":{}}")
        compose.onNodeWithTag("backupErrorDialog").assertIsDisplayed()
        compose.onNodeWithText("备份来自更新版本的应用（schema 3，本机只支持到 2），请先升级 App 再导入").assertExists()
        compose.onNodeWithTag("backupErrorOk").performClick()
        compose.waitForIdle()
    }

    @Test
    fun cancelled_picker_result_is_ignored() {
        val r = boot()
        openSettings()
        compose.onNodeWithTag("backupImport").performScrollTo().performClick()
        compose.waitForIdle()
        val shadow = shadowOf(compose.activity)
        val intent = shadow.nextStartedActivityForResult.intent
        // 用户在系统选择器里按了返回：RESULT_CANCELED
        shadow.receiveResult(intent, Activity.RESULT_CANCELED, null)
        compose.waitForIdle()
        compose.onNodeWithTag("backupImportDialog").assertDoesNotExist()
        compose.onNodeWithTag("backupErrorDialog").assertDoesNotExist()
        compose.onNodeWithTag("backupMessage").assertDoesNotExist()
        assertEquals(0, r.totalEvents())
    }
}