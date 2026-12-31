package com.kana.app.data

import android.content.Context
import com.kana.app.core.ContentPack
import java.io.File

/**
 * v4.1.0 内容包本地持久化（跨会话）。
 *
 * 边界（红线）：
 *  - 只写应用私有目录 `filesDir/packs/`，不申请存储权限、不写公共存储；
 *  - 不建新表、不改 DB_VERSION / Backup.SCHEMA；持久化文件独立于学习进度备份；
 *  - 内容包**不随备份导出/导入**：换机或恢复备份后需重新导入（设置页文案已注明）。
 *
 * 文件命名：`<packId>.json`；packId 经校验不含路径分隔符，落盘前再做一次文件名字符清洗，
 * 避免异常字符写出目录。损坏 / 校验失败的文件在 [loadAll] 阶段跳过，不阻断其它有效包。
 */
object PackStore {

    private const val DIR = "packs"

    private fun packsDir(context: Context): File = File(context.filesDir, DIR).apply { mkdirs() }

    private fun safeFileName(packId: String): String =
        packId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_")

    /** 保存（覆盖同名 packId）；返回落盘后的文件。失败抛 [java.io.IOException]。 */
    fun save(context: Context, pack: ContentPack.Pack): File {
        val file = File(packsDir(context), safeFileName(pack.packId) + ".json")
        file.writeText(ContentPack.serialize(pack), Charsets.UTF_8)
        return file
    }

    /** 读回全部有效包；损坏 / 非法包文件静默跳过（容错）。 */
    fun loadAll(context: Context): List<ContentPack.Pack> {
        val dir = packsDir(context)
        val out = ArrayList<ContentPack.Pack>()
        dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }?.forEach { f ->
            runCatching { ContentPack.parse(f.readText(Charsets.UTF_8), emptySet()) }
                .onSuccess { out += it }
        }
        return out
    }

    /** 当前生效的包（取第一个）；未导入为 null。 */
    fun current(context: Context): ContentPack.Pack? = loadAll(context).firstOrNull()

    /** 删除指定 packId 的持久化文件；返回是否删到了文件。 */
    fun remove(context: Context, packId: String): Boolean {
        val f = File(packsDir(context), safeFileName(packId) + ".json")
        return f.exists() && f.delete()
    }

    /** 清空全部持久化内容包。 */
    fun clear(context: Context) {
        packsDir(context).listFiles()?.forEach { it.delete() }
    }
}
