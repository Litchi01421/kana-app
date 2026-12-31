package com.kana.app

import com.kana.app.ui.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * v3.9.0 语言枚举 / 落库键 / 备份白名单一致性（纯 JVM 毫秒级）：
 * - 五个选项（system / zh / en / zh-TW / ja）可往返解析；未知键回退 SYSTEM；
 * - 手动语言映射到正确的 [Locale]；
 * - Backup 导出白名单里的 language 取值与枚举键一致（五值齐全）。
 */
class L10nLanguageTest {

    private fun sourceFile(rel: String): File =
        listOf(File(rel), File("../$rel"), File("app/$rel")).firstOrNull { it.exists() }
            ?: error("找不到 $rel")

    @Test
    fun language_keys_round_trip_and_unknown_falls_back_to_system() {
        val expected = listOf("system", "zh", "en", "zh-TW", "ja")
        assertEquals("枚举选项数量应为 5", expected.size, AppLanguage.entries.size)
        expected.forEach { key ->
            val parsed = AppLanguage.fromKey(key)
            assertEquals(key, parsed.key)
        }
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromKey(null))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromKey("bogus-locale"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromKey(""))
    }

    @Test
    fun manual_languages_map_to_correct_locale() {
        assertEquals(Locale.SIMPLIFIED_CHINESE, AppLanguage.ZH.locale())
        assertEquals(Locale.ENGLISH, AppLanguage.EN.locale())
        assertEquals(Locale.TRADITIONAL_CHINESE, AppLanguage.ZH_TW.locale())
        assertEquals(Locale.JAPAN, AppLanguage.JA.locale())
    }

    @Test
    fun backup_language_whitelist_matches_enum_keys() {
        val text = sourceFile("app/src/main/java/com/kana/app/core/Backup.kt").readText()
        val m = Regex("\"language\" to setOf\\(([^)]*)\\)").find(text)
        assertNotNull("Backup.kt 应存在 language 白名单", m)
        val whitelist = m!!.groupValues[1]
        listOf("system", "zh", "en", "zh-TW", "ja").forEach { value ->
            assertTrue("language 白名单缺少 $value", whitelist.contains("\"$value\""))
        }
    }
}
