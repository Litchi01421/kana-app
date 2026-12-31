package com.kana.app.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * v4.4.0 SCHEMA 2 内容包的编码清洗 / 解码校验（从 [Backup] 拆出，保持 Backup 对象职责单一）。
 *
 * 规则与 [Backup] 契约一致：编码侧整包/整条非法静默丢弃；解码侧任何一条非法即整份拒绝，
 * 错误码顺序见 v4.4.0 规范。纯 Kotlin + org.json，无 Android 依赖。
 */
internal object BackupPacks {

    private fun fieldOk(s: String, max: Int): Boolean =
        s.isNotBlank() && s.length <= max && !s.any { it == '\n' || it == '\r' || it == '|' }

    /** 编码侧：整包/整条非法则静默丢弃；返回清洗后的包。 */
    fun encodePack(pack: ContentPack.Pack): ContentPack.Pack? {
        val metaValid = fieldOk(pack.packId, ContentPack.MAX_PACK_ID) &&
            fieldOk(pack.name, ContentPack.MAX_FIELD) && fieldOk(pack.version, ContentPack.MAX_FIELD) &&
            fieldOk(pack.license, ContentPack.MAX_FIELD)
        if (!metaValid) return null
        val entries = pack.entries.mapNotNull { entry ->
            val type = ContentPack.EntryType.of(entry.type.key)
            val fieldsOk = listOf(entry.id, entry.write, entry.kana, entry.romaji, entry.cn, entry.en)
                .all { fieldOk(it, ContentPack.MAX_FIELD) }
            if (type == null || !fieldsOk) null else entry
        }
        return if (entries.isEmpty() || entries.size > ContentPack.MAX_ENTRIES) null else pack.copy(entries = entries)
    }

    /** 解码侧：严格校验 data.packs；任何一条非法即整份拒绝。 */
    fun decodePacks(data: JSONObject): List<ContentPack.Pack> {
        if (data.has("packs") && data.opt("packs") !is JSONArray) {
            throw Backup.BackupException("backup_err_packs_not_array", message = "备份文件不合法：packs 不是数组")
        }
        val arr = data.optJSONArray("packs") ?: JSONArray()
        if (arr.length() > Backup.MAX_PACKS) {
            throw Backup.BackupException(
                "backup_err_too_many_packs",
                listOf(arr.length(), Backup.MAX_PACKS),
                "备份中的内容包数量超出上限（${arr.length()} > ${Backup.MAX_PACKS}）",
            )
        }
        val seenPackIds = HashSet<String>()
        return (0 until arr.length()).map { i -> decodePack(arr, i, seenPackIds) }
    }

    private fun decodePack(arr: JSONArray, i: Int, seenPackIds: HashSet<String>): ContentPack.Pack {
        val o = arr.optJSONObject(i) ?: throw Backup.BackupException(
            "backup_err_pack_not_object", listOf(i + 1), "备份文件不合法：第 ${i + 1} 个内容包不是对象",
        )
        val packId = readPackId(o, i, seenPackIds)
        val (name, version, license) = readMeta(o, i)
        val entries = readEntries(o, i, packId)
        return ContentPack.Pack(packId, name, version, license, entries)
    }

    private fun readPackId(o: JSONObject, i: Int, seenPackIds: HashSet<String>): String {
        val packId = o.optString("packId", "").trim()
        if (!fieldOk(packId, ContentPack.MAX_PACK_ID)) {
            throw Backup.BackupException("backup_err_pack_id", listOf(i + 1, packId), "备份文件不合法：第 ${i + 1} 个内容包缺少合法 packId")
        }
        if (!seenPackIds.add(packId)) {
            throw Backup.BackupException("backup_err_pack_dup", listOf(packId), "备份文件不合法：内容包 $packId 重复出现")
        }
        return packId
    }

