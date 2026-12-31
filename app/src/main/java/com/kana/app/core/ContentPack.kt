package com.kana.app.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * v4.0.0 开放内容包格式（`kana-content-pack/v1`）。
 *
 * 规范（纯 JSON，离线校验，不写入核心表）：
 * ```json
 * {
 *   "spec": "kana-content-pack/v1",
 *   "packId": "community-n5-addon",
 *   "name": "社区补充包",
 *   "version": "1.0.0",
 *   "license": "CC BY-SA 4.0",
 *   "entries": [
 *     { "id": "w-addon-01", "type": "word", "kana": "ねこ", "romaji": "neko",
 *       "write": "猫", "cn": "猫", "en": "cat" }
 *   ]
 * }
 * ```
 *
 * 校验严格度对齐 [Backup]：缺必填字段 / 重复 ID / ID 与内置冲突 / 超长 / 错 schema / 非 JSON
 * 都抛 [PackException]，带稳定错误码（界面按 code 取本地化文案，message 仅供日志与单测）。
 * 导入内容本节点只保存在内存态，**不建新表、不改 DB_VERSION 与 Backup.SCHEMA**。
 */
object ContentPack {

    const val SPEC = "kana-content-pack/v1"
    const val MAX_ENTRIES = 200
    const val MAX_FIELD = 40
    const val MAX_PACK_ID = 60

    enum class EntryType(val key: String) {
        WORD("word"),
        SENTENCE("sentence"),
        KANJI("kanji");

        companion object {
            fun of(raw: String?): EntryType? = entries.firstOrNull { it.key == raw }
        }
    }

    data class PackEntry(
        val id: String,
        val type: EntryType,
        val kana: String,
        val romaji: String,
        val write: String,
        val cn: String,
        val en: String,
    )

    data class Pack(
        val packId: String,
        val name: String,
        val version: String,
        val license: String,
        val entries: List<PackEntry>,
    )

    /** 导入失败原因：[code] 稳定错误码（界面取资源文案），[message] 简体中文原文供日志/兜底。 */
    class PackException(
        val code: String,
        val args: List<Any> = emptyList(),
        message: String,
        cause: Throwable? = null,
    ) : Exception(message, cause)

    private fun fail(code: String, message: String, args: List<Any> = emptyList(), cause: Throwable? = null): Nothing =
        throw PackException(code, args, message, cause)

    /** 解析并校验；[knownIds] 为内置条目的 id 集合，用于检测 ID 冲突。 */
    fun parse(raw: String, knownIds: Set<String> = emptySet()): Pack {
        if (raw.isBlank()) fail("pack_err_empty", message = "内容包是空的")
        val root = try {
            JSONObject(raw)
        } catch (e: JSONException) {
            fail("pack_err_not_json", message = "这不是有效的 JSON 内容包文件", cause = e)
        }
        val meta = requireMeta(root)
        val entries = parseEntries(root, knownIds)
        if (entries.isEmpty()) fail("pack_err_missing_entries", message = "内容包没有可用条目")
        return Pack(meta.packId, meta.name, meta.version, meta.license, entries)
    }

