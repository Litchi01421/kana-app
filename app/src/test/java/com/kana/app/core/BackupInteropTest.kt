package com.kana.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.security.MessageDigest

/**
 * v4.3.0 备份互通契约单测（APP Kotlin `Backup.kt` ↔ WEB TS `backup.ts` 共用夹具，位于 `src/test/resources/contract/`）。
 *
 * 契约口径（与 `Backup.kt` 实现一致，不在此放宽或新增规则）：
 * - canonical = `schema=1\napp=kana-app\n` + 卡片行 + 复习行 + 设置行（settings 按 key 排序）；
 * - checksum = `sha256:` + hex(sha256(utf8(canonical)))；
 * - 卡片按 cardId 排序、复习按 (ts, cardId, skill, rating) 排序、settings 按 key 排序。
 *
 * `tricky-doubles` 向量只用于锁定 double 格式化与 canonical/checksum 规则：其 d/s 取了超出 FSRS 合法区间的
 * 极端小数，编码端会按既定规则静默丢弃，因此该向量不做 encode/decode 往返（夹具生成器注明「仅测 canonical/checksum」）。
 */
class BackupInteropTest {

    private fun loadResource(name: String): String {
        val url = requireNotNull(javaClass.classLoader).getResource("contract/$name")
        assertNotNull("夹具 contract/$name 应存在", url)
        return url.readText(Charsets.UTF_8)
    }

    private fun sha256Hex(text: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private fun checksumOf(snapshot: Backup.Snapshot): String =
        "sha256:" + sha256Hex(Backup.canonical(snapshot))

    private fun cardsOf(arr: JSONArray): List<CardState> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        CardState(
            cardId = o.getString("cardId"),
            d = o.getDouble("d"),
            s = o.getDouble("s"),
            dueAt = o.getLong("dueAt"),
            reps = o.getInt("reps"),
            lapses = o.getInt("lapses"),
            lastRating = o.getInt("lastRating"),
            lastReviewedAt = o.getLong("lastReviewedAt"),
        )
    }

    private fun reviewsOf(arr: JSONArray): List<Backup.Review> = (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Backup.Review(
            ts = o.getLong("ts"),
            day = o.getString("day"),
            cardId = o.getString("cardId"),
            skill = o.getString("skill"),
            correct = o.getBoolean("correct"),
            rating = o.getInt("rating"),
        )
    }

    private fun settingsOf(arr: JSONArray): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        (0 until arr.length()).forEach { i ->
            val pair = arr.getJSONArray(i)
            map[pair.getString(0)] = pair.getString(1)
        }
        return map
    }

    private fun snapshotOf(vec: JSONObject, rootSchema: Int): Backup.Snapshot = Backup.Snapshot(
        exportedAt = vec.getLong("exportedAt"),
        appVersion = vec.getString("appVersion"),
        cards = cardsOf(vec.getJSONArray("cards")),
        reviews = reviewsOf(vec.getJSONArray("reviews")),
        settings = vec.getJSONObject("settings").let { s ->
            val map = LinkedHashMap<String, String>()
            s.keys().forEach { k -> map[k] = s.getString(k) }
            map
        },
        packs = emptyList(),
        schema = rootSchema,
    )

    /** double_oracle：逐条锁定 Java/Kotlin `Double.toString` 形态。 */
    @Test
    fun double_oracle_matches_java_double_to_string() {
        val root = JSONObject(loadResource("canonical_vectors.json"))
        val oracle = root.getJSONArray("double_oracle")
        (0 until oracle.length()).forEach { i ->
            val entry = oracle.getJSONArray(i)
            val value = entry.getDouble(0)
            val expected = entry.getString(1)
            assertEquals("double oracle 第 $i 条格式化不符", expected, value.toString())
        }
    }

    /** 三个向量：canonical 文本与 checksum 必须逐字节一致；合法样例另做 encode/decode 往返。 */
    @Test
    fun canonical_vectors_match_checksum_and_roundtrip() {
        val root = JSONObject(loadResource("canonical_vectors.json"))
        val rootSchema = root.optInt("schema", Backup.SCHEMA)
        val vectors = root.getJSONArray("vectors")
        (0 until vectors.length()).forEach { i ->
            val vec = vectors.getJSONObject(i)
            val snapshot = snapshotOf(vec, rootSchema)

            // canonical 文本与 checksum 规则（tricky 也在此锁定）
            assertEquals("vector=${vec.getString("name")} canonical 不符", vec.getString("canonical"), Backup.canonical(snapshot))
            assertEquals("vector=${vec.getString("name")} checksum 不符", vec.getString("checksum"), checksumOf(snapshot))

            if (vec.getString("name") == "tricky-doubles") return@forEach

            // 合法样例：encode → decode 往返，cards/reviews/settings 一致，且重算 checksum 与夹具一致
            val encoded = Backup.encode(snapshot)
            val decoded = Backup.decode(encoded)
            assertEquals("cards 往返不符", snapshot.cards, decoded.cards)
            assertEquals("reviews 往返不符", snapshot.reviews, decoded.reviews)
            assertEquals("settings 往返不符", snapshot.settings, decoded.settings)
            assertEquals(
                "encode(decoded) checksum 不符",
                vec.getString("checksum"),
                JSONObject(Backup.encode(decoded)).getString("checksum"),
            )
        }
    }

    /** APP / WEB 导出样例：`Backup.decode` 成功，字段与 JSON data 逐项相等，重算 checksum 与文件一致。 */
    @Test
    fun exported_samples_decode_with_matching_data_and_checksum() {
        listOf("app-export.sample.json", "web-export.sample.json").forEach { file ->
            val root = JSONObject(loadResource(file))
            val data = root.getJSONObject("data")
            val snapshot = Backup.decode(root.toString())

            assertEquals("[$file] cards 不符", cardsOf(data.getJSONArray("cards")), snapshot.cards)
            assertEquals("[$file] reviews 不符", reviewsOf(data.getJSONArray("reviews")), snapshot.reviews)
            assertEquals("[$file] settings 不符", settingsOf(data.getJSONArray("settings")), snapshot.settings)
            assertEquals("[$file] appVersion 不符", root.getString("appVersion"), snapshot.appVersion)
            assertEquals("[$file] exportedAt 不符", root.getLong("exportedAt"), snapshot.exportedAt)

            val reencoded = JSONObject(Backup.encode(snapshot))
            assertEquals("[$file] 重算 checksum 不符", root.getString("checksum"), reencoded.getString("checksum"))
        }
    }
}
