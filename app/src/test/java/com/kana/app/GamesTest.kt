package com.kana.app

import com.kana.app.core.GameKind
import com.kana.app.core.GamePools
import com.kana.app.core.KanaUnit
import com.kana.app.core.MatchGame
import com.kana.app.core.MemoryGame
import com.kana.app.core.MoleGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * 小游戏乐园纯逻辑单测（v0.5）：
 * 题库范围、出题去重、干扰项优先形近字、配对判定、星级阈值、固定种子可复现。
 */
class GamesTest {

    private fun hira(code: Int, romaji: String, conf: List<String> = emptyList(), group: String = "basic"): KanaUnit =
        KanaUnit("h" + Integer.toHexString(code), code.toChar().toString(), romaji, "hiragana", "a", group, emptyList(), conf)

    private fun kata(code: Int, romaji: String): KanaUnit =
        KanaUnit("k" + Integer.toHexString(code), code.toChar().toString(), romaji, "katakana", "a", "basic", emptyList(), emptyList())

    private val gojuon = "あいうえおかきくけこさしすせそたちつてとなにぬねのはひふへほまみむめもやゆよらりるれろわをん"

    /** 46 个清音平假名 + 片假名（真实码位：あ U+3042 / ア U+30A2）+ 1 个浊音干扰项 */
    private fun realishUnits(): List<KanaUnit> {
        val out = ArrayList<KanaUnit>()
        gojuon.forEachIndexed { i, ch ->
            val code = ch.code
            out += hira(code, "r$i")
            out += kata(code + 0x60, "r$i")
        }
        // 浊音平假名：保证 basicHiragana 过滤生效
        out += hira(0x304C, "ga", group = "dakuon")
        return out
    }

    @Test
    fun pools_fallback_when_nothing_learned() {
        val units = realishUnits()
        val pool = GamePools.pool(units, emptySet())
        assertEquals(GamePools.FALLBACK_SIZE, pool.size)
        assertTrue(pool.all { it.script == "hiragana" && it.group == "basic" })
        // 退回题库是清音前 10 个（あ行 + か行），顺序稳定
        assertEquals(units.filter { it.script == "hiragana" && it.group == "basic" }.take(10).map { it.id }, pool.map { it.id })
    }

    @Test
    fun pools_uses_learned_only_when_at_least_eight_basic_hiragana() {
        val units = realishUnits()
        val basic = GamePools.basicHiragana(units)
        assertEquals(46, basic.size)
        // 7 个 → 不足，退回
        val seven = basic.take(7).map { it.id }.toSet()
        assertEquals(GamePools.FALLBACK_SIZE, GamePools.pool(units, seven).size)
        // 混入浊音/片假名不算数
        val mixed = seven + setOf("h304c", "k30a2", "k30ab")
        assertEquals(GamePools.FALLBACK_SIZE, GamePools.pool(units, mixed).size)
        // 8 个 → 用学过的
        val eight = basic.take(8).map { it.id }.toSet()
        val pool = GamePools.pool(units, eight)
        assertEquals(8, pool.size)
        assertEquals(eight, pool.map { it.id }.toSet())
    }

    @Test
    fun mole_build_is_valid_and_prefers_confusables() {
        val units = realishUnits()
        val pool = GamePools.basicHiragana(units).take(10)
        // 让第一题答案 あ 与 め 的 confusable 互相指向
        val a = pool.first { it.ch == "あ" }
        val me = pool.firstOrNull { it.ch == "め" } ?: hira(0x3081, "me")
        // 题库 = 前 9 个（含把 confusable 指向 め 的 あ）+ め
        val pool3 = (pool.take(9) + me).map { if (it.id == a.id) a.copy(confusables = listOf(me.id)) else it }

        // 找一个把 あ 抽进 8 题的种子（8/10 概率命中）
        val seed = (1..50).first { s ->
            MoleGame.build(pool3, units, Random(s.toLong())).any { it.answer.id == a.id }
        }
        val qs = MoleGame.build(pool3, units, Random(seed.toLong()))
        assertEquals(MoleGame.ROUNDS, qs.size)
        val poolChars = pool3.map { it.ch }.toSet()
        qs.forEach { q ->
            assertEquals(MoleGame.OPTIONS, q.options.size)
            assertEquals("选项不能重复", MoleGame.OPTIONS, q.options.toSet().size)
            assertTrue("选项必须来自题库", q.options.all { it in poolChars })
            assertTrue("必须包含正确答案", q.answer.ch in q.options)
        }
        assertEquals("8 道题答案不应重复（题库 10 个）", 8, qs.map { it.answer.id }.toSet().size)
        // あ 被抽到时，唯一干扰项名额优先给形近字 め
        val aq = qs.firstOrNull { it.answer.id == a.id }
        assertNotNull("选中的种子下 あ 应在 8 题中", aq)
        assertTrue("形近字应作为干扰项", aq!!.options.contains(me.ch))

        // 固定种子可复现
        val again = MoleGame.build(pool3, units, Random(seed.toLong()))
        assertEquals(qs.map { it.answer.id }, again.map { it.answer.id })
        assertEquals(qs.map { it.options }, again.map { it.options })
    }