    /**
     * 把已校验通过的 [Pack] 序列化为规范 JSON（持久化用，纯函数、无 Android 依赖）。
     * 字段与 [parse] 互为往返；不写入本机路径 / 设备号等隐私标识。
     */
    fun serialize(pack: Pack): String {
        val arr = JSONArray()
        pack.entries.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("type", e.type.key)
                    .put("kana", e.kana)
                    .put("romaji", e.romaji)
                    .put("write", e.write)
                    .put("cn", e.cn)
                    .put("en", e.en)
            )
        }
        return JSONObject()
            .put("spec", SPEC)
            .put("packId", pack.packId)
            .put("name", pack.name)
            .put("version", pack.version)
            .put("license", pack.license)
            .put("entries", arr)
            .toString()
    }

    private fun requireMeta(root: JSONObject): Meta {
        if (!root.has("spec")) fail("pack_err_no_spec", message = "内容包缺少 spec 字段")
        if (root.optString("spec") != SPEC) {
            fail("pack_err_schema", message = "内容包规范不匹配", args = listOf(root.optString("spec", "?")))
        }
        val packId = root.optString("packId", "").trim()
        if (packId.isEmpty()) fail("pack_err_missing_pack_id", message = "内容包缺少 packId")
        if (packId.length > MAX_PACK_ID) fail("pack_err_too_long", message = "packId 过长", args = listOf("packId"))
        val name = root.optString("name", "").trim()
        if (name.isEmpty()) fail("pack_err_missing_name", message = "内容包缺少名称 name")
        val license = root.optString("license", "").trim()
        if (license.isEmpty()) fail("pack_err_missing_license", message = "内容包缺少许可声明 license")
        return Meta(packId, name, root.optString("version", "1.0.0").trim(), license)
    }

    private fun parseEntries(root: JSONObject, knownIds: Set<String>): List<PackEntry> {
        val arr: JSONArray = root.optJSONArray("entries")
            ?: fail("pack_err_missing_entries", message = "内容包缺少 entries 数组")
        if (arr.length() > MAX_ENTRIES) {
            fail("pack_err_too_many_entries", message = "内容包条目过多", args = listOf(arr.length(), MAX_ENTRIES))
        }
        val seen = HashSet<String>(arr.length() * 2)
        val out = ArrayList<PackEntry>(arr.length())
        for (i in 0 until arr.length()) {
            out += parseEntry(arr.optJSONObject(i), i, knownIds, seen)
        }
        return out
    }

    private fun parseEntry(o: JSONObject?, index: Int, knownIds: Set<String>, seen: HashSet<String>): PackEntry {
        val obj = o ?: fail("pack_err_entry_not_object", message = "第 ${index + 1} 条不是对象", args = listOf(index + 1))
        val id = validateEntryId(obj, index, seen, knownIds)
        val type = EntryType.of(obj.optString("type", ""))
            ?: fail("pack_err_bad_type", message = "第 ${index + 1} 条类型不合法", args = listOf(index + 1, obj.optString("type", "")))
        val f = validateEntryFields(obj, index)
        return PackEntry(id, type, f.kana, f.romaji, f.write, f.cn, f.en)
    }

    private fun validateEntryId(obj: JSONObject, index: Int, seen: HashSet<String>, knownIds: Set<String>): String {
        val id = obj.optString("id", "").trim()
        if (id.isEmpty()) fail("pack_err_entry_incomplete", message = "第 ${index + 1} 条缺少 id", args = listOf(index + 1, "id"))
        if (id.length > MAX_FIELD) fail("pack_err_too_long", message = "条目 id 过长", args = listOf(id))
        if (!seen.add(id)) fail("pack_err_duplicate_id", message = "条目 id 重复：$id", args = listOf(id))
        if (id in knownIds) fail("pack_err_id_conflict", message = "条目 id 与内置内容冲突：$id", args = listOf(id))
        return id
    }

    private fun validateEntryFields(obj: JSONObject, index: Int): FieldTuple {
        val kana = obj.optString("kana", "").trim()
        val romaji = obj.optString("romaji", "").trim()
        val cn = obj.optString("cn", "").trim()
        if (kana.isEmpty() || romaji.isEmpty() || cn.isEmpty()) {
            fail("pack_err_entry_incomplete", message = "第 ${index + 1} 条缺少必填字段", args = listOf(index + 1, "kana/romaji/cn"))
        }
        val write = obj.optString("write", "").trim()
        val en = obj.optString("en", "").trim()
        listOf(kana, romaji, cn, write, en).forEach { f ->
            if (f.length > MAX_FIELD) fail("pack_err_too_long", message = "字段内容过长", args = listOf(f.take(12)))
        }
        return FieldTuple(kana, romaji, cn, write, en)
    }

    private data class Meta(val packId: String, val name: String, val version: String, val license: String)

    private data class FieldTuple(val kana: String, val romaji: String, val cn: String, val write: String, val en: String)
}
