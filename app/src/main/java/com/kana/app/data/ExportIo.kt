package com.kana.app.data

import android.content.Context
import android.net.Uri
import java.io.IOException

/**
 * v4.0.0 导出文件写盘（SAF，免存储权限）。
 *
 * 与 [BackupIo] 共用 contentResolver 输出流；Anki / CSV 需要 UTF-8 BOM 以便在 Windows 表格与
 * Anki 导入时正确识别多字节字符。不写设备路径、设备号等标识。
 */
object ExportIo {

    /** UTF-8 BOM 前缀（EF BB BF）。 */
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())

    /** 写入带 BOM 的 UTF-8 文本；打不开流抛 [IOException]。 */
    @Throws(IOException::class)
    fun writeBomText(context: Context, uri: Uri, text: String) {
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()
        out.use {
            it.write(BOM)
            it.write(text.toByteArray(Charsets.UTF_8))
            it.flush()
        }
    }

    /** 读取内置示例内容包文本（assets，只读）。 */
    fun readSamplePack(context: Context): String =
        context.assets.open("content_pack_sample.json").bufferedReader().use { it.readText() }
}
