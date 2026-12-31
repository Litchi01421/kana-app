package com.kana.app

import com.kana.app.core.Card
import com.kana.app.core.CardState
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import com.kana.app.core.SessionPlanner
import com.kana.app.core.Skill
import com.kana.app.core.cardIdOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 会话编排 v2 的规则契约：热身、闸门、交错、配比、时长 */
class SessionPlannerTest {

    private val day = 24L * 60 * 60 * 1000
    private val now = 1_700_000_000_000L

    private fun unit(id: String, group: String, row: String) = KanaUnit(
        id = id,
        ch = id.takeLast(1),
        romaji = id,
        script = "hiragana",
        row = row,
        group = group,
        strokes = listOf(listOf(Pt(10f, 10f), Pt(80f, 80f))),
        confusables = emptyList(),
    )

    private fun basicUnits(n: Int = 10) = (0 until n).map { unit("b$it", "basic", "a") }
    private fun voicedUnits(n: Int = 4) = (0 until n).map { unit("v$it", "dakuten", "ga") }

    private fun dueState(cardId: String, s: Double, dueAt: Long) =
        CardState(cardId, 5.0, s, dueAt, reps = 3, lapses = 0, lastRating = 3, lastReviewedAt = now - 2 * day)

    @Test
    fun warmup_is_the_easiest_due_card() {
        val units = basicUnits()
        val states = mapOf(
            cardIdOf("b0", Skill.RECOG) to dueState(cardIdOf("b0", Skill.RECOG), 3.0, now - day),
            cardIdOf("b1", Skill.RECOG) to dueState(cardIdOf("b1", Skill.RECOG), 25.0, now - day),
            cardIdOf("b2", Skill.RECOG) to dueState(cardIdOf("b2", Skill.RECOG), 9.0, now - day),
        )
        val plan = SessionPlanner.plan(units, states, now, 6, 30)
        assertEquals("首卡应是最容易（S 最大）的到期卡", cardIdOf("b1", Skill.RECOG), plan.cards.first().cardId)
    }

