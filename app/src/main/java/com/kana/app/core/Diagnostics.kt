package com.kana.app.core

import android.content.Context
import com.kana.app.data.Repo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 诊断信息构建（v3.6.0）：纯函数 [render] 与端上采集 [collect] 分开，便于单测断言。
 *
 * 报告内容仅限排障所需：版本 / 包名 / 机型 / 系统版本 / 语言、学习数据计数（卡片、复习、
 * 事件、精熟）、白名单设置快照、最近一次崩溃摘录与生成时间。
 * **不含**账号、IMEI、通讯录、位置等任何个人标识；学习数据只在本机整理，导出动作由家长触发。
 */
object Diagnostics {

    private const val CRASH_EXCERPT_LIMIT = 4000

    data class Snapshot(
        val versionName: String,
        val versionCode: Int,
        val packageName: String,
        val deviceModel: String,
        val androidRelease: String,
        val androidSdk: Int,
        val locale: String,
        val cardCount: Int,
        val reviewCount: Int,
        val eventCount: Int,
        val masteredCount: Int,
        val settings: Map<String, String>,
        val crashExcerpt: String?,
        val generatedAt: Long,
    )

    /** 从本机库与系统属性采集诊断快照；崩溃记录读不到时为 null。 */
    fun collect(context: Context, repo: Repo, now: Long = System.currentTimeMillis()): Snapshot {
        val crash = CrashLog.read(context)
        return Snapshot(
            versionName = AppInfo.VERSION,
            versionCode = AppInfo.VERSION_CODE,
            packageName = context.packageName,
            deviceModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim(),
            androidRelease = android.os.Build.VERSION.RELEASE,
            androidSdk = android.os.Build.VERSION.SDK_INT,
            locale = Locale.getDefault().toString(),
            cardCount = repo.states().size,
            reviewCount = repo.exportReviews().size,
            eventCount = repo.totalEvents(),
            masteredCount = repo.masterCount(now),
            settings = repo.exportSettings(),
            // 摘录保留头部（异常类型 + message + 应用内首帧堆栈），尾部是 JUnit/Runner 等框架帧，对排障价值低；
            // 超长时截前 N 字，避免把「什么异常」从头部截掉。
            crashExcerpt = crash?.let { if (it.length > CRASH_EXCERPT_LIMIT) "…[truncated]\n" + it.take(CRASH_EXCERPT_LIMIT) else it },
            generatedAt = now,
        )
    }

    /** 把快照渲染成纯文本报告（UTF-8）。 */
    fun render(s: Snapshot): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(s.generatedAt))
        val settings = if (s.settings.isEmpty()) {
            "(none)"
        } else {
            s.settings.entries.joinToString("\n") { (k, v) -> "$k=$v" }
        }
        val crash = s.crashExcerpt?.takeIf { it.isNotBlank() } ?: "(no crash recorded)"
        return buildList {
            add("Kana Diagnostics")
            add("================")
            add("version: ${s.versionName} (code ${s.versionCode})")
            add("package: ${s.packageName}")
            add("device: ${s.deviceModel}")
            add("android: ${s.androidRelease} (SDK ${s.androidSdk})")
            add("locale: ${s.locale}")
            add("generated: $time")
            add("---- learning data ----")
            add("cards: ${s.cardCount}")
            add("reviews: ${s.reviewCount}")
            add("events: ${s.eventCount}")
            add("mastered: ${s.masteredCount}")
            add("---- settings ----")
            add(settings)
            add("---- crash ----")
            add(crash)
        }.joinToString("\n")
    }
}