    private fun readMeta(o: JSONObject, i: Int): Triple<String, String, String> {
        val name = o.optString("name", "").trim()
        val version = o.optString("version", "").trim()
        val license = o.optString("license", "").trim()
        if (!fieldOk(name, ContentPack.MAX_FIELD) || !fieldOk(version, ContentPack.MAX_FIELD) ||
            !fieldOk(license, ContentPack.MAX_FIELD)) {
            throw Backup.BackupException("backup_err_pack_field", listOf(i + 1), "备份文件不合法：第 ${i + 1} 个内容包名称/版本/许可字段非法")
        }
        return Triple(name, version, license)
    }

    private fun readEntries(o: JSONObject, i: Int, packId: String): List<ContentPack.PackEntry> {
        if (!o.has("entries") || o.opt("entries") !is JSONArray) {
            throw Backup.BackupException("backup_err_pack_entries", listOf(i + 1), "备份文件不合法：第 ${i + 1} 个内容包缺少 entries 数组")
        }
        val entriesArr = o.getJSONArray("entries")
        if (entriesArr.length() < 1 || entriesArr.length() > ContentPack.MAX_ENTRIES) {
            throw Backup.BackupException(
                "backup_err_pack_entries",
                listOf(i + 1, entriesArr.length()),
                "备份文件不合法：第 ${i + 1} 个内容包条目数量非法（${entriesArr.length()}）",
            )
        }
        val seenEntryIds = HashSet<String>()
        return (0 until entriesArr.length()).map { j -> decodeEntry(entriesArr, j, i, packId, seenEntryIds) }
    }

    private fun decodeEntry(
        entriesArr: JSONArray,
        j: Int,
        packIndex: Int,
        packId: String,
        seenEntryIds: HashSet<String>,
    ): ContentPack.PackEntry {
        val e = entriesArr.optJSONObject(j) ?: throw Backup.BackupException(
            "backup_err_pack_entry_not_object",
            listOf(packIndex + 1, j + 1),
            "备份文件不合法：第 ${packIndex + 1} 个内容包第 ${j + 1} 条条目不是对象",
        )
        val id = readEntryId(e, j, packIndex, packId, seenEntryIds)
        val type = ContentPack.EntryType.of(e.optString("type", ""))
            ?: throw Backup.BackupException(
                "backup_err_pack_entry_type",
                listOf(packIndex + 1, j + 1, e.optString("type", "")),
                "备份文件不合法：条目类型不合法",
            )
        val fields = readEntryFields(e, packId, id)
        return ContentPack.PackEntry(id, type, fields.kana, fields.romaji, fields.write, fields.cn, fields.en)
    }

    private fun readEntryId(
        e: JSONObject,
        j: Int,
        packIndex: Int,
        packId: String,
        seenEntryIds: HashSet<String>,
    ): String {
        val id = e.optString("id", "").trim()
        if (!fieldOk(id, ContentPack.MAX_FIELD)) {
            throw Backup.BackupException("backup_err_pack_entry_id", listOf(packIndex + 1, j + 1, id), "备份文件不合法：条目缺少合法 id")
        }
        if (!seenEntryIds.add(id)) {
            throw Backup.BackupException("backup_err_pack_entry_dup", listOf(packId, id), "备份文件不合法：条目 $id 重复出现")
        }
        return id
    }

    private fun readEntryFields(e: JSONObject, packId: String, id: String): EntryFields {
        val write = e.optString("write", "").trim()
        val kana = e.optString("kana", "").trim()
        val romaji = e.optString("romaji", "").trim()
        val cn = e.optString("cn", "").trim()
        val en = e.optString("en", "").trim()
        if (!listOf(write, kana, romaji, cn, en).all { fieldOk(it, ContentPack.MAX_FIELD) }) {
            throw Backup.BackupException("backup_err_pack_entry_field", listOf(packId, id), "备份文件不合法：条目字段非法")
        }
        return EntryFields(write, kana, romaji, cn, en)
    }

    private data class EntryFields(val write: String, val kana: String, val romaji: String, val cn: String, val en: String)
}
