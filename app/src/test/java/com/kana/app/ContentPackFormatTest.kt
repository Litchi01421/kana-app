package com.kana.app

import com.kana.app.core.ContentPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * v4.0.0 开放内容包校验器正反用例（纯 JVM）：
 * 合法示例包通过；缺许可 / 重复 id / 超长 / 错 schema / 缺字段 / ID 冲突 / 过多条目 / 非 JSON 都被拒绝，
 * 且抛出稳定错误码（界面据此取本地化文案）。
 */
class ContentPackFormatTest {

    private fun expectCode(raw: String, known: Set<String> = emptySet()): String {
        try {
            ContentPack.parse(raw, known)
            throw AssertionError("应抛出 PackException，但解析成功了")
        } catch (e: ContentPack.PackException) {
            return e.code
        }
    }

    private fun entry(
        id: String,
        type: String = "word",
        kana: String = "あめ",
        romaji: String = "ame",
        cn: String = "糖果",
        write: String = "飴",
        en: String = "candy",
    ) = """
        { "id": "$id", "type": "$type", "kana": "$kana", "romaji": "$romaji",
          "write": "$write", "cn": "$cn", "en": "$en" }
    """.trimIndent()

    private fun pack(entries: String, extra: String = "") = """
        { "spec": "kana-content-pack/v1", "packId": "p1", "name": "测试包",
          "version": "1.0.0", "license": "CC BY-SA 4.0", $extra
          "entries": [ $entries ] }
    """.trimIndent()

    @Test
    fun bundled_sample_pack_is_valid() {
        val f = File("src/main/assets/content_pack_sample.json")
        assertTrue("示例包必须存在: ${f.absolutePath}", f.exists())
        val pack = ContentPack.parse(f.readText())
        assertEquals("kana-sample-addon", pack.packId)
        assertEquals(3, pack.entries.size)
        assertTrue(pack.license.isNotBlank())
        assertEquals(ContentPack.EntryType.WORD, pack.entries[0].type)
        assertEquals(ContentPack.EntryType.KANJI, pack.entries[2].type)
    }

    @Test
    fun rejects_missing_license() {
        val raw = """{ "spec": "kana-content-pack/v1", "packId": "p1", "name": "x", "entries": [ ${entry("a")} ] }"""
        assertEquals("pack_err_missing_license", expectCode(raw))
    }

    @Test
    fun rejects_missing_name() {
        val raw = """{ "spec": "kana-content-pack/v1", "packId": "p1", "license": "MIT", "entries": [ ${entry("a")} ] }"""
        assertEquals("pack_err_missing_name", expectCode(raw))
    }

    @Test
    fun rejects_missing_pack_id() {
        val raw = """{ "spec": "kana-content-pack/v1", "name": "x", "license": "MIT", "entries": [ ${entry("a")} ] }"""
        assertEquals("pack_err_missing_pack_id", expectCode(raw))
    }

    @Test
    fun rejects_duplicate_id() {
        val raw = pack("${entry("dup")}, ${entry("dup")}")
        assertEquals("pack_err_duplicate_id", expectCode(raw))
    }

    @Test
    fun rejects_id_conflict_with_builtin() {
        val raw = pack(entry("w01"))
        assertEquals("pack_err_id_conflict", expectCode(raw, known = setOf("w01")))
    }

    @Test
    fun rejects_too_long_field() {
        val raw = pack(entry("long", cn = "字".repeat(41)))
        assertEquals("pack_err_too_long", expectCode(raw))
    }

    @Test
    fun rejects_missing_entries() {
        val raw = """{ "spec": "kana-content-pack/v1", "packId": "p1", "name": "x", "license": "MIT" }"""
        assertEquals("pack_err_missing_entries", expectCode(raw))
    }

    @Test
    fun rejects_non_json() {
        assertEquals("pack_err_not_json", expectCode("{ not json"))
    }

    @Test
    fun rejects_blank() {
        assertEquals("pack_err_empty", expectCode("   "))
    }

    @Test
    fun rejects_no_spec() {
        val raw = """{ "packId": "p1", "name": "x", "license": "MIT", "entries": [ ${entry("a")} ] }"""
        assertEquals("pack_err_no_spec", expectCode(raw))
    }

    @Test
    fun rejects_wrong_spec() {
        val raw = """{ "spec": "kana-content-pack/v2", "packId": "p1", "name": "x", "license": "MIT", "entries": [ ${entry("a")} ] }"""
        assertEquals("pack_err_schema", expectCode(raw))
    }

    @Test
    fun rejects_bad_type() {
        val raw = pack(entry("a", type = "spell"))
        assertEquals("pack_err_bad_type", expectCode(raw))
    }

    @Test
    fun rejects_incomplete_entry() {
        val raw = """{ "spec": "kana-content-pack/v1", "packId": "p1", "name": "x", "license": "MIT",
            "entries": [ { "id": "x", "type": "word" } ] }"""
        assertEquals("pack_err_entry_incomplete", expectCode(raw))
    }

    @Test
    fun rejects_too_many_entries() {
        val big = List(ContentPack.MAX_ENTRIES + 1) { entry("e$it") }.joinToString(", ")
        val raw = pack(big)
        assertEquals("pack_err_too_many_entries", expectCode(raw))
    }

    @Test
    fun accepts_all_three_entry_types() {
        val raw = pack(
            "${entry("w1", "word")}, ${entry("s1", "sentence")}, ${entry("k1", "kanji")}",
        )
        val pack = ContentPack.parse(raw)
        assertEquals(3, pack.entries.size)
        assertEquals(ContentPack.EntryType.SENTENCE, pack.entries[1].type)
    }
}
