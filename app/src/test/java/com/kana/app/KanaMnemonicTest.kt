package com.kana.app

import com.kana.app.data.ContentRepository
import com.kana.app.ui.originOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 字源记忆法（v0.4 学习增强）正确性：
 * - 142 个假名（含浊音/半浊音）都必须能给出字源提示，不能有「无提示」的漏网字；
 * - 平假名查草书汉字、片假名查偏旁汉字；
 * - 浊音/半浊音回落到基础假名并说明「浊点 / 半浊点」；清音 derivedFrom 必须为 null。
 */
class KanaMnemonicTest {

    private val units by lazy {
        val file = listOf(
            File("src/main/assets/content.json"),
            File("app/src/main/assets/content.json"),
        ).first { it.exists() }
        ContentRepository.parse(file.readText())
    }

    @Test
    fun every_unit_has_an_origin_hint() {
        val missing = units.filter { originOf(it.ch, it.romaji) == null }
        assertTrue("存在没有字源提示的假名：${missing.map { it.ch }}", missing.isEmpty())
        assertTrue(
            "字源提示过短：${units.filter { (originOf(it.ch, it.romaji)?.hint?.length ?: 0) < 8 }.map { it.ch }}",
            units.all { (originOf(it.ch, it.romaji)?.hint?.length ?: 0) >= 8 },
        )
    }

    @Test
    fun hiragana_uses_cursive_kanji_and_katakana_uses_radicals() {
        val a = originOf("あ", "a")!!
        assertEquals("安", a.kanji)
        assertTrue(a.hint.contains("安") && a.hint.contains("草书"))
        assertNull("清音不得带 derivedFrom", a.derivedFrom)

        val ka = originOf("ア", "a")!!
        assertEquals("阿", ka.kanji)
        assertTrue(ka.hint.contains("阿") && ka.hint.contains("片假名"))
        assertNull(ka.derivedFrom)

        assertEquals("加", originOf("か", "ka")!!.kanji)
        assertEquals("加", originOf("カ", "ka")!!.kanji)
        assertEquals("川", originOf("つ", "tsu")!!.kanji)
        assertEquals("川", originOf("ツ", "tsu")!!.kanji)
    }

    @Test
    fun voiced_and_semi_voiced_derive_from_base_kana() {
        val ga = originOf("が", "ga")!!
        assertEquals("加", ga.kanji)
        assertEquals('か', ga.derivedFrom)
        assertTrue(ga.hint, ga.hint.contains("「か」") && ga.hint.contains("浊点") && ga.hint.contains("ga"))

        val pa = originOf("ぱ", "pa")!!
        assertEquals("波", pa.kanji)   // 字源跟着基础假名「は」→ 汉字「波」
        assertEquals('は', pa.derivedFrom)
        assertTrue(pa.hint, pa.hint.contains("半浊点") && pa.hint.contains("pa"))

        val va = originOf("ヴ", "vu")!!
        assertEquals('ウ', va.derivedFrom)
        assertEquals("宇", va.kanji)
        assertNotNull(originOf("ぼ", "bo"))
        assertNotNull(originOf("ぽ", "po"))
    }

    @Test
    fun unknown_char_returns_null_instead_of_fake_data() {
        assertNull(originOf(""))
        assertNull(originOf("A", "a"))
        assertNull(originOf("漢", "kan"))
    }
}