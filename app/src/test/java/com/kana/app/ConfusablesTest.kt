package com.kana.app

import com.kana.app.core.Confusables
import com.kana.app.data.ContentRepository
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v3.2.0 形近假名对比卡的数据契约（纯 JVM）：
 * - 至少 8 组、平/片假名各有覆盖；
 * - 复盘里点名的经典易混组都在（シ/ツ、ソ/ン、ぬ/め、ね/れ/わ、ク/ワ、ハ/パ）；
 * - 每个字都在内容包（content.json）里、同组同文字、且一个字只属于一个组；
 * - 除 シ/ツ、ソ/ン 这两个数据里没有互指的经典组外，每组都能在 content.json 的 confusables 里找到互指依据。
 */
class ConfusablesTest {

    // 纯 JVM 测试的工作目录是 app/ 模块目录
    private val units by lazy { ContentRepository.parse(File("src/main/assets/content.json").readText()) }

    @Test
    fun validate_is_clean_on_content_pack() {
        val errors = Confusables.validate(units)
        assertTrue("对比卡数据与内容包不一致：$errors", errors.isEmpty())
    }

    @Test
    fun at_least_eight_groups_with_both_scripts_covered() {
        assertTrue("对比组至少 8 组，实际 ${Confusables.groups.size}", Confusables.groups.size >= 8)
        assertTrue("平假名至少 4 组", Confusables.forScript("hiragana").size >= 4)
        assertTrue("片假名至少 4 组", Confusables.forScript("katakana").size >= 4)
        assertEquals(Confusables.groups.size, Confusables.forScript("hiragana").size + Confusables.forScript("katakana").size)
        Confusables.groups.forEach { g ->
            assertTrue("${g.id} 的提示至少 8 个字", g.hint.length >= 8)
            assertTrue("${g.id} 每组 2~3 个字", g.chars.size in 2..3)
        }
    }

    @Test
    fun iconic_groups_from_review_exist() {
        fun has(script: String, vararg chars: String) = Confusables.groups.any { g ->
            g.script == script && g.chars.containsAll(chars.toList())
        }
        assertTrue("缺 シ/ツ", has("katakana", "シ", "ツ"))
        assertTrue("缺 ソ/ン", has("katakana", "ソ", "ン"))
        assertTrue("缺 ぬ/め", has("hiragana", "ぬ", "め"))
        assertTrue("缺 ね/れ/わ", has("hiragana", "ね", "れ", "わ"))
        assertTrue("缺 ク/ワ", has("katakana", "ク", "ワ"))
        assertTrue("缺 ハ/パ", has("katakana", "ハ", "パ"))
    }

    @Test
    fun groups_are_backed_by_content_confusables_except_two_iconic_pairs() {
        val exceptions = setOf("k_shi_tsu", "k_so_n")
        val backed = Confusables.groups.count { Confusables.mutualPairCount(it, units) >= 1 }
        val total = Confusables.groups.size
        assertEquals("除了 シ/ツ 与 ソ/ン，其余组都应有 confusables 互指依据", exceptions.size, total - backed)
        Confusables.groups.filter { it.id !in exceptions }.forEach { g ->
            assertTrue("${g.id}（${g.chars.joinToString("")}）在 content.json 里没有互指", Confusables.mutualPairCount(g, units) >= 1)
        }
    }

    @Test
    fun lookup_helpers_work_and_membership_is_unique() {
        assertEquals("k_shi_tsu", Confusables.of("シ")?.id)
        assertEquals(listOf("ツ"), Confusables.othersOf("シ"))
        assertEquals(listOf("シ"), Confusables.othersOf("ツ"))
        assertEquals(listOf("ソ"), Confusables.othersOf("ン"))
        assertEquals(listOf("ン"), Confusables.othersOf("ソ"))
        assertEquals(listOf("れ", "わ"), Confusables.othersOf("ね"))
        assertEquals(listOf("め"), Confusables.othersOf("ぬ"))
        assertNull("多数假名没有易混组", Confusables.of("あ"))
        assertTrue(Confusables.othersOf("あ").isEmpty())

        // 每个字的 othersOf 都在自己的组内、不含自己
        val byChar = units.associateBy { it.ch }
        Confusables.groups.forEach { g ->
            g.chars.forEach { ch ->
                assertNotNull(byChar[ch])
                val others = Confusables.othersOf(ch)
                assertTrue(others.isNotEmpty() && ch !in others)
                assertTrue("$ch 的 othersOf 必须是同组其他字", others.all { it in g.chars })
            }
        }
    }
}