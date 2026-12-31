package com.kana.app.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.kana.app.core.Backup
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * 进度备份文件读写（SAF，Storage Access Framework）。
 *
 * - 导出：系统「保存文件」返回一个 content:// URI → 用 `openOutputStream(uri, "wt")` 写入 UTF-8 JSON；
 * - 导入：系统「选择文件」返回 content:// URI → `openInputStream` **限量**读取（最多 [Backup.MAX_BYTES]），
 *   超过上限直接拒绝，避免把几百 MB 的文件读进内存。
 * - 不需要任何存储权限（SAF 由用户亲手选文件/目录，最小权限）。
 */
object BackupIo {

    /** 写入备份文本；失败抛 [IOException]（由调用方转成家长可读的提示） */
    @Throws(IOException::class)
    fun write(context: Context, uri: Uri, text: String) {
        val out = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException()
        out.use {
            it.write(text.toByteArray(Charsets.UTF_8))
            it.flush()
        }
    }

    /** 读取备份文本（最多 [maxBytes] 字节）；超限或打不开抛 [Backup.BackupException] */
    @Throws(Backup.BackupException::class)
    fun read(context: Context, uri: Uri, maxBytes: Int = Backup.MAX_BYTES): String {
        val ins = try {
            context.contentResolver.openInputStream(uri)
        } catch (e: Exception) {
            null
        } ?: throw Backup.BackupException(
            "backup_err_io_open",
            message = "无法打开备份文件（没有读取权限或文件已被移走）",
        )
        ins.use { input ->
            val buf = ByteArrayOutputStream()
            val chunk = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = input.read(chunk)
                if (n < 0) break
                total += n
                if (total > maxBytes) {
                    val mb = maxBytes / 1024 / 1024
                    throw Backup.BackupException(
                        "backup_err_io_too_big",
                        listOf(mb),
                        "备份文件过大（超过 $mb MB），不像是本应用导出的进度文件",
                    )
                }
                buf.write(chunk, 0, n)
            }
            return String(buf.toByteArray(), Charsets.UTF_8)
        }
    }

    /** 文件名（只用于「来源：xxx.json」展示；取不到就退回 URI 末段） */
    fun displayName(context: Context, uri: Uri, fallback: String = "备份文件"): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
    }
}