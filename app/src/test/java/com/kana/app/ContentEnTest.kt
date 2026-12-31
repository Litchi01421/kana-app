package com.kana.app

import com.kana.app.core.Confusables
import com.kana.app.core.ContentEn
import com.kana.app.core.Vocab
import com.kana.app.ui.originOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.4.0 国际化二期（内容层英文）一致性：
 * - 字源记忆法 46 平假名 + 46 片假名：英文提示与 ContentEn 一一对应，去「」后无中文/全角标点；
 * - 浊音 / 半浊音英文模板；中文原文一字不改（回归守护）；
 * - 例词 135 条：en 非空、与 ContentEn.VOCAB_EN 一一对应、无中文残留、不与 cn 相同；
 * - 形近对比卡 12 组：hintEn 非空、一一对应、无中文残留；
 * - ContentEn 各 Map 无多余键。
 */
class ContentEnTest {

    private val hiragana = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"
    private val katakana = "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲン"

    /** 去掉「」内的汉字引用后应无任何 CJK 汉字 / 全角标点（假名允许保留：假名本身就是教学内容）。 */
    private fun assertNoChinese(text: String, what: String) {
        val stripped = Regex("「[^」]*」").replace(text, "")
        val bad = stripped.filter { ch ->
            (ch in '\u4E00'..'\u9FFF') || ch in "，。；：、！？（）“”‘’"
        }
        assertTrue("$what 含残留中文/全角标点: $bad  in  $text", bad.isEmpty())
        assertFalse("$what 为空", text.isBlank())
        assertFalse("$what 含占位/未翻译标记", text.contains("TODO") || text.contains("??"))
    }

    @Test
    fun mnemonic_maps_cover_all_46_hiragana_and_46_katakana() {
        assertEquals(46, hiragana.length)
        assertEquals(46, katakana.length)
        assertEquals("MNEMONIC_HIRA 条目数", 46, ContentEn.MNEMONIC_HIRA.size)
        assertEquals("MNEMONIC_KATA 条目数", 46, ContentEn.MNEMONIC_KATA.size)

        for (ch in hiragana) {
            val en = originOf(ch.toString(), "", english = true)
            assertNotNull("平假名 $ch 英文提示缺失", en)
            assertEquals("平假名 $ch 英文提示未走 ContentEn", ContentEn.MNEMONIC_HIRA[ch], en!!.hint)
            assertNoChinese(en.hint, "平假名 $ch 英文提示")
            // 中文提示仍为中文原文（回归）
            val zh = originOf(ch.toString(), "")!!
            assertTrue("平假名 $ch 中文提示被改坏", zh.hint.startsWith("平假名「$ch」来自汉字「${zh.kanji}」的草书"))
            assertEquals(en.kanji, zh.kanji)
        }
        for (ch in katakana) {
            val en = originOf(ch.toString(), "", english = true)
            assertNotNull("片假名 $ch 英文提示缺失", en)
            assertEquals("片假名 $ch 英文提示未走 ContentEn", ContentEn.MNEMONIC_KATA[ch], en!!.hint)
            assertNoChinese(en.hint, "片假名 $ch 英文提示")
            val zh = originOf(ch.toString(), "")!!
            assertTrue("片假名 $ch 中文提示被改坏", zh.hint.startsWith("片假名「$ch」取自汉字「${zh.kanji}」的偏旁"))
        }
    }

    @Test
    fun voiced_and_semi_voiced_english_hint_uses_template_and_zh_is_unchanged() {
        // 中文原文回归（与 v3.3.0 的文案逐字一致）
        assertEquals(
            "「が」是「か」加上浊点，读作 ga；字源同样来自「加」",
            originOf("が", "ga")!!.hint,
        )
        assertEquals(
            "「ぽ」是「ほ」加上半浊点，读作 po；字源同样来自「保」",
            originOf("ぽ", "po")!!.hint,
        )

        val ga = originOf("が", "ga", english = true)!!
        assertEquals("加", ga.kanji)
        assertEquals('か', ga.derivedFrom)
        assertEquals(
            "\"が\" is \"か\" plus the dakuten mark, read ga; it comes from the same kanji 「加」.",
            ga.hint,
        )
        assertNoChinese(ga.hint, "が 英文提示")

        val po = originOf("ぽ", "po", english = true)!!
        assertEquals('ほ', po.derivedFrom)
        assertEquals(
            "\"ぽ\" is \"ほ\" plus the handakuten mark, read po; it comes from the same kanji 「保」.",
            po.hint,
        )
        assertNoChinese(po.hint, "ぽ 英文提示")

        val gaKata = originOf("ガ", "ga", english = true)!!
        assertEquals(
            "\"ガ\" is \"カ\" plus the dakuten mark, read ga; it comes from the same kanji 「加」.",
            gaKata.hint,
        )
        // 空 romaji 也不应产生未格式化的 %1$s 占位
        val noRomaji = originOf("が", "", english = true)!!
        assertFalse("模板占位符未替换: ${noRomaji.hint}", noRomaji.hint.contains("%1\$s") || noRomaji.hint.contains("%2\$s"))
        assertTrue(noRomaji.hint.contains("dakuten"))
    }

    @Test
    fun every_vocab_word_has_non_chinese_english_meaning() {
        assertEquals("Vocab 词条数变化", 135, Vocab.all.size)
        assertEquals("VOCAB_EN 条目数", Vocab.all.size, ContentEn.VOCAB_EN.size)
        val ids = Vocab.all.map { it.id }.toSet()
        assertEquals("VOCAB_EN 键与 Vocab 词条不一致", ids, ContentEn.VOCAB_EN.keys)
        for (w in Vocab.all) {
            assertTrue("词条 ${w.id} 的 en 为空", w.en.isNotBlank())
            assertEquals("词条 ${w.id} 的 en 未走 ContentEn", ContentEn.VOCAB_EN[w.id], w.en)
            assertNoChinese(w.en, "词条 ${w.id} 英文释义")
            assertTrue("词条 ${w.id} 的英文释义与中文相同", w.en != w.cn)
            assertFalse("词条 ${w.id} 英文释义不该含日文汉字表记（write=${w.write}）", w.en.contains(w.write) && w.write.any { it in '\u4E00'..'\u9FFF' })
        }
    }

    @Test
    fun every_confusable_group_has_non_chinese_english_hint() {
        assertEquals(12, Confusables.groups.size)
        assertEquals("CONFUSABLE_EN 条目数", Confusables.groups.size, ContentEn.CONFUSABLE_EN.size)
        assertEquals(
            "CONFUSABLE_EN 键与分组不一致",
            Confusables.groups.map { it.id }.toSet(),
            ContentEn.CONFUSABLE_EN.keys,
        )
        for (g in Confusables.groups) {
            assertTrue("分组 ${g.id} hintEn 为空", g.hintEn.isNotBlank())
            assertEquals("分组 ${g.id} hintEn 未走 ContentEn", ContentEn.CONFUSABLE_EN[g.id], g.hintEn)
            assertNoChinese(g.hintEn, "分组 ${g.id} 英文要点")
            assertTrue("分组 ${g.id} hintEn 与中文相同", g.hintEn != g.hint)
            // 中文原文保持中文
            assertTrue("分组 ${g.id} 中文要点被改坏", g.hint.any { it in '\u4E00'..'\u9FFF' })
        }
    }
}