package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.ChannelMastery
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import com.kana.app.core.Skill
import com.kana.app.core.WrongDrill
import com.kana.app.core.cardIdOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.5.0 三通道掌握度（认读 / 听辨 / 书写）聚合契约：
 * - summaries：每条通道独立的作答数 / 正确次数 / 正确率 / 精熟数 / 练习过的假名数；
 * - rowWeaknesses：每行最弱通道（样本 <3 不上榜，准确率同则样本多优先）；
 * - weakestEntries：最弱 5 个「假名 × 通道」（正确率升序、样本多优先、id 兜底，确定性）；
 * - drillCards：最弱项 → 非 FSRS 专项卡。
 */
class ChannelMasteryTest {

    private val day = 24L * 60 * 60 * 1000
    private val now = 1_700_000_000_000L

    private fun unit(id: String, ch: String, row: String) = KanaUnit(
        id = id, ch = ch, romaji = id, script = "hiragana", row = row, group = "basic",
        strokes = listOf(listOf(Pt(0f, 0f), Pt(10f, 10f))), confusables = emptyList(),
    )

    private val units = listOf(
        unit("u1", "あ", "あ行"),
        unit("u2", "い", "あ行"),
        unit("u3", "か", "か行"),
        unit("u4", "き", "か行"),
    )

    private fun logs(id: String, skill: Skill, correct: Int, wrong: Int = 0): List<WrongDrill.Log> {
        val cid = cardIdOf(id, skill)
        return (0 until correct).map { WrongDrill.Log(cid, skill, now - 1000L * (it + 1), true) } +
            (0 until wrong).map { WrongDrill.Log(cid, skill, now - 1000L * (it + 1), false) }
    }

    @Test
    fun summaries_count_each_channel_independently() {
        val states = mapOf(
            cardIdOf("u1", Skill.RECOG) to CardState(cardIdOf("u1", Skill.RECOG), 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now),
            cardIdOf("u1", Skill.WRITE) to CardState(cardIdOf("u1", Skill.WRITE), 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now),
            cardIdOf("u2", Skill.AUDIO) to CardState(cardIdOf("u2", Skill.AUDIO), 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now),
        )
        val logs = logs("u1", Skill.RECOG, correct = 4, wrong = 1) +
            logs("u2", Skill.RECOG, correct = 1, wrong = 3) +
            logs("u1", Skill.WRITE, correct = 2, wrong = 2) +
            logs("u2", Skill.AUDIO, correct = 3)
        val res = ChannelMastery.summaries(units, states, logs, now).associateBy { it.skill }

        val recog = res.getValue(Skill.RECOG)
        assertEquals(9, recog.attempts)
        assertEquals(5, recog.correct)
        assertEquals(55, recog.accuracyPercent)
        assertEquals(1, recog.mastered)
        assertEquals(2, recog.measured)

        val audio = res.getValue(Skill.AUDIO)
        assertEquals(3, audio.attempts)
        assertEquals(100, audio.accuracyPercent)
        assertEquals(1, audio.mastered)
        assertEquals(1, audio.measured)

        val write = res.getValue(Skill.WRITE)
        assertEquals(4, write.attempts)
        assertEquals(50, write.accuracyPercent)
        assertEquals(1, write.mastered)
        assertEquals(1, write.measured)

        assertEquals(listOf(Skill.RECOG, Skill.AUDIO, Skill.WRITE), ChannelMastery.summaries(units, states, logs, now).map { it.skill })
    }

    @Test
    fun channels_without_data_report_null_accuracy() {
        val res = ChannelMastery.summaries(units, emptyMap(), emptyList(), now).associateBy { it.skill }
        ChannelMastery.CHANNELS.forEach { s ->
            val r = res.getValue(s)
            assertEquals(0, r.attempts)
            assertNull(r.accuracyPercent)
        }
    }

    @Test
    fun row_weakness_picks_lowest_accuracy_channel_with_enough_samples() {
        // あ行：认读 9/10=90，书写 2/5=40 → 书写最弱；听辨只有 2 次（<3）不参与
        // か行：只有认读 2/4=50 → 认读最弱
        val logs = logs("u1", Skill.RECOG, correct = 9, wrong = 1) +
            logs("u2", Skill.RECOG, correct = 9, wrong = 1) +
            logs("u1", Skill.WRITE, correct = 2, wrong = 3) +
            logs("u2", Skill.AUDIO, correct = 1, wrong = 1) +
            logs("u3", Skill.RECOG, correct = 2, wrong = 2)
        val rows = ChannelMastery.rowWeaknesses(units, logs).associateBy { it.row }
        assertEquals(2, rows.size)
        assertEquals(Skill.WRITE, rows.getValue("あ行").skill)
        assertEquals(40, rows.getValue("あ行").accuracyPercent)
        assertEquals(5, rows.getValue("あ行").attempts)
        assertEquals(Skill.RECOG, rows.getValue("か行").skill)
        assertEquals(50, rows.getValue("か行").accuracyPercent)
    }

