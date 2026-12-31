package com.kana.app.ui

import android.content.res.Resources
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kana.app.core.Backup

/** 一次待确认的导入（已通过解析与校验，等家长选「合并导入」还是「覆盖导入」） */
data class PendingImport(
    val snapshot: Backup.Snapshot,
    /** 文件名/URI 末段，仅用于对话框里告诉家长「来源是什么」 */
    val source: String,
)

/**
 * 家长设置「学习进度备份」的 UI 状态（v3.2.0）。
 * 放在 AppRoot 里 remember，由 SettingsScreen 直接读；导出/导入的 SAF 回调也写在 AppRoot。
 */
@Stable
class BackupUiState {
    /** 上一次导出/导入的结果文案（成功或失败都给一句人话） */
    var message by mutableStateOf<String?>(null)

    /** 已解析、等待二次确认的导入 */
    var pending by mutableStateOf<PendingImport?>(null)

    /** 导入失败原因（解析/校验/读取失败的弹窗） */
    var error by mutableStateOf<String?>(null)

    /**
     * 解析并校验一份备份文本。失败时 [error] 用当前界面语言的资源文案（[backupErrorText]），
     * 而不是 [Backup.BackupException.message] 里的简体中文原文。
     */
    fun submitImport(raw: String, source: String, res: Resources) {
        runCatching { Backup.decode(raw) }
            .onSuccess {
                error = null
                message = null
                pending = PendingImport(it, source)
            }
            .onFailure {
                pending = null
                message = null
                error = backupErrorText(res, it)
            }
    }
}

/**
 * 诊断导出的界面状态（v3.6.0）：与备份结果文案分开，互不覆盖。
 */
class DiagnosticsUiState {
    /** 上一次导出诊断的结果文案（成功或失败都给一句人话） */
    var message by mutableStateOf<String?>(null)
}

/**
 * v4.0.0 导出 / 内容包界面状态。Anki 与 CSV 的成功回执分开，避免互相覆盖；
 * 内容包成功回执与失败弹窗分开。
 */
@Stable
class ExportUiState {
    var ankiMessage by mutableStateOf<String?>(null)
    var csvMessage by mutableStateOf<String?>(null)
    var packMessage by mutableStateOf<String?>(null)
    var packError by mutableStateOf<String?>(null)

    /** 当前已导入（已持久化）内容包名称；未导入为 null。 */
    var packName by mutableStateOf<String?>(null)

    /** 当前已导入内容包的条目数。 */
    var packCount by mutableIntStateOf(0)
}

/**
 * 真机 instrumentation 测试桥（v3.2.0）。
 *
 * 系统文件选择器（DocumentsUI）是另一个 App 的界面，Compose 测试规则够不到它；
 * 因此 MainActivity 暴露这个桥，让 DeviceE2eTest 直接调用**与 SAF 回调完全相同的**解析/导入/导出代码路径
 * （只是跳过系统选文件的点按）。它没有按钮入口，正常用户永远不会触发。
 */
class BackupHooks {
    /** 等价于「文件选择器返回了一份 JSON」：走同一个 BackupUiState.submitImport */
    @Volatile var importText: ((String, String) -> Unit)? = null

    /** 等价于「保存文件后写入的内容」：返回当前进度编码出的 JSON 文本，并校验能被 decode 回来 */
    @Volatile var exportText: (() -> String)? = null

    /** 等价于「保存诊断文件后写入的内容」：返回当前诊断报告纯文本（v3.6.0） */
    @Volatile var diagnosticsText: (() -> String)? = null

    /** v4.0.0：返回当前 Anki 卡片包 TSV 文本（与 SAF 回调同一代码路径） */
    @Volatile var exportAnkiText: (() -> String)? = null

    /** v4.0.0：返回当前进度 CSV 文本（与 SAF 回调同一代码路径） */
    @Volatile var exportCsvText: (() -> String)? = null

    /** v4.0.0：等价于「文件选择器返回了一份内容包 JSON」，走同一个校验路径 */
    @Volatile var importPackText: ((String, String) -> Unit)? = null
}