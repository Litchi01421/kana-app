package com.kana.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * v3.3.0 国际化护栏（纯 JVM，毫秒级）：
 * 1) `values/strings.xml`（简中，默认）与 `values-en/strings.xml` 的键集合必须完全一致；
 * 2) 同一个键在两份资源里的格式化占位符（`%1$s` / `%1$d` / `%%`）必须一致，否则运行时会抛 MissingFormatArgument；
 * 3) 英文值不得为空、不得残留中文字符（语言名「简体中文」按惯例用母语写法，单独豁免）；
 * 4) 验收口径里点名的英文覆盖键（首页、主要入口、设置/家长设置、首启同意、通用按钮）必须都存在且与中文不同。
 */
class StringsConsistencyTest {

    private fun rootFile(rel: String): File =
        listOf(File(rel), File("../$rel"), File("app/$rel")).firstOrNull { it.exists() }
            ?: error("找不到 $rel（工作目录 ${File(".").absolutePath}）")

    private fun parse(rel: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(rootFile(rel))
        val out = LinkedHashMap<String, String>()
        val list = doc.getElementsByTagName("string")
        for (i in 0 until list.length) {
            val e = list.item(i) as Element
            val name = e.getAttribute("name")
            assertTrue("重复的字符串键：$name（$rel）", out.put(name, e.textContent) == null)
        }
        return out
    }

