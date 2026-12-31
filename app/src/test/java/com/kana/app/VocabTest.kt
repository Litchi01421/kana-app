package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.core.KanaUnit
import com.kana.app.core.Vocab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 例词库验收（v0.6）：142 个假名一个都不能「没有词」，且每个词都真的含它要教的字。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class VocabTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    @Test
    fun every_of_142_units_has_at_least_one_word() {
        val hits = units.map { it to Vocab.forUnit(it) }
        val missing = hits.filter { it.second.isEmpty }.map { it.first.ch }
        assertTrue("这些字没有例词：$missing", missing.isEmpty())
        val direct = hits.count { it.second.kind == "direct" }
        assertTrue("专为例词覆盖应 ≥130（实际 $direct）", direct >= 130)
        println("VOCAB units=${units.size} direct=$direct count=${Vocab.count}")
    }

    @Test
    fun word_ids_and_romaji_are_unique() {
        assertEquals(Vocab.count, Vocab.all.map { it.id }.toSet().size)
        assertEquals(Vocab.count, Vocab.all.map { it.romaji }.toSet().size)
    }

    @Test
    fun every_word_contains_its_lead_kana_in_reading() {
        // 读音必须真的含要教的字：平假名条目直接判；片假名条目判同音平假名
        val bad = Vocab.all.filter { w ->
            val code = w.lead[0].code
            val counterpart = if (code in 0x30A1..0x30F6) (code - 0x60).toChar().toString() else w.lead
            !w.kana.contains(counterpart)
        }.map { "${it.lead}->${it.kana}" }
        assertTrue("读音里没有目标字：$bad", bad.isEmpty())
    }

    @Test
    fun readings_are_kana_only_so_tts_never_misreads_kanji() {
        val kanjiInReading = Vocab.all.filter { w ->
            w.kana.any { ch -> ch.code in 0x4E00..0x9FFF }
        }
        assertTrue("读音里混入汉字（TTS 可能读错）：${kanjiInReading.map { it.kana }}", kanjiInReading.isEmpty())
    }

    @Test
    fun katakana_falls_back_to_same_sound_hiragana_word() {
        val wo = units.first { it.ch == "ヲ" }
        val hit = Vocab.forUnit(wo)
        assertFalse("ヲ 必须有回退例词", hit.isEmpty)
        assertEquals("sameSound", hit.kind)
        assertTrue(hit.first!!.kana.contains("を"))

        val di = units.first { it.ch == "ヂ" }
        val hitDi = Vocab.forUnit(di)
        assertFalse(hitDi.isEmpty)
        assertEquals("sameSound", hitDi.kind)
        assertTrue("ヂ 应回退到读音相同的 じ 系例词，实际 ${hitDi.first!!.kana}", hitDi.first!!.kana.contains("じ"))
    }

    @Test
    fun direct_lookup_matches_lead_char() {
        for (w in Vocab.all) {
            val unit = units.firstOrNull { it.ch == w.lead } ?: continue
            val hit = Vocab.forUnit(unit)
            assertEquals("direct", hit.kind)
            assertEquals(w.id, hit.first!!.id)
        }
    }
}
