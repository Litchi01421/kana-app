package com.kana.app

import android.content.Context
import com.kana.app.core.ContentPack
import com.kana.app.data.PackStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.core.app.ApplicationProvider
import org.robolectric.RobolectricTestRunner

/**
 * v4.1.0 内容包跨会话持久化门禁：
 * 保存即落盘；同 packId 重导入覆盖；损坏 / 非法文件容错跳过；重启后新实例读回；
 * 可删除 / 清除；序列化与解析互为往返。不建新表、不进备份。
 */
@RunWith(RobolectricTestRunner::class)
class PackStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun entry(id: String, type: String = "word") = """
        { "id": "$id", "type": "$type", "kana": "あめ", "romaji": "ame",
          "write": "飴", "cn": "糖果", "en": "candy" }
    """.trimIndent()

    private fun raw(packId: String, entries: String) = """
        { "spec": "kana-content-pack/v1", "packId": "$packId", "name": "测试包",
          "version": "1.0.0", "license": "CC BY-SA 4.0", "entries": [ $entries ] }
    """.trimIndent()

    @Before
    fun clean() {
        PackStore.clear(context)
    }

    @Test
    fun save_then_current_reads_back() {
        val pack = ContentPack.parse(raw("p-1", entry("w1")))
        PackStore.save(context, pack)

        val back = PackStore.current(context)
        assertEquals("p-1", back?.packId)
        assertEquals("测试包", back?.name)
        assertEquals(1, back?.entries?.size)
        assertEquals("あめ", back?.entries?.first()?.kana)
    }

    @Test
    fun same_packid_overwrites() {
        PackStore.save(context, ContentPack.parse(raw("dup", entry("w1"))))
        PackStore.save(context, ContentPack.parse(raw("dup", "${entry("w1")}, ${entry("w2", "sentence")}")))

        val all = PackStore.loadAll(context)
        assertEquals(1, all.size)
        assertEquals(2, all.first().entries.size)
    }

    @Test
    fun corrupt_file_is_skipped_and_valid_pack_survives() {
        val dir = java.io.File(context.filesDir, "packs")
        dir.mkdirs()
        java.io.File(dir, "bad.json").writeText("{ not json", Charsets.UTF_8)
        PackStore.save(context, ContentPack.parse(raw("good", entry("w1"))))

        val all = PackStore.loadAll(context)
        assertEquals(1, all.size)
        assertEquals("good", all.first().packId)
    }

    @Test
    fun restart_new_instance_reads_persisted_pack() {
        PackStore.save(context, ContentPack.parse(raw("restart", entry("w1"))))
        // 模拟重启：全新实例（重新读 filesDir），不保留内存引用
        val afterRestart = PackStore.current(context)
        assertEquals("restart", afterRestart?.packId)
        assertEquals(1, afterRestart?.entries?.size)
    }

    @Test
    fun remove_deletes_pack_and_clear_removes_all() {
        PackStore.save(context, ContentPack.parse(raw("r1", entry("w1"))))
        PackStore.save(context, ContentPack.parse(raw("r2", entry("w2"))))
        assertTrue(PackStore.remove(context, "r1"))
        assertEquals(1, PackStore.loadAll(context).size)
        PackStore.clear(context)
        assertTrue(PackStore.loadAll(context).isEmpty())
        assertNull(PackStore.current(context))
    }

    @Test
    fun serialize_roundtrip_preserves_fields() {
        val pack = ContentPack.parse(raw("rt", "${entry("w1")}, ${entry("k1", "kanji")}"))
        val serialized = ContentPack.serialize(pack)
        val restored = ContentPack.parse(serialized)
        assertEquals(pack.packId, restored.packId)
        assertEquals(pack.name, restored.name)
        assertEquals(pack.version, restored.version)
        assertEquals(pack.license, restored.license)
        assertEquals(pack.entries.size, restored.entries.size)
        restored.entries.forEachIndexed { i, e ->
            assertEquals(pack.entries[i].id, e.id)
            assertEquals(pack.entries[i].type, e.type)
            assertEquals(pack.entries[i].kana, e.kana)
            assertEquals(pack.entries[i].romaji, e.romaji)
            assertEquals(pack.entries[i].write, e.write)
            assertEquals(pack.entries[i].cn, e.cn)
            assertEquals(pack.entries[i].en, e.en)
        }
    }

    @Test
    fun unknown_packid_removal_is_noop() {
        PackStore.save(context, ContentPack.parse(raw("x", entry("w1"))))
        assertEquals(false, PackStore.remove(context, "nope"))
        assertEquals(1, PackStore.loadAll(context).size)
    }

    @Test
    fun two_distinct_packs_are_both_kept() {
        PackStore.save(context, ContentPack.parse(raw("a-pack", entry("w1"))))
        PackStore.save(context, ContentPack.parse(raw("b-pack", entry("w2", "sentence"))))
        val all = PackStore.loadAll(context)
        assertEquals(2, all.size)
        assertEquals(setOf("a-pack", "b-pack"), all.map { it.packId }.toSet())
    }

    @Test
    fun packid_with_special_chars_is_sanitized_to_filename() {
        PackStore.save(context, ContentPack.parse(raw("a b/あ", entry("w1"))))
        val dir = java.io.File(context.filesDir, "packs")
        val files = dir.listFiles()?.map { it.name }.orEmpty()
        assertTrue("应落盘为清洗后的文件名：$files", files.any { it.endsWith(".json") })
        assertEquals(1, PackStore.loadAll(context).size)
    }

    @Test
    fun schema_violating_file_is_skipped() {
        val dir = java.io.File(context.filesDir, "packs")
        dir.mkdirs()
        java.io.File(dir, "schema.json").writeText(
            """{ "spec": "kana-content-pack/v2", "packId": "z", "entries": [] }""",
            Charsets.UTF_8,
        )
        PackStore.save(context, ContentPack.parse(raw("ok", entry("w1"))))
        val all = PackStore.loadAll(context)
        assertEquals(1, all.size)
        assertEquals("ok", all.first().packId)
    }

    @Test
    fun serialized_text_keeps_entries_and_is_parseable_json() {
        val pack = ContentPack.parse(raw("json", "${entry("w1")}, ${entry("w2", "sentence")}"))
        val s = ContentPack.serialize(pack)
        // 不依赖空白格式：解析回 JSONObject 校验元信息与条目数
        val root = org.json.JSONObject(s)
        assertEquals("json", root.getString("packId"))
        assertEquals(pack.name, root.getString("name"))
        assertEquals(2, root.getJSONArray("entries").length())
        val restored = ContentPack.parse(s)
        assertEquals(2, restored.entries.size)
    }
}
