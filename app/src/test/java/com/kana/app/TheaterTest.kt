package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.KanaUnit
import com.kana.app.core.Theater
import com.kana.app.core.Vocab
import com.kana.app.data.ContentRepository
import com.kana.app.data.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 番剧内容包验收（v0.7「小新假名大冒险」）：46 集一部连续番剧，不是 12 段孤立短片。
 *
 * 硬约束：
 * - 清音 46 字一人一集（含 を / ん），集号连续 1..46；
 * - 每集 5 拍台词 + 5 个分镜 + 2 道互动题 + 1 句次回预告；
 * - 字→词→句 的串联点必须真成立（第 1 句台词含例词）；
 * - 台词只用假名朗读（TTS 不读汉字），单句 ≤ 30 字；
 * - 46 集台词全部内置在 APK 里（不联网、不额外装包）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class TheaterTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units: List<KanaUnit> get() = ContentRepository.load(context)

    @Test
    fun forty_six_episodes_with_unique_ids_and_continuous_numbers() {
        assertEquals(46, Theater.count)
        assertEquals(46, Theater.episodes.map { it.id }.toSet().size)
        assertEquals((1..46).toList(), Theater.episodes.map { it.no })
        assertEquals("しんちゃんの かな だいぼうけん", Theater.SERIES_JP)
        assertEquals("小新假名大冒险", Theater.SERIES_CN)
        assertEquals(10, Theater.characters.size)
        assertEquals(10, Theater.characters.map { it.id }.toSet().size)
        assertTrue("小新必须是固定角色", Theater.characters.any { it.id == "shin" })
    }

    @Test
    fun every_seion_kana_gets_exactly_one_episode() {
        val seion = listOf(
            "あ", "い", "う", "え", "お", "か", "き", "く", "け", "こ",
            "さ", "し", "す", "せ", "そ", "た", "ち", "つ", "て", "と",
            "な", "に", "ぬ", "ね", "の", "は", "ひ", "ふ", "へ", "ほ",
            "ま", "み", "む", "め", "も", "や", "ゆ", "よ", "ら", "り",
            "る", "れ", "ろ", "わ", "を", "ん",
        )
        assertEquals("清音 46 字", 46, seion.toSet().size)
        assertEquals(
            "每个清音字都要有且只有一集",
            seion.toSet(),
            Theater.episodes.map { it.kana }.toSet(),
        )
        assertEquals("不能有重复字的集", 46, Theater.episodes.map { it.kana }.toSet().size)
    }

    @Test
    fun each_episode_teaches_an_existing_kana_and_word() {
        for (ep in Theater.episodes) {
            assertTrue("${ep.id} 的字 ${ep.kana} 不在内容包里", units.any { it.ch == ep.kana })
            val word = Theater.wordOf(ep)
            assertNotNull("${ep.id} 例词缺失：${ep.wordId}", word)
            assertEquals("例词必须绑这个字", ep.kana, ep.wordId)
            assertTrue("${ep.id} 例词必须真的含这个字：${word!!.kana}", word.kana.contains(ep.kana))
        }
    }

    @Test
    fun chain_kana_to_word_to_line_really_holds() {
        for (ep in Theater.episodes) {
            assertTrue("${ep.id} 链条断了（字→词→第一句台词）", Theater.chainOk(ep))
        }
    }

    @Test
    fun every_episode_has_five_beats_with_readings_and_translations() {
        for (ep in Theater.episodes) {
            assertEquals("${ep.id} 台词数量", 5, ep.lines.size)
            assertEquals("${ep.id} 分镜数量", 5, ep.shots.size)
            assertTrue("${ep.id} 表情数量 ${ep.moods.size}", ep.moods.size >= 3)
            ep.lines.forEachIndexed { i, l ->
                assertTrue("${ep.id}:$i 日文为空", l.jp.isNotEmpty())
                assertTrue("${ep.id}:$i 朗读为空", l.kana.isNotEmpty())
                assertTrue("${ep.id}:$i 罗马音为空", l.romaji.isNotEmpty())
                assertTrue("${ep.id}:$i 中文为空", l.cn.isNotEmpty())
                assertTrue("${ep.id}:$i 太长：${l.kana.length}", l.kana.length <= 30)
            }
            ep.moods.forEach {
                assertTrue("非法表情 $it", it in setOf("happy", "cheer", "think", "surprise", "shy"))
            }
        }
    }

    @Test
    fun every_episode_has_two_answerable_quizzes() {
        for (ep in Theater.episodes) {
            assertEquals("${ep.id} 互动题数量", 2, ep.quiz.size)
            ep.quiz.forEachIndexed { i, q ->
                assertEquals("${ep.id}:$i 必须是 2×2 四选一", 4, q.options.size)
                assertTrue("${ep.id}:$i 正确下标越界", q.answer in q.options.indices)
                assertEquals("${ep.id}:$i 选项不能重复", 4, q.options.toSet().size)
                assertTrue("${ep.id}:$i 题干为空", q.prompt.isNotEmpty())
                assertTrue("${ep.id}:$i 提示为空", q.hint.isNotEmpty())
                assertTrue("${ep.id}:$i 提示中文为空", q.hintCn.isNotEmpty())
            }
        }
    }

    @Test
    fun every_episode_ends_with_a_next_episode_preview() {
        for (ep in Theater.episodes) {
            assertTrue("${ep.id} 次回预告为空", ep.preview.isNotEmpty())
            assertTrue("${ep.id} 预告中文为空", ep.previewCn.isNotEmpty())
            assertTrue("${ep.id} 预告含汉字会读不出来：${ep.preview}", ep.preview.none { it.code in 0x4E00..0x9FFF })
        }
        for (ep in Theater.episodes.dropLast(1)) {
            assertNotNull("${ep.id} 取不到下一集，番剧连续性断了", Theater.byNo(ep.no + 1))
        }
        assertEquals(null, Theater.byNo(47))
    }

    @Test
    fun lines_never_contain_kanji_in_reading_side() {
        for (ep in Theater.episodes) {
            for (l in ep.lines) {
                assertTrue("${ep.id} 的朗读含汉字：${l.kana}", l.kana.none { it.code in 0x4E00..0x9FFF })
            }
        }
    }

    @Test
    fun word_and_line_audio_keys_are_registered_in_the_apk() {
        val speaker = Speaker(context)
        for (ep in Theater.episodes) {
            val w = Theater.wordOf(ep)!!
            assertTrue("例词发音缺失 ${w.id}", speaker.hasKey(Theater.wordKey(w)))
            for (i in ep.lines.indices) {
                assertTrue("台词发音缺失 ${ep.id}:$i", speaker.hasKey(Theater.lineKey(ep, i)))
            }
        }
        speaker.shutdown()
        Unit
    }

    @Test
    fun scene_and_fx_cover_all_episodes_without_blank_stage() {
        for (ep in Theater.episodes) {
            assertNotNull(ep.scene)
            assertNotNull(ep.fx)
            assertTrue(ep.title.isNotEmpty())
            assertTrue(ep.titleCn.isNotEmpty())
            assertTrue("${ep.id} 缺台词母题", ep.trope.isNotEmpty())
        }
        assertTrue("场景种类应 ≥20，避免所有集长一样", Theater.episodes.map { it.scene }.toSet().size >= 20)
        assertTrue("特效种类应 ≥8", Theater.episodes.map { it.fx }.toSet().size >= 8)
    }

    @Test
    fun no_two_episodes_share_a_title_or_first_line() {
        assertEquals("标题不能撞（番剧每集要能区分）", 46, Theater.episodes.map { it.title }.toSet().size)
        assertEquals("首句台词不能撞", 46, Theater.episodes.map { it.lines.first().jp }.toSet().size)
    }

    @Test
    fun every_word_used_by_theater_is_in_vocab_bank() {
        for (ep in Theater.episodes) {
            assertNotNull(Vocab.byId(ep.wordId))
        }
    }
}
