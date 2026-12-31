package com.kana.app

import com.kana.app.core.Backup
import com.kana.app.core.CardState
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * v3.2.0 学习进度备份（纯 JVM，不依赖 Android）：编码 / 解码 / 校验和 / schema / 白名单 / 上限。
 *
 * 重点不是"能 round-trip"，而是**畸形或恶意输入必须被明确拒绝**，且拒绝原因是家长能看懂的中文。
 */
class BackupTest {

    private fun card(
        id: String = "h3042:RECOG",
        d: Double = 3.25,
        s: Double = 18.5,
        dueAt: Long = 1_800_000_000_000L,
        reps: Int = 4,
        lapses: Int = 1,
        lastRating: Int = 3,
        lastReviewedAt: Long = 1_799_000_000_000L,
    ) = CardState(id, d, s, dueAt, reps, lapses, lastRating, lastReviewedAt)

    private fun review(
        ts: Long = 1_799_000_000_000L,
        day: String = "2026-12-25",
        cardId: String = "h3042:RECOG",
        skill: String = "RECOG",
        correct: Boolean = true,
        rating: Int = 3,
    ) = Backup.Review(ts, day, cardId, skill, correct, rating)

    private fun snapshot(
        cards: List<CardState> = listOf(card()),
        reviews: List<Backup.Review> = listOf(review()),
        settings: Map<String, String> = mapOf("new_limit" to "4", "bgm" to "0", "theater_done" to "e01,e02"),
    ) = Backup.Snapshot(
        exportedAt = 1_800_000_123_456L,
        appVersion = "3.2.0-oss",
        cards = cards,
        reviews = reviews,
        settings = settings,
    )

    private fun expectFail(raw: String, vararg mustContain: String): String {
        try {
            Backup.decode(raw)
            fail("应当拒绝这份备份，但解码成功了")
        } catch (e: Backup.BackupException) {
            val msg = e.message ?: ""
            for (k in mustContain) assertTrue("错误文案「$msg」应包含「$k」", msg.contains(k))
            return msg
        }
        throw AssertionError("unreachable")
    }

    @Test
    fun encode_decode_roundtrip_preserves_everything() {
        val src = snapshot()
        val json = Backup.encode(src)
        val back = Backup.decode(json)

        assertEquals(Backup.SCHEMA, back.schema)
        assertEquals("3.2.0-oss", back.appVersion)
        assertEquals(src.exportedAt, back.exportedAt)
        assertEquals(src.cards, back.cards)
        assertEquals(src.reviews, back.reviews)
        assertEquals(src.settings, back.settings)

        // 文件是自描述 JSON：app / schema / checksum / data 四个关键字段齐全
        val root = JSONObject(json)
        assertEquals("kana-app", root.getString("app"))
        assertEquals(2, root.getInt("schema"))
        assertTrue(root.getString("checksum").startsWith("sha256:"))
        assertTrue(root.getJSONObject("data").getJSONArray("cards").length() == 1)
        assertTrue(root.getJSONObject("data").getJSONArray("reviews").length() == 1)
        assertTrue(root.getJSONObject("data").getJSONArray("settings").length() == 3)
    }

    @Test
    fun empty_snapshot_roundtrips_and_is_reported_empty() {
        val back = Backup.decode(Backup.encode(snapshot(cards = emptyList(), reviews = emptyList(), settings = emptyMap())))
        assertTrue(back.isEmpty)
        assertTrue(back.cards.isEmpty() && back.reviews.isEmpty() && back.settings.isEmpty())
    }

    @Test
    fun checksum_survives_reformatting_but_detects_tampering() {
        val json = Backup.encode(snapshot())
        // 只改 JSON 空白与键序（重新序列化）→ 语义不变 → 校验仍然通过
        val reformatted = JSONObject(json).toString()
        assertEquals(snapshot().cards, Backup.decode(reformatted).cards)

        // 改一个数值（把稳定度 18.5 → 99.5）→ 校验失败
        val tampered = json.replace("\"s\": 18.5", "\"s\": 99.5")
        assertFalse("测试前提：确实改到了数值", tampered == json)
        expectFail(tampered, "校验失败")

        // 删掉校验值本身 → 拒绝
        val noChecksum = JSONObject(json).apply { remove("checksum") }.toString()
        expectFail(noChecksum, "缺少校验值")
    }

    @Test
    fun rejects_files_that_are_not_ours_or_not_json_or_without_schema() {
        expectFail("", "空的")
        expectFail("not json at all", "不是有效的 JSON")
        expectFail("[1,2,3]", "不是有效的 JSON")

        // 别的 App 的 JSON
        val otherApp = JSONObject().put("app", "other-app").put("schema", 1).toString()
        expectFail(otherApp, "不是「小新假名大冒险」")

        // 缺 schema
        val noSchema = JSONObject(Backup.encode(snapshot())).apply { remove("schema") }.toString()
        expectFail(noSchema, "缺少版本号")

        // 缺 data 段
        val noData = JSONObject(Backup.encode(snapshot())).apply { remove("data") }.toString()
        expectFail(noData, "缺少 data")
    }

