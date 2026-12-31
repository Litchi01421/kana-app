package com.kana.app.core

import com.kana.app.core.Backup.Review
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.MessageDigest

/**
 * v4.4.0 Backup SCHEMA 2 契约（纯 JVM + 夹具）：
 * - schema2_vectors.json 3 向量：canonical / checksum 逐条一致，encode→decode 往返保留 packs；
 * - 两个 v2 sample（app / web）可解码，且 encode(decoded).checksum 与文件一致；
 * - 12 个 `backup_err_pack*` 错误码各至少 1 条拒绝用例；
 * - 既有 schema1 旧夹具行为不变（见 [BackupInteropTest]）。
 */
@RunWith(RobolectricTestRunner::class)
class BackupSchema2Test {

    private fun load(name: String): String {
        val url = requireNotNull(javaClass.classLoader).getResource("contract/$name")
        return url.readText(Charsets.UTF_8)
    }

    private fun checksumOf(snapshot: Backup.Snapshot): String =
        "sha256:" + MessageDigest.getInstance("SHA-256")
            .digest(Backup.canonical(snapshot).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun parsePack(o: JSONObject): ContentPack.Pack {
        val entries = o.getJSONArray("entries")
        val out = ArrayList<ContentPack.PackEntry>(entries.length())
        for (j in 0 until entries.length()) {
            val e = entries.getJSONObject(j)
            out += ContentPack.PackEntry(
                id = e.getString("id"),
                type = ContentPack.EntryType.of(e.getString("type"))!!,
                kana = e.getString("kana"),
                romaji = e.getString("romaji"),
                write = e.getString("write"),
                cn = e.getString("cn"),
                en = e.getString("en"),
            )
        }
        return ContentPack.Pack(
            packId = o.getString("packId"),
            name = o.getString("name"),
            version = o.getString("version"),
            license = o.getString("license"),
            entries = out,
        )
    }

    private fun vectorSnapshot(v: JSONObject): Backup.Snapshot {
        val cards = (0 until v.getJSONArray("cards").length()).map { i ->
            val o = v.getJSONArray("cards").getJSONObject(i)
            CardState(
                o.getString("cardId"), o.getDouble("d"), o.getDouble("s"),
                o.getLong("dueAt"), o.getInt("reps"), o.getInt("lapses"),
                o.getInt("lastRating"), o.getLong("lastReviewedAt"),
            )
        }
        val reviews = (0 until v.getJSONArray("reviews").length()).map { i ->
            val o = v.getJSONArray("reviews").getJSONObject(i)
            Review(o.getLong("ts"), o.getString("day"), o.getString("cardId"), o.getString("skill"),
                o.getBoolean("correct"), o.getInt("rating"))
        }
        val settings = linkedMapOf<String, String>()
        v.getJSONObject("settings").keys().forEach { k -> settings[k] = v.getJSONObject("settings").getString(k) }
        val packs = (0 until v.getJSONArray("packs").length()).map { i ->
            parsePack(v.getJSONArray("packs").getJSONObject(i))
        }
        return Backup.Snapshot(
            exportedAt = v.getLong("exportedAt"),
            appVersion = v.getString("appVersion"),
            cards = cards,
            reviews = reviews,
            settings = settings,
            packs = packs,
            schema = v.getInt("schema"),
        )
    }

    @Test
    fun schema2_vectors_match_canonical_and_checksum() {
        val root = JSONObject(load("schema2_vectors.json"))
        val vectors = root.getJSONArray("vectors")
        assertEquals(3, vectors.length())
        for (i in 0 until vectors.length()) {
            val v = vectors.getJSONObject(i)
            val snap = vectorSnapshot(v)
            assertEquals("[${v.getString("name")}] canonical", v.getString("canonical"), Backup.canonical(snap))
            assertEquals("[${v.getString("name")}] checksum", v.getString("checksum"), checksumOf(snap))
        }
    }

    @Test
    fun schema2_vectors_round_trip_keep_packs_and_checksum() {
        val root = JSONObject(load("schema2_vectors.json"))
        val vectors = root.getJSONArray("vectors")
        for (i in 0 until vectors.length()) {
            val v = vectors.getJSONObject(i)
            val snap = vectorSnapshot(v)
            val back = Backup.decode(Backup.encode(snap))
            assertEquals("[${v.getString("name")}] 往返 checksum", v.getString("checksum"), checksumOf(back))
            assertEquals("[${v.getString("name")}] packs 数量", snap.packs.size, back.packs.size)
            assertEquals("[${v.getString("name")}] packs 内容", snap.packs, back.packs)
        }
    }

    @Test
    fun app_v2_sample_decodes_and_round_trips_checksum() {
        val raw = load("app-export-v2.sample.json")
        val decoded = Backup.decode(raw)
        assertEquals(2, decoded.schema)
        assertTrue(decoded.packs.size == 1)
        assertEquals("community-n5-addon", decoded.packs.first().packId)
        assertEquals(3, decoded.packs.first().entries.size)
        assertEquals(JSONObject(raw).getString("checksum"), checksumOf(decoded))
    }

    @Test
    fun web_v2_sample_with_empty_packs_decodes_and_round_trips() {
        val raw = load("web-export-v2.sample.json")
        val decoded = Backup.decode(raw)
        assertEquals(2, decoded.schema)
        assertTrue(decoded.packs.isEmpty())
        assertEquals(JSONObject(raw).getString("checksum"), checksumOf(decoded))
    }

    // ------------------------------------------------- 12 个 pack 错误码拒绝用例

    private fun entryObj(
        id: String = "w-addon-01",
        type: String = "word",
        write: String = "水",
        kana: String = "みず",
        romaji: String = "mizu",
        cn: String = "水",
        en: String = "water",
    ) = JSONObject().apply {
        put("id", id); put("type", type); put("write", write); put("kana", kana)
        put("romaji", romaji); put("cn", cn); put("en", en)
    }

    private fun packObj(
        packId: String = "alpha-pack",
        entries: List<JSONObject> = listOf(entryObj()),
        name: String = "Alpha Pack",
        version: String = "1.0",
        license: String = "CC BY-SA 3.0",
    ) = JSONObject().apply {
        put("packId", packId); put("name", name); put("version", version); put("license", license)
        put("entries", JSONArray(entries))
    }

    private fun baseSnapshot(): Backup.Snapshot = Backup.Snapshot(
        exportedAt = 1_800_000_123_456L,
        appVersion = "4.4.0-test",
        cards = emptyList(),
        reviews = emptyList(),
        settings = emptyMap(),
        packs = emptyList(),
        schema = 2,
    )

    private fun expectPackError(packsNode: Any, expectedCode: String) {
        val root = JSONObject(Backup.encode(baseSnapshot()))
        root.getJSONObject("data").put("packs", packsNode)
        try {
            Backup.decode(root.toString())
            throw AssertionError("应当拒绝这份备份，但解码成功了（$expectedCode）")
        } catch (e: Backup.BackupException) {
            assertEquals(expectedCode, e.code)
        }
    }

    @Test
    fun rejects_pack_validation_failures() {
        // 1. packs 不是数组
        expectPackError("not-array", "backup_err_packs_not_array")
        // 2. 内容包数量超上限
        val many = JSONArray()
        repeat(Backup.MAX_PACKS + 1) { i -> many.put(packObj(packId = "p$i")) }
        expectPackError(many, "backup_err_too_many_packs")
        // 3. 包不是对象
        expectPackError(JSONArray().put(1), "backup_err_pack_not_object")
        // 4. packId 非法
        expectPackError(JSONArray().put(packObj(packId = "")), "backup_err_pack_id")
        // 5. packId 重复
        expectPackError(
            JSONArray().put(packObj(packId = "dup")).put(packObj(packId = "dup")),
            "backup_err_pack_dup",
        )
        // 6. 名称/版本/许可字段非法
        expectPackError(JSONArray().put(packObj(name = "")), "backup_err_pack_field")
        // 7. entries 缺失 / 空数组
        val noEntries = JSONObject(packObj().toString()).apply { remove("entries") }
        expectPackError(JSONArray().put(noEntries), "backup_err_pack_entries")
        expectPackError(JSONArray().put(packObj(entries = emptyList())), "backup_err_pack_entries")
        // 8. 条目不是对象
        val entryNotObj = JSONObject(packObj().toString()).apply { put("entries", JSONArray().put(1)) }
        expectPackError(JSONArray().put(entryNotObj), "backup_err_pack_entry_not_object")
        // 9. 条目 id 非法
        expectPackError(JSONArray().put(packObj(entries = listOf(entryObj(id = "")))), "backup_err_pack_entry_id")
        // 10. 条目 id 重复
        expectPackError(
            JSONArray().put(packObj(entries = listOf(entryObj(id = "e1"), entryObj(id = "e1")))),
            "backup_err_pack_entry_dup",
        )
        // 11. 条目类型非法
        expectPackError(JSONArray().put(packObj(entries = listOf(entryObj(type = "SPEAK")))), "backup_err_pack_entry_type")
        // 12. 条目字段非法
        expectPackError(JSONArray().put(packObj(entries = listOf(entryObj(kana = "")))), "backup_err_pack_entry_field")
    }

    @Test
    fun schema1_backup_keeps_packs_empty_on_round_trip() {
        val raw = load("app-export.sample.json")
        val decoded = Backup.decode(raw)
        assertEquals(1, decoded.schema)
        assertTrue(decoded.packs.isEmpty())
        // 重新编码 v1 备份仍保持 schema1，checksum 与原文件一致（schema1 语义不变）
        assertEquals(JSONObject(raw).getString("checksum"), checksumOf(decoded))
    }
}
