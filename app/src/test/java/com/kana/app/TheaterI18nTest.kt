package com.kana.app

import com.kana.app.core.Anime2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v4.1.0 小剧场四语护栏：
 *  - 每集例词 / 短语 / 每拍释义的 zh-CN / en / zh-TW / ja 四套取值均非空；
 *  - 四套取值不全相同（避免某语言漏填又回退到同一份）；
 *  - zh-TW 释义不得混入高置信简体字；
 *  - 结构仍是 46 集 × 8 拍。
 */
class TheaterI18nTest {

    /** 高置信简体独用字（对应繁体不同形）；出现在 tw 释义里即判违规。 */
    private val simplifiedOnly = setOf(
        '动', '这', '个', '对', '从', '们', '为', '说', '还', '过', '让', '进', '远', '开',
        '问', '长', '门', '头', '见', '识', '认', '试', '词', '读', '课', '语', '计', '记',
        '录', '软', '连', '线', '别', '虽', '办', '务', '处', '备', '复', '应', '东', '车',
        '马', '鸟', '规', '觉', '视', '览', '许', '诉', '讲', '该', '样', '来', '时', '员',
        '单', '声', '乐', '发', '当', '书', '画', '图', '号', '头', '较', '轻', '题', '类',
    )

    private fun hasSimplified(s: String): Boolean = s.any { it in simplifiedOnly }

    @Test
    fun structure_is_46_episodes_eight_beats() {
        assertEquals(46, Anime2.episodes.size)
        Anime2.episodes.forEach { ep ->
            assertEquals("${ep.id} 拍数", 8, ep.beats.size)
        }
    }

    @Test
    fun episode_glosses_are_non_empty_and_four_languages_differ() {
        Anime2.episodes.forEach { ep ->
            listOf(ep.wordCn, ep.wordEn, ep.wordTw, ep.wordJa).forEach {
                assertTrue("${ep.id} 例词释义为空", it.isNotBlank())
            }
            listOf(ep.phraseCn, ep.phraseEn, ep.phraseTw, ep.phraseJa).forEach {
                assertTrue("${ep.id} 短语释义为空", it.isNotBlank())
            }
            // 至少 zh-CN 与 en 不同；四语不允许全部雷同
            assertNotEquals("${ep.id} 例词 zh/en 雷同", ep.wordCn, ep.wordEn)
            val wordSet = setOf(ep.wordCn, ep.wordEn, ep.wordTw, ep.wordJa)
            assertTrue("${ep.id} 例词四语全部雷同", wordSet.size >= 2)
            val phraseSet = setOf(ep.phraseCn, ep.phraseEn, ep.phraseTw, ep.phraseJa)
            assertTrue("${ep.id} 短语四语全部雷同", phraseSet.size >= 2)
        }
    }

    @Test
    fun beat_glosses_are_non_empty_and_four_languages_differ() {
        Anime2.episodes.flatMap { it.beats }.forEach { beat ->
            listOf(beat.cn, beat.en, beat.tw, beat.ja).forEach {
                assertTrue("${beat.epId}:${beat.idx} 拍释义为空", it.isNotBlank())
            }
            val set = setOf(beat.cn, beat.en, beat.tw, beat.ja)
            assertTrue("${beat.epId}:${beat.idx} 拍四语全部雷同", set.size >= 2)
        }
    }

    @Test
    fun total_beats_is_368() {
        assertEquals(368, Anime2.episodes.flatMap { it.beats }.size)
    }

    @Test
    fun all_beats_show_jp_kana_are_nonempty() {
        Anime2.episodes.flatMap { it.beats }.forEach { beat ->
            assertTrue("${beat.epId}:${beat.idx} 大字幕为空", beat.showJp.isNotBlank())
            assertTrue("${beat.epId}:${beat.idx} 台词原文为空", beat.jp.isNotBlank())
            assertTrue("${beat.epId}:${beat.idx} 朗读假名为空", beat.kana.isNotBlank())
        }
    }

    @Test
    fun episode_ja_word_and_phrase_are_nonempty() {
        Anime2.episodes.forEach { ep ->
            assertTrue("${ep.id} 日语例词释义为空", ep.wordJa.isNotBlank())
            assertTrue("${ep.id} 日语短语释义为空", ep.phraseJa.isNotBlank())
        }
    }

    @Test
    fun en_glosses_never_fallback_to_chinese() {
        val cjk = Regex("[\\u4e00-\\u9fff]")
        Anime2.episodes.forEach { ep ->
            assertTrue("${ep.id} 英文例词残留中文", !cjk.containsMatchIn(ep.wordEn))
            assertTrue("${ep.id} 英文短语残留中文", !cjk.containsMatchIn(ep.phraseEn))
        }
        Anime2.episodes.flatMap { it.beats }.forEach { beat ->
            assertTrue("${beat.epId}:${beat.idx} 英文拍释义残留中文", !cjk.containsMatchIn(beat.en))
        }
    }

    @Test
    fun traditional_chinese_glosses_have_no_simplified_char() {
        Anime2.episodes.forEach { ep ->
            assertTrue("${ep.id} 例词繁体混入简体字：${ep.wordTw}", !hasSimplified(ep.wordTw))
            assertTrue("${ep.id} 短语繁体混入简体字：${ep.phraseTw}", !hasSimplified(ep.phraseTw))
        }
        Anime2.episodes.flatMap { it.beats }.forEach { beat ->
            assertTrue("${beat.epId}:${beat.idx} 繁体拍释义混入简体字：${beat.tw}", !hasSimplified(beat.tw))
        }
    }
}