    @Test
    fun newer_schema_is_rejected_with_upgrade_hint() {
        val newer = JSONObject(Backup.encode(snapshot())).put("schema", Backup.SCHEMA + 1).toString()
        val msg = expectFail(newer, "更新版本", "请先升级 App")
        assertTrue(msg.contains("${Backup.SCHEMA + 1}"))
    }

    @Test
    fun rejects_invalid_cards() {
        fun tamperedCard(block: (JSONObject) -> Unit): String {
            val root = JSONObject(Backup.encode(snapshot()))
            block(root.getJSONObject("data").getJSONArray("cards").getJSONObject(0))
            // 即使重新计算校验和也没用：字段校验先于校验和
            return root.toString()
        }
        expectFail(tamperedCard { it.put("cardId", "h3042") }, "cardId", "第 1 张卡片")
        expectFail(tamperedCard { it.put("cardId", "h3042:BOGUS") }, "技能后缀")
        expectFail(tamperedCard { it.put("reps", -1) }, "reps")
        expectFail(tamperedCard { it.put("lapses", -3) }, "lapses")
        expectFail(tamperedCard { it.put("lastRating", 9) }, "lastRating")
        expectFail(tamperedCard { it.put("d", 0.0) }, "难度 d")
        expectFail(tamperedCard { it.put("s", 99999.0) }, "稳定度 s")
        expectFail(tamperedCard { it.put("dueAt", -5) }, "dueAt")

        // 重复的卡片 id
        val dup = JSONObject(Backup.encode(snapshot()))
        val cards = dup.getJSONObject("data").getJSONArray("cards")
        cards.put(JSONObject(cards.getJSONObject(0).toString()))
        expectFail(dup.toString(), "重复")
    }

    @Test
    fun rejects_invalid_reviews() {
        fun tamperedReview(block: (JSONObject) -> Unit): String {
            val root = JSONObject(Backup.encode(snapshot()))
            block(root.getJSONObject("data").getJSONArray("reviews").getJSONObject(0))
            return root.toString()
        }
        expectFail(tamperedReview { it.put("day", "2026/12/25") }, "YYYY-MM-DD")
        expectFail(tamperedReview { it.put("day", "2026-02-31") }, "不是真实日期")
        expectFail(tamperedReview { it.put("rating", 5) }, "rating")
        expectFail(tamperedReview { it.put("rating", 0) }, "rating")
        expectFail(tamperedReview { it.put("skill", "SPEAK") }, "skill")
        expectFail(tamperedReview { it.put("ts", 0) }, "ts")
        expectFail(tamperedReview { it.put("cardId", "") }, "cardId")
    }

    @Test
    fun settings_whitelist_blocks_consent_and_unknown_keys() {
        // 编码端：即便有人把 consent_v1 塞进 Snapshot，也不会被写进备份文件
        val json = Backup.encode(snapshot(settings = mapOf("consent_v1" to "1", "new_limit" to "4", "evil" to "x")))
        assertFalse("备份绝不能带监护人同意标记", json.contains("consent_v1"))
        assertFalse("备份不能带未知设置键", json.contains("evil"))
        assertTrue(json.contains("new_limit"))
        assertEquals(setOf("new_limit"), Backup.decode(json).settings.keys)

        fun withSetting(pair1: String, pair2: String): String {
            val root = JSONObject(Backup.encode(snapshot()))
            val arr = root.getJSONObject("data").getJSONArray("settings")
            arr.put(org.json.JSONArray().put(pair1).put(pair2))
            return root.toString()
        }
        expectFail(withSetting("consent_v1", "1"), "不支持的设置项")
        expectFail(withSetting("new_limit", "999"), "new_limit", "允许取值")
        expectFail(withSetting("theater_speed", "fast"), "theater_speed")
        expectFail(withSetting("theater_done", "e01,not-an-episode"), "剧集")
        expectFail(withSetting("reduce_motion", "yes"), "reduce_motion")
    }

    @Test
    fun encode_silently_drops_dirty_rows_so_export_never_fails() {
        val dirty = snapshot(
            cards = listOf(card(), card(id = "bad", reps = -1), card(id = "h3044:RECOG")),
            reviews = listOf(review(), review(day = "bad-day"), review(rating = 9)),
            settings = mapOf("new_limit" to "6", "new_limit_x" to "1"),
        )
        val back = Backup.decode(Backup.encode(dirty))
        assertEquals(listOf("h3042:RECOG", "h3044:RECOG"), back.cards.map { it.cardId }.sorted())
        assertEquals(1, back.reviews.size)
        assertEquals(mapOf("new_limit" to "6"), back.settings)
    }

    @Test
    fun rejects_oversized_payloads() {
        val huge = "x".repeat(Backup.MAX_BYTES + 1)
        expectFail(huge, "过大")
    }

    @Test
    fun review_and_card_skill_ids_accept_all_three_skills() {
        val cards = Skill.entries.map { skill -> card(id = cardIdOf("h3042", skill)) }
        val reviews = Skill.entries.map { skill -> review(cardId = cardIdOf("h3042", skill), skill = skill.name) }
        val back = Backup.decode(Backup.encode(snapshot(cards = cards, reviews = reviews)))
        assertEquals(3, back.cards.size)
        assertEquals(3, back.reviews.size)
    }