    @Test
    fun row_weakness_tie_goes_to_channel_with_more_samples() {
        // あ行：认读 4/4=100（4 次），书写 3/3=100（3 次）→ 准确率同为 100% → 样本多的认读上榜
        val logs = logs("u1", Skill.RECOG, correct = 4) + logs("u1", Skill.WRITE, correct = 3)
        val rows = ChannelMastery.rowWeaknesses(units, logs)
        assertEquals(1, rows.size)
        assertEquals(Skill.RECOG, rows.first().skill)
        assertEquals(100, rows.first().accuracyPercent)
        assertEquals(4, rows.first().attempts)
    }

    @Test
    fun sparse_rows_are_not_listed() {
        val logs = logs("u1", Skill.RECOG, correct = 1, wrong = 1)   // 只有 2 次 <3
        assertTrue(ChannelMastery.rowWeaknesses(units, logs).isEmpty())
    }

    @Test
    fun weakest_entries_returns_five_lowest_accuracy_pairs_sorted_and_deterministic() {
        val logs = logs("u1", Skill.RECOG, correct = 2, wrong = 8) +     // 20%
            logs("u1", Skill.WRITE, correct = 1, wrong = 4) +            // 20%，样本 5 < 10 → 排在 u1:RECOG 之后
            logs("u2", Skill.RECOG, correct = 3, wrong = 7) +            // 30%
            logs("u3", Skill.AUDIO, correct = 2, wrong = 3) +            // 40%
            logs("u4", Skill.RECOG, correct = 3, wrong = 2) +            // 60%
            logs("u4", Skill.WRITE, correct = 4, wrong = 1) +            // 80%
            logs("u3", Skill.RECOG, correct = 2, wrong = 1)              // 66.7% > 60% → 第 6 名，截断
        val weakest = ChannelMastery.weakestEntries(units, logs, limit = 5)
        assertEquals(5, weakest.size)
        assertEquals(
            listOf(
                cardIdOf("u1", Skill.RECOG) to 20,
                cardIdOf("u1", Skill.WRITE) to 20,
                cardIdOf("u2", Skill.RECOG) to 30,
                cardIdOf("u3", Skill.AUDIO) to 40,
                cardIdOf("u4", Skill.RECOG) to 60,
            ),
            weakest.map { it.cardId to it.accuracyPercent },
        )
        assertEquals("あ", weakest.first().ch)
        assertEquals("同输入同输出", weakest, ChannelMastery.weakestEntries(units, logs, limit = 5))
    }

    @Test
    fun weakest_entries_need_min_attempts_and_drill_cards_are_closed_over_units() {
        val logs = logs("u1", Skill.RECOG, correct = 0, wrong = 2) + logs("u2", Skill.RECOG, correct = 1, wrong = 1)
        assertTrue("作答少于 3 次不上最弱榜", ChannelMastery.weakestEntries(units, logs).isEmpty())
        val entries = ChannelMastery.weakestEntries(units, logs, minAttempts = 2, limit = 5)
        assertEquals(2, entries.size)
        val cards = ChannelMastery.drillCards(entries)
        assertEquals(entries.map { it.cardId }, cards.map { it.cardId })
        assertTrue(cards.none { it.isNew })
        assertTrue(cards.all { it.unitId in units.map { u -> u.id } })
    }

    @Test
    fun weakest_entries_skip_unknown_unit_and_mismatched_suffix() {
        // 脏数据：单元不在 units 内、cardId 后缀与记录技能不一致，均应被跳过，不计入排名。
        val clean = logs("u1", Skill.RECOG, correct = 1, wrong = 2)
        val unknownUnit = listOf(
            WrongDrill.Log("zzzz:RECOG", Skill.RECOG, now - 1000L, true),
            WrongDrill.Log("zzzz:RECOG", Skill.RECOG, now - 2000L, false),
        )
        val mismatchedSuffix = listOf(
            WrongDrill.Log("u1:AUDIO", Skill.RECOG, now - 1000L, false),
            WrongDrill.Log("u1:AUDIO", Skill.RECOG, now - 2000L, false),
        )
        val entries = ChannelMastery.weakestEntries(units, clean + unknownUnit + mismatchedSuffix)
        assertEquals(1, entries.size)
        assertEquals(cardIdOf("u1", Skill.RECOG), entries.first().cardId)
    }

    @Test
    fun report_bundles_all_three_views() {
        val logs = logs("u1", Skill.RECOG, correct = 1, wrong = 3)
        val rep = ChannelMastery.report(units, emptyMap(), logs, now)
        assertEquals(3, rep.summaries.size)
        assertEquals(1, rep.rowWeak.size)
        assertEquals(1, rep.weakest.size)
        assertEquals(Skill.RECOG, rep.weakest.first().skill)
        assertEquals(25, rep.weakest.first().accuracyPercent)
    }
}
