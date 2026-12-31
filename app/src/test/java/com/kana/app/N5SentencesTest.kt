package com.kana.app

import com.kana.app.core.N5Sentences
import com.kana.app.core.N5Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.8.0 N5 短句包验收（纯 JVM）：
 * - 条数落在 15–25 区间，id 唯一；
 * - 书写形 / 假名全读 / 罗马音 / 中文 / 英文释义非空；
 * - 假名字段只含日文字符；关联词 id 必须存在于 N5 单词表；
 * - cardId 可反查。
 */
class N5SentencesTest {

    private val sentences = N5Sentences.all
    private val wordIds = N5Words.all.map { it.id }.toSet()

    @Test
    fun pack_size_is_within_target_range() {
        assertTrue("短句条数 ${sentences.size} 应在 15–25", sentences.size in 15..25)
    }

    @Test
    fun ids_are_unique() {
        val ids = sentences.map { it.id }
        assertEquals("id 应唯一", ids.toSet().size, ids.size)
    }

    @Test
    fun fields_are_nonempty() {
        val bad = sentences.filter {
            it.write.isBlank() || it.kana.isBlank() || it.romaji.isBlank() ||
                it.cn.isBlank() || it.en.isBlank()
        }
        assertTrue("字段为空的短句：${bad.map { it.id }}", bad.isEmpty())
    }

    @Test
    fun kana_contains_only_japanese_characters() {
        val bad = sentences.filter { s ->
            s.kana.any { ch ->
                !((ch in '\u3041'..'\u309F') || (ch in '\u30A1'..'\u30FF') || ch == 'ー')
            }
        }
        assertTrue("假名含非日文字符：${bad.map { it.kana }}", bad.isEmpty())
    }

    @Test
    fun referenced_words_exist_in_word_pack() {
        val bad = sentences.flatMap { s -> s.words.filter { it !in wordIds }.map { s.id to it } }
        assertTrue("关联词不存在：${bad}", bad.isEmpty())
    }

    @Test
    fun cardId_roundtrips_to_sentence() {
        sentences.forEach { s ->
            val cid = N5Sentences.cardId(s)
            assertEquals(s.id, N5Sentences.sentenceForCardId(cid)?.id)
        }
        assertEquals(null, N5Sentences.sentenceForCardId("h3042:RECOG"))
    }
}