    /** v3.4.0：解析 `<plurals>` → name → (quantity → 文本)；同一文件里同名 plural 只允许出现一次。 */
    private fun parsePlurals(rel: String): Map<String, Map<String, String>> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(rootFile(rel))
        val out = LinkedHashMap<String, Map<String, String>>()
        val list = doc.getElementsByTagName("plurals")
        for (i in 0 until list.length) {
            val e = list.item(i) as Element
            val name = e.getAttribute("name")
            val items = LinkedHashMap<String, String>()
            val kids = e.getElementsByTagName("item")
            for (j in 0 until kids.length) {
                val it = kids.item(j) as Element
                assertTrue("重复的 quantity：$name/${it.getAttribute("quantity")}（$rel）", items.put(it.getAttribute("quantity"), it.textContent) == null)
            }
            assertTrue("重复的 plurals 键：$name（$rel）", out.put(name, items) == null)
        }
        return out
    }

    private val zh by lazy { parse("app/src/main/res/values/strings.xml") }
    private val en by lazy { parse("app/src/main/res/values-en/strings.xml") }
    private val tw by lazy { parse("app/src/main/res/values-zh-rTW/strings.xml") }
    private val ja by lazy { parse("app/src/main/res/values-ja/strings.xml") }
    private val zhPlural by lazy { parsePlurals("app/src/main/res/values/strings.xml") }
    private val enPlural by lazy { parsePlurals("app/src/main/res/values-en/strings.xml") }
    private val twPlural by lazy { parsePlurals("app/src/main/res/values-zh-rTW/strings.xml") }
    private val jaPlural by lazy { parsePlurals("app/src/main/res/values-ja/strings.xml") }

    /** v3.9.0：四套界面语言资源（简中默认 / en / zh-TW / ja）。 */
    private val allStrings: Map<String, Map<String, String>>
        get() = mapOf("zh" to zh, "en" to en, "zh-TW" to tw, "ja" to ja)
    private val allPlurals: Map<String, Map<String, Map<String, String>>>
        get() = mapOf("zh" to zhPlural, "en" to enPlural, "zh-TW" to twPlural, "ja" to jaPlural)

    private val forbiddenTerms = listOf("可商用", "MIT", "CC BY-NC-SA")

    @Test
    fun key_sets_are_identical() {
        val onlyZh = zh.keys - en.keys
        val onlyEn = en.keys - zh.keys
        assertTrue("仅中文有：$onlyZh", onlyZh.isEmpty())
        assertTrue("仅英文有：$onlyEn", onlyEn.isEmpty())
        assertEquals(zh.keys, en.keys)
        assertTrue("英文字符串数量应 ≥ 300（当前 ${en.size}）", en.size >= 300)
    }

    // ---------------------------------------------------------------- v3.9.0：四语言护栏

    @Test
    fun all_four_key_sets_are_identical() {
        allStrings.forEach { (loc, table) ->
            assertEquals("zh 与 $loc 键集合不一致", zh.keys, table.keys)
        }
        allPlurals.forEach { (loc, table) ->
            assertEquals("zh 与 $loc 的 plurals 键集合不一致", zhPlural.keys, table.keys)
        }
        assertTrue("四语言字符串数量应 ≥ 480（当前 ${zh.size}）", zh.size >= 480)
    }

    @Test
    fun all_four_placeholders_match_per_key() {
        val placeholder = Regex("%(\\d+)\\$[sd]")
        zh.forEach { (k, z) ->
            val zp = placeholder.findAll(z).map { it.value }.toSortedSet()
            allStrings.forEach { (loc, table) ->
                val p = placeholder.findAll(table.getValue(k)).map { it.value }.toSortedSet()
                assertEquals("「$k」$loc 占位符不一致：zh=$zp", zp, p)
            }
        }
        zhPlural.forEach { (k, z) ->
            val zp = placeholder.findAll(z.getValue("other")).map { it.value }.toSortedSet()
            allPlurals.forEach { (loc, table) ->
                val p = placeholder.findAll(table.getValue(k).getValue("other")).map { it.value }.toSortedSet()
                assertEquals("复数「$k」$loc 占位符不一致：zh=$zp", zp, p)
            }
        }
    }

    @Test
    fun all_four_values_non_empty_and_forbidden_free() {
        allStrings.forEach { (loc, table) -> assertStringTableClean(loc, table) }
        allPlurals.forEach { (loc, table) -> assertPluralTableClean(loc, table) }
    }

    @Test
    fun v420_no_residual_xml_entity_literals() {
        // textContent 已由 XML 解析器解码；若仍出现实体字面量，说明源资源被双重转义（如 &amp;gt; → 运行时显示 &gt;）
        val residualEntities = listOf("&gt;", "&lt;", "&amp;", "&quot;", "&apos;", "&#")
        val check: (String, String, String) -> Unit = { loc, key, v ->
            residualEntities.forEach { ent ->
                assertFalse("$loc「$key」出现未解析的实体字面量 $ent：$v", v.contains(ent))
            }
        }
        allStrings.forEach { (loc, table) ->
            table.forEach { (k, v) -> check(loc, k, v) }
        }
        allPlurals.forEach { (loc, table) ->
            table.forEach { (k, items) -> items.forEach { (q, v) -> check(loc, "$k/$q", v) } }
        }
    }

    private fun assertStringTableClean(loc: String, table: Map<String, String>) {
        table.forEach { (k, v) -> assertValueClean(loc, k, v) }
    }

    private fun assertPluralTableClean(loc: String, table: Map<String, Map<String, String>>) {
        table.forEach { (k, items) -> assertItemsClean(loc, k, items) }
    }

    private fun assertItemsClean(loc: String, k: String, items: Map<String, String>) {
        items.forEach { (q, v) -> assertValueClean("$k/$q", loc, v) }
    }

    private fun assertValueClean(loc: String, key: String, v: String) {
        assertTrue("$loc 「$key」为空", v.isNotBlank())
        forbiddenTerms.forEach { bad ->
            assertFalse("$loc 「$key」出现禁词 $bad", v.contains(bad))
        }
    }

    @Test
    fun language_names_use_native_script() {
        assertEquals("简体中文", zh.getValue("language_zh"))
        assertEquals("繁體中文", tw.getValue("language_zh_tw"))
        assertEquals("日本語", ja.getValue("language_ja"))
        // 英文 / 简体语言名在两套资源里保持母语写法
        assertEquals("English", en.getValue("language_en"))
    }

    @Test
    fun format_placeholders_match_per_key() {
        val placeholder = Regex("%(\\d+)\\$[sd]")
        zh.forEach { (k, v) ->
            val a = placeholder.findAll(v).map { it.value }.toSortedSet()
            val b = placeholder.findAll(en.getValue(k)).map { it.value }.toSortedSet()
            assertEquals("「$k」的占位符不一致：zh=$a en=$b", a, b)
        }
    }

    @Test
    fun english_values_are_non_empty_and_have_no_leftover_chinese() {
        // 语言名按惯例用母语写法（English / 简体中文），在两种界面语言下都显示同一串
        val allowedCjk = setOf("language_zh", "language_zh_tw", "language_ja")
        val cjk = Regex("[\\u4e00-\\u9fff]")
        en.forEach { (k, v) ->
            assertTrue("英文「$k」为空", v.isNotBlank())
            if (k !in allowedCjk) {
                assertFalse("英文「$k」残留中文：$v", cjk.containsMatchIn(v))
            }
        }
        zh.forEach { (k, v) -> assertTrue("中文「$k」为空", v.isNotBlank()) }
    }

    @Test
    fun mandated_english_coverage_keys_exist_and_differ() {
        // 验收口径点名：首页、四个以上主要入口、设置与家长设置、首启同意页、通用按钮与回执
        val mandated = listOf(
            // 首页
            "app_name", "home_subtitle", "home_today_tag", "home_start", "home_streak", "home_last_session",
            "home_offline", "home_cast_title", "home_section_continue",
            // 主要入口（首页六项 + 各屏标题）
            "entry_chart_title", "entry_stats_title", "entry_write_title", "entry_games_title",
            "entry_theater_title", "entry_settings_title",
            "write_title", "games_mole_title", "games_memory_title", "games_swap_title",
            "theater_hub_title", "stats_title", "chart_hiragana", "chart_katakana",
            // 家长设置 / 家长验证 / 家长报告
            "settings_title", "settings_tag_parent", "settings_language_title", "settings_backup_title",
            "settings_reduce_motion_title", "settings_about_title", "settings_reset_title",
            "gate_title", "gate_hint", "gate_wrong", "settings_report_title",
            // 首启同意页
            "consent_subtitle", "consent_card_title", "consent_point1", "consent_point5",
            "consent_check_text", "consent_agree", "consent_decline", "consent_privacy_title", "consent_terms_title",
            // 通用按钮与回执
            "common_back", "common_ok", "common_cancel", "common_confirm", "common_done", "common_close",
            "common_next", "common_prev", "common_got_it", "common_home",
            // 内容层语言说明 / 设置页说明
            "settings_language_desc",
        )
        mandated.forEach { k ->
            // home_offline 自 v3.4.0 起是 <plurals>（"待同步 %d 条"），其余按键均为 <string>
            if (zhPlural.containsKey(k)) {
                assertTrue("英文缺少同名 plurals：$k", enPlural.containsKey(k))
                assertNotEquals("「$k」英文不能与中文相同", zhPlural.getValue(k)["other"], enPlural.getValue(k)["other"])
            } else {
                assertTrue("缺少验收点名的键：$k", zh.containsKey(k))
                assertNotEquals("「$k」英文不能与中文相同", zh.getValue(k), en.getValue(k))
            }
        }
    }

    @Test
    fun english_labels_read_like_english() {
        // 抽查几条关键按钮，防止被误写成中文或空壳
        assertEquals("Start learning", en["home_start"])
        assertEquals("Cancel", en["common_cancel"])
        assertEquals("Agree and start", en["consent_agree"])
        assertEquals("Parent Settings", en["settings_title"])
        assertEquals("Back", en["common_back"])
        assertEquals("Kana chart", en["entry_chart_title"])
        assertEquals("开始学习", zh["home_start"])
        assertEquals("家长设置", zh["settings_title"])
    }


    // ---------------------------------------------------------------- v3.4.0：<plurals> 护栏

    @Test
    fun plurals_key_sets_and_quantities_are_valid() {
        assertTrue("应有 <plurals>（v3.4.0 起 ≥ 34 条），当前 ${zhPlural.size}", zhPlural.size >= 34)
        assertEquals("zh/en 的 plurals 键集合必须一致", zhPlural.keys, enPlural.keys)
        zhPlural.forEach { (k, items) ->
            assertTrue("中文「$k」必须有 other", items.containsKey("other"))
            assertTrue("中文「$k」的 other 不能为空", items.getValue("other").isNotBlank())
            val e = enPlural.getValue(k)
            assertTrue("英文「$k」必须有 one", e.containsKey("one"))
            assertTrue("英文「$k」必须有 other", e.containsKey("other"))
            assertTrue("英文「$k」的 one 不能为空", e.getValue("one").isNotBlank())
            assertTrue("英文「$k」的 other 不能为空", e.getValue("other").isNotBlank())
            // 多数英文 one 与 other 形式不同（kana/answered/watched 这类同形词除外）
            val sameForm = setOf(
                "plan_note_gate", "stats_today_ratio", "report_hint_today_q", "report_tip_all_watched",
                "report_tip_watch", "chart_mastered", "games_pool_prefix", "games_stat_line",
                "games_matched_of", "games_cleared_of", "theater_watched", "milestone_clear",
            )
            if (k !in sameForm) {
                assertNotEquals("英文「$k」的 one 与 other 应不同", e.getValue("one"), e.getValue("other"))
            }
        }
        // <string> 键不能再同时出现在 <plurals> 里（避免 getString / getQuantityString 混用）
        assertTrue("<string> 与 <plurals> 键不应重叠", (zh.keys intersect zhPlural.keys).isEmpty())
    }

    @Test
    fun plurals_placeholders_and_english_text_are_consistent() {
        val placeholder = Regex("%(\\d+)\\$[sd]")
        val cjk = Regex("[\\u4e00-\\u9fff]")
        zhPlural.forEach { (k, z) ->
            val e = enPlural.getValue(k)
            val zp = placeholder.findAll(z.getValue("other")).map { it.value }.toSortedSet()
            val epOther = placeholder.findAll(e.getValue("other")).map { it.value }.toSortedSet()
            val epOne = placeholder.findAll(e.getValue("one")).map { it.value }.toSortedSet()
            assertEquals("「$k」zh other 与 en other 占位符不一致", zp, epOther)
            assertEquals("「$k」en one 与 en other 占位符不一致", epOther, epOne)
            listOf("one", "other").forEach { q ->
                assertFalse("英文 plurals「$k/$q」残留中文：${e.getValue(q)}", cjk.containsMatchIn(e.getValue(q)))
            }
            assertFalse("中文 plurals「$k」残留英文句号以外的意外内容", z.getValue("other").contains("  "))
        }
    }

    @Test
    fun v340_backup_error_keys_cover_every_code_used_in_core() {
        // core/Backup.kt 与 data/BackupIo.kt 里抛出的每一个错误码，必须在 zh / en 两份资源里都有对应文案
        val codeRe = Regex("\"(backup_err_[a-z0-9_]+)\"")
        val used = LinkedHashSet<String>()
        listOf("app/src/main/java/com/kana/app/core/Backup.kt", "app/src/main/java/com/kana/app/data/BackupIo.kt").forEach { rel ->
            val text = rootFile(rel).readText()
            codeRe.findAll(text).forEach { used += it.groupValues[1] }
        }
        assertTrue("应至少扫到 30 个错误码，实际 ${used.size}", used.size >= 30)
        used.forEach { code ->
            allStrings.forEach { (loc, table) ->
                assertTrue("解析侧用了错误码 $code，但 $loc/strings.xml 没有它", table.containsKey(code))
            }
            assertNotEquals("「$code」英文不能与中文相同", zh.getValue(code), en.getValue(code))
        }
        // BackupUi 的兜底文案也在资源里
        assertTrue(zh.containsKey("backup_err_unreadable"))
        assertFalse("英文兜底文案不能残留中文", cjkAny(en.getValue("backup_err_unreadable")))
    }

    @Test
    fun v400_pack_error_keys_cover_every_code_used_in_core() {
        // core/ContentPack.kt 里抛出的每一个 pack_err_* 错误码，必须在四语言资源里都有对应文案
        val codeRe = Regex("\"(pack_err_[a-z0-9_]+)\"")
        val used = LinkedHashSet<String>()
        listOf("app/src/main/java/com/kana/app/core/ContentPack.kt").forEach { rel ->
            codeRe.findAll(rootFile(rel).readText()).forEach { used += it.groupValues[1] }
        }
        assertTrue("应至少扫到 10 个包错误码，实际 ${used.size}", used.size >= 10)
        used.forEach { code ->
            allStrings.forEach { (loc, table) ->
                assertTrue("解析侧用了包错误码 $code，但 $loc/strings.xml 没有它", table.containsKey(code))
            }
            assertNotEquals("「$code」英文不能与中文相同", zh.getValue(code), en.getValue(code))
        }
    }

    private fun cjkAny(s: String): Boolean = s.any { it in '\u4e00'..'\u9fff' }
}