    /** v3.4.0：每个拒绝路径都必须带稳定错误码（UI 按 code 取本地化文案，英文界面不会漏中文）。 */
    @Test
    fun every_rejection_carries_a_stable_code_for_localized_ui() {
        fun code(raw: String): String = try {
            Backup.decode(raw)
            throw AssertionError("应当拒绝这份备份，但解码成功了")
        } catch (e: Backup.BackupException) {
            e.code
        }
        val base = Backup.encode(snapshot())
        fun data(block: (JSONObject) -> Unit): String = JSONObject(base).also { block(it.getJSONObject("data")) }.toString()
        fun card0(block: (JSONObject) -> Unit): String = data { it.getJSONArray("cards").getJSONObject(0).also(block) }
        fun review0(block: (JSONObject) -> Unit): String = data { it.getJSONArray("reviews").getJSONObject(0).also(block) }
        fun setting(pair: org.json.JSONArray): String = data { it.getJSONArray("settings").put(pair) }
        fun pair(k: String, v: String): org.json.JSONArray = org.json.JSONArray().put(k).put(v)

        val cases = listOf(
            "" to "backup_err_empty",
            "not json at all" to "backup_err_not_json",
            JSONObject().put("app", "other-app").put("schema", 1).toString() to "backup_err_not_kana",
            JSONObject(base).apply { remove("schema") }.toString() to "backup_err_no_schema",
            JSONObject(base).put("schema", Backup.SCHEMA + 1).toString() to "backup_err_newer_schema",
            JSONObject(base).apply { remove("data") }.toString() to "backup_err_no_data",
            JSONObject(base).apply { remove("checksum") }.toString() to "backup_err_no_checksum",
            base.replace("\"s\": 18.5", "\"s\": 99.5") to "backup_err_checksum",
            data { it.put("cards", org.json.JSONArray().put(1)) } to "backup_err_card_not_object",
            card0 { it.put("cardId", "") } to "backup_err_card_id_missing",
            card0 { it.put("cardId", "h3042") } to "backup_err_card_id_skill",
            card0 { it.put("d", 0.0) } to "backup_err_card_d",
            card0 { it.put("s", 99999.0) } to "backup_err_card_s",
            card0 { it.put("dueAt", -5) } to "backup_err_card_due",
            card0 { it.put("reps", -1) } to "backup_err_card_reps",
            card0 { it.put("lapses", -3) } to "backup_err_card_lapses",
            card0 { it.put("lastRating", 9) } to "backup_err_card_last_rating",
            card0 { it.put("lastReviewedAt", -2) } to "backup_err_card_last_reviewed",
            data { it.getJSONArray("cards").put(JSONObject(it.getJSONArray("cards").getJSONObject(0).toString())) } to "backup_err_card_dup",
            data { it.put("reviews", org.json.JSONArray().put(1)) } to "backup_err_review_not_object",
            review0 { it.put("ts", 0) } to "backup_err_review_ts",
            review0 { it.put("day", "2026/12/25") } to "backup_err_review_day_fmt",
            review0 { it.put("day", "2026-02-31") } to "backup_err_review_day_real",
            review0 { it.put("cardId", "") } to "backup_err_review_card_id",
            review0 { it.put("skill", "SPEAK") } to "backup_err_review_skill",
            review0 { it.put("rating", 5) } to "backup_err_review_rating",
            setting(org.json.JSONArray().put("new_limit")) to "backup_err_setting_not_pair",
            setting(pair("evil", "x")) to "backup_err_setting_unsupported",
            setting(pair("theater_done", "e01,not-an-episode")) to "backup_err_setting_theater_list",
            setting(pair("theater_done", "e01,e01")) to "backup_err_setting_theater_dup",
            setting(pair("new_limit", "999")) to "backup_err_setting_value",
            setting(pair("bgm", "x".repeat(3000))) to "backup_err_setting_too_long",
            setting(pair("bgm", "1\u0000")) to "backup_err_setting_ctrl",
        )
        cases.forEach { (raw, expected) -> assertEquals("错误码不符（case=${cases.indexOfFirst { it.first == raw }}）", expected, code(raw)) }

        val manyCards = data {
            val arr = org.json.JSONArray()
            repeat(Backup.MAX_CARDS + 1) { i -> arr.put(JSONObject().put("cardId", "x$i:RECOG")) }
            it.put("cards", arr)
        }
        assertEquals("backup_err_too_many_cards", code(manyCards))
        assertEquals("backup_err_too_big", code("x".repeat(Backup.MAX_BYTES + 1)))
        // 用例表里每个语义路径一个独立错误码（33 条 + 上方 2 条上限类 = 35 个不同错误码）
        val codes = (cases.map { it.second } + listOf("backup_err_too_many_cards", "backup_err_too_big")).toSet()
        assertEquals("语义路径数", 35, codes.size)
        assertTrue(codes.all { it.startsWith("backup_err_") })
    }
}
