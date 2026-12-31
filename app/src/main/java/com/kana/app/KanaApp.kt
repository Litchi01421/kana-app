package com.kana.app

import android.app.Application
import com.kana.app.core.CrashLog

/**
 * 应用进程入口（v3.6.0）。
 *
 * 安装默认未捕获异常 handler：先把崩溃写到本机 [CrashLog]，再委托原 handler
 * （系统默认的崩溃弹窗 / 终止流程）。不申请任何权限，不联网，不收集设备标识。
 */
class KanaApp : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashHandler()
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { CrashLog.write(this, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }
}