    @Test
    fun mole_requires_pool_of_four() {
        val units = realishUnits()
        val e = runCatching { MoleGame.build(units.take(3), units, Random(1)) }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException)
    }

    @Test
    fun mole_stars_thresholds() {
        assertEquals(3, MoleGame.starsFor(0))
        assertEquals(2, MoleGame.starsFor(1))
        assertEquals(2, MoleGame.starsFor(2))
        assertEquals(1, MoleGame.starsFor(3))
        assertEquals(1, MoleGame.starsFor(99))
    }

    @Test
    fun memory_build_pairs_and_match_rule() {
        val units = realishUnits()
        val pool = GamePools.basicHiragana(units).take(10)
        val cards = MemoryGame.build(pool, Random(7))
        assertEquals(MemoryGame.PAIRS * 2, cards.size)
        assertEquals((0 until cards.size).toList(), cards.map { it.index })
        val groups = cards.groupBy { it.unitId }
        assertEquals(MemoryGame.PAIRS, groups.size)
        groups.values.forEach { g ->
            assertEquals(2, g.size)
            assertEquals("每对牌必须一张假名一张罗马音", 1, g.count { it.isKana })
            assertEquals("每对牌的假名与罗马音一致", 1, g.map { it.ch }.toSet().size)
            assertEquals(1, g.map { it.romaji }.toSet().size)
        }
        val kana = cards.first { it.isKana }
        val romaji = cards.first { !it.isKana && it.unitId == kana.unitId }
        val otherRomaji = cards.first { !it.isKana && it.unitId != kana.unitId }
        assertTrue(MemoryGame.isMatch(kana, romaji))
        assertTrue(MemoryGame.isMatch(romaji, kana))
        assertFalse(MemoryGame.isMatch(kana, otherRomaji))
        assertFalse("同类型不能配对", MemoryGame.isMatch(kana, cards.first { it.isKana && it.index != kana.index }))
        assertFalse("同一张牌不能和自己配对", MemoryGame.isMatch(kana, kana))

        assertEquals(cards.map { it.unitId + it.isKana }, MemoryGame.build(pool, Random(7)).map { it.unitId + it.isKana })
    }

    @Test
    fun memory_stars_thresholds() {
        assertEquals(3, MemoryGame.starsFor(6))
        assertEquals(3, MemoryGame.starsFor(8))
        assertEquals(2, MemoryGame.starsFor(9))
        assertEquals(2, MemoryGame.starsFor(11))
        assertEquals(1, MemoryGame.starsFor(12))
        assertEquals(1, MemoryGame.starsFor(30))
    }

    @Test
    fun match_build_maps_hiragana_to_katakana_by_codepoint() {
        val units = realishUnits()
        val pool = GamePools.basicHiragana(units).take(10)
        val tiles = MatchGame.build(units, pool, Random(23))
        assertEquals(MatchGame.PAIRS * 2, tiles.size)
        assertEquals((0 until tiles.size).toList(), tiles.map { it.index })
        val groups = tiles.groupBy { it.unitId }
        assertEquals(MatchGame.PAIRS, groups.size)
        groups.values.forEach { g ->
            assertEquals(2, g.size)
            assertEquals(setOf("hiragana", "katakana"), g.map { it.script }.toSet())
            assertEquals("同一音平/片假名罗马音相同", 1, g.map { it.romaji }.toSet().size)
            val h = g.first { it.script == "hiragana" }.ch[0].code
            val k = g.first { it.script == "katakana" }.ch[0].code
            assertEquals("片假名码位 = 平假名 + 0x60", h + 0x60, k)
        }
        val hTile = tiles.first { it.script == "hiragana" }
        val kTile = tiles.first { it.script == "katakana" && it.unitId == hTile.unitId }
        val other = tiles.first { it.script == "katakana" && it.unitId != hTile.unitId }
        assertTrue(MatchGame.isMatch(hTile, kTile))
        assertTrue(MatchGame.isMatch(kTile, hTile))
        assertFalse(MatchGame.isMatch(hTile, other))
        assertFalse(MatchGame.isMatch(hTile, tiles.first { it.script == "hiragana" && it.index != hTile.index }))
        assertEquals(tiles.map { it.ch }, MatchGame.build(units, pool, Random(23)).map { it.ch })
    }

    @Test
    fun match_katakanaOf_and_errors() {
        val units = realishUnits()
        val a = units.first { it.script == "hiragana" && it.ch == "あ" }
        val ka = units.first { it.script == "katakana" && it.ch == "ア" }
        assertEquals(ka.id, MatchGame.katakanaOf(a, units)?.id)
        assertNull("片假名输入没有对应片假名", MatchGame.katakanaOf(ka, units))
        assertNull("缺片假名时返回 null", MatchGame.katakanaOf(a, units.filter { it.script == "hiragana" }))
        // 题库不足 8 对时报错，不静默出半局
        val e = runCatching { MatchGame.build(units, GamePools.basicHiragana(units).take(5), Random(1)) }.exceptionOrNull()
        assertTrue(e is IllegalArgumentException)
    }

    @Test
    fun match_stars_thresholds() {
        assertEquals(3, MatchGame.starsFor(8))
        assertEquals(3, MatchGame.starsFor(10))
        assertEquals(2, MatchGame.starsFor(11))
        assertEquals(2, MatchGame.starsFor(14))
        assertEquals(1, MatchGame.starsFor(15))
        assertEquals(1, MatchGame.starsFor(40))
    }

    @Test
    fun game_kinds_have_unique_ids_and_nonempty_copy() {
        val ids = GameKind.values().map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(setOf("mole", "memory", "match"), ids.toSet())
        GameKind.values().forEach {
            assertTrue(it.title.isNotBlank() && it.tagline.isNotBlank() && it.howTo.isNotBlank())
        }
    }
}