    @Test
    fun no_two_cards_of_same_unit_are_adjacent() {
        val units = basicUnits()
        val states = buildMap {
            for (u in units) for (s in listOf(Skill.RECOG, Skill.WRITE)) {
                put(cardIdOf(u.id, s), dueState(cardIdOf(u.id, s), 5.0, now - day))
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 30, size = 20)
        plan.cards.zipWithNext().forEach { (a, b) ->
            assertFalse("相邻两张卡不应属于同一单元：${a.cardId} / ${b.cardId}", a.unitId == b.unitId)
        }
    }

    @Test
    fun no_skill_repeats_three_times_in_a_row() {
        val units = basicUnits()
        val states = buildMap {
            for (u in units) {
                put(cardIdOf(u.id, Skill.RECOG), dueState(cardIdOf(u.id, Skill.RECOG), 6.0, now - day))
                put(cardIdOf(u.id, Skill.WRITE), dueState(cardIdOf(u.id, Skill.WRITE), 6.0, now - day))
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 30, size = 20)
        var run = 1
        for (i in 1 until plan.cards.size) {
            run = if (plan.cards[i].skill == plan.cards[i - 1].skill) run + 1 else 1
            assertTrue("同一技能连续出现 $run 次（位置 $i）", run <= 2)
        }
    }

    @Test
    fun gate_blocks_voiced_new_cards_before_clear_mastery() {
        val units = basicUnits(10) + voicedUnits(4)
        val plan = SessionPlanner.plan(units, emptyMap(), now, 6, 30)
        assertTrue("闸门未开时不应出现浊音新卡", plan.cards.none { it.unitId.startsWith("v") && it.isNew })
        assertEquals("应统计被闸门挡住的单元数", 4, plan.mix.gatedUnits)
        assertTrue(plan.note.contains("解锁浊音"))
    }

    @Test
    fun gate_opens_after_enough_mastered_clear_units() {
        val units = basicUnits(30) + voicedUnits(4)
        val states = buildMap {
            for (u in units.filter { it.group == "basic" }) {
                for (s in listOf(Skill.RECOG, Skill.WRITE)) {
                    val id = cardIdOf(u.id, s)
                    put(id, CardState(id, 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now))
                }
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 30)
        assertTrue("清音精熟达标后应放出浊音新卡", plan.cards.any { it.unitId.startsWith("v") && it.isNew })
    }

    @Test
    fun new_cards_respect_policy_and_accuracy() {
        val units = basicUnits(20)
        val low = SessionPlanner.plan(units, emptyMap(), now, 4, 30, recentAccuracy = 0.60)
        val high = SessionPlanner.plan(units, emptyMap(), now, 4, 30, recentAccuracy = 0.97)
        assertTrue("正确率低时应缩减新卡：${low.mix.fresh}", low.mix.fresh <= 3)
        assertTrue("正确率高时应增加新卡：${high.mix.fresh}", high.mix.fresh >= low.mix.fresh)
        assertTrue(high.mix.fresh <= 6)
    }

    @Test
    fun session_length_is_time_boxed() {
        val units = basicUnits(30)
        val states = buildMap {
            for (u in units) for (s in listOf(Skill.RECOG, Skill.WRITE)) {
                put(cardIdOf(u.id, s), dueState(cardIdOf(u.id, s), 6.0, now - day))
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 200, size = 40)
        assertTrue("单节卡片数应被时长上限压住：${plan.cards.size}", plan.cards.size <= 20)
        assertTrue("估算时长应在 6 分钟内：${plan.minutes}", plan.minutes <= 6.5f)
    }

    @Test
    fun empty_plan_explains_itself() {
        val plan = SessionPlanner.plan(basicUnits(4), emptyMap(), now, 0, 0)
        assertTrue(plan.cards.isEmpty())
        assertTrue(plan.note.isNotEmpty())
    }

    // ---------------------------------------------------------------- v3.5.0 听辨通道（AUDIO）

    @Test
    fun fresh_user_gets_no_audio_cards() {
        val units = basicUnits(10)
        val plan = SessionPlanner.plan(units, emptyMap(), now, 6, 30)
        assertTrue("没有任何认读记录的新用户不应出现听力题", plan.cards.none { it.skill == Skill.AUDIO })
        assertEquals(0, plan.mix.audio)
    }

    @Test
    fun audio_cards_only_cover_units_already_learned_by_recognition() {
        val units = basicUnits(10)
        val learned = units.take(6)
        val states = buildMap {
            for (u in learned) {
                val id = cardIdOf(u.id, Skill.RECOG)
                put(id, dueState(id, 5.0, now + day))   // 未到期：只作为「已认读」凭据
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 30)
        val audio = plan.cards.filter { it.skill == Skill.AUDIO }
        assertTrue("已认读 6 个字时应出听力题", audio.isNotEmpty())
        assertTrue("听力题上限 ≤ AUDIO_MAX_PER_SESSION：${audio.size}", audio.size <= SessionPlanner.AUDIO_MAX_PER_SESSION)
        assertTrue("听力题只能考已认读过的字", audio.all { it.unitId in learned.map { u -> u.id } })
        assertEquals(audio.size, plan.mix.audio)
        assertTrue("单节总卡数仍受 20 张时长上限约束：${plan.cards.size}", plan.cards.size <= 20)
        assertTrue("新字名额不被听辨占用", plan.cards.count { it.isNew && it.skill != Skill.AUDIO } <= 6)
        assertEquals("听辨卡算复习而不是新字", plan.cards.size - plan.mix.fresh, plan.mix.review)
        // 确定性：同输入同输出
        val again = SessionPlanner.plan(units, states, now, 6, 30)
        assertEquals(plan.cards.map { it.cardId }, again.cards.map { it.cardId })
    }

    @Test
    fun due_audio_cards_are_taken_before_new_audio_cards() {
        val units = basicUnits(10)
        val learned = units.take(6)
        val states = buildMap {
            for (u in learned) {
                val id = cardIdOf(u.id, Skill.RECOG)
                put(id, dueState(id, 5.0, now + day))
            }
            // b0、b1 已经有到期的 AUDIO 卡
            for (u in units.take(2)) {
                val id = cardIdOf(u.id, Skill.AUDIO)
                put(id, dueState(id, 5.0, now - day))
            }
        }
        val plan = SessionPlanner.plan(units, states, now, 6, 30)
        val audio = plan.cards.filter { it.skill == Skill.AUDIO }
        assertEquals(SessionPlanner.AUDIO_MAX_PER_SESSION, audio.size)
        assertTrue("到期的 AUDIO 卡必须优先", audio.take(2).all { !it.isNew })
        assertEquals(setOf("b0", "b1"), audio.take(2).map { it.unitId }.toSet())
    }

    @Test
    fun audio_cards_do_not_change_mastery_gate_or_mastered_count() {
        val units = basicUnits(24) + voicedUnits(4)   // 清音 24 个：23 个已精熟 + 第 24 个只差书写
        val mastered = units.filter { it.group == "basic" }.take(23)
        val nearly = units[23]
        val states = buildMap {
            for (u in mastered) {
                for (s in listOf(Skill.RECOG, Skill.WRITE)) {
                    val id = cardIdOf(u.id, s)
                    put(id, CardState(id, 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now))
                }
            }
            // 第 24 个清音：认读 + 听辨都精熟了，但书写还没精熟 → 不算精熟，闸门不能开
            for (s in listOf(Skill.RECOG, Skill.AUDIO)) {
                val id = cardIdOf(nearly.id, s)
                put(id, CardState(id, 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now))
            }
        }
        assertEquals("听辨精熟不能替代书写精熟", 23, SessionPlanner.countMastered(units, states, now, "basic"))
        val planClosed = SessionPlanner.plan(units, states, now, 6, 30)
        assertTrue("闸门未开时不应放浊音新卡", planClosed.cards.none { it.unitId.startsWith("v") && it.isNew })

        // 补上第 24 个清音的书写精熟 → 闸门打开
        val wid = cardIdOf(nearly.id, Skill.WRITE)
        val withWrite = states + (wid to CardState(wid, 4.0, 40.0, now + 30 * day, reps = 5, lapses = 0, lastRating = 3, lastReviewedAt = now))
        assertEquals(24, SessionPlanner.countMastered(units, withWrite, now, "basic"))
        val planOpen = SessionPlanner.plan(units, withWrite, now, 6, 30)
        assertTrue("清音精熟达标后应放出浊音新卡", planOpen.cards.any { it.unitId.startsWith("v") && it.isNew })
    }

    @Test
    fun audio_cards_keep_interleaving_rules() {
        val units = basicUnits(10)
        val states = buildMap {
            for (u in units) for (s in listOf(Skill.RECOG, Skill.WRITE)) {
                put(cardIdOf(u.id, s), dueState(cardIdOf(u.id, s), 5.0, now - day))
            }
        }
        // 10 个字都已认读且各有到期卡 → 听力题会从这 10 个字里出，混进已有的到期队列
        val plan = SessionPlanner.plan(units, states, now, 6, 30, size = 20)
        val audio = plan.cards.filter { it.skill == Skill.AUDIO }
        assertTrue("应有听辨卡：${plan.cards.map { it.cardId }}", audio.isNotEmpty())
        assertTrue("听辨卡不超过配额：${audio.size}", audio.size <= SessionPlanner.AUDIO_MAX_PER_SESSION)
        plan.cards.zipWithNext().forEach { (a, b) ->
            assertFalse("听辨卡插入后仍不应同单元相邻：${a.cardId} / ${b.cardId}", a.unitId == b.unitId)
        }
        var run = 1
        for (i in 1 until plan.cards.size) {
            run = if (plan.cards[i].skill == plan.cards[i - 1].skill) run + 1 else 1
            assertTrue("听辨卡插入后仍不应同技能三连：位置 $i（${plan.cards.map { it.cardId }}）", run <= 2)
        }
    }
}
