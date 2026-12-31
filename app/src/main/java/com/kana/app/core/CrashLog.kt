package com.kana.app.core

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 本地崩溃落盘（v3.6.0）。
 *
 * 未捕获异常先把「时间 / 版本 / 机型 / 系统 / 线程 / 完整堆栈」写到
 * `filesDir/crash/last_crash.txt`（截断上限 [MAX_BYTES]），再委托原默认 handler。
 * 写入过程自身的任何异常都被吞掉，绝不能在崩溃处理里二次崩溃。
 *
 * 隐私边界：只记录技术排障信息，不写账号、IMEI、通讯录等个人标识；
 * 该文件仅在家长主动「导出诊断信息」时随诊断报告一并导出，不上传网络。
 */
object CrashLog {
    const val DIR = "crash"
    const val FILE = "last_crash.txt"
    private const val MAX_BYTES = 64 * 1024

    fun file(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    /** 落盘一条崩溃记录；任何失败都静默忽略（不能二次崩溃）。 */
    fun write(context: Context, thread: Thread, throwable: Throwable) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
            val lines = buildList {
                add("time: $stamp")
                add("app: ${AppInfo.VERSION} (code ${AppInfo.VERSION_CODE})")
                add("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                add("android: ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})")
                add("thread: ${thread.name}")
                add("")
                add(throwable.stackTraceToString())
            }
            val text = lines.joinToString("\n")
            val bytes = text.toByteArray(Charsets.UTF_8)
            val trimmed = if (bytes.size > MAX_BYTES) {
                text.take(MAX_BYTES / 2) + "\n…[truncated]\n"
            } else {
                text
            }
            file(context).resolve(FILE).writeText(trimmed, Charsets.UTF_8)
        }
    }

    /** 读取最近一次崩溃记录；没有或读取失败返回 null。读异常仅落 logcat，不在崩溃处理里二次抛错。 */
    fun read(context: Context): String? = runCatching {
        val f = file(context).resolve(FILE)
        if (f.exists()) f.readText(Charsets.UTF_8) else null
    }.onFailure { Log.e("CrashLog", "read failed under ${context.filesDir}", it) }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).resolve(FILE).delete() }
    }
}
