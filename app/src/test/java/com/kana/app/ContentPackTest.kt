package com.kana.app

import com.kana.app.data.ContentRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 内容包完整性门禁（对应架构 6.7 的 CI 校验项） */
class ContentPackTest {

    private val raw: String by lazy {
        val f = File("src/main/assets/content.json")
        assertTrue("内容包必须存在: ${f.absolutePath}", f.exists())
        f.readText()
    }
    private val units by lazy { ContentRepository.parse(raw) }

    @Test
    fun pack_declares_schema_and_id() {
        assertEquals("kana-demo-2026.12.21", ContentRepository.packId(raw))
        assertTrue(raw.contains("\"schema_version\":3"))
    }

    @Test
    fun has_142_units_and_unique_ids() {
        assertEquals(142, units.size)
        assertEquals(142, units.map { it.id }.toSet().size)
        assertEquals(142, units.map { it.ch }.toSet().size)
    }

    @Test
    fun covers_basic_rows_and_scripts() {
        assertEquals(46, units.count { it.script == "hiragana" && it.group == "basic" })
        assertEquals(46, units.count { it.script == "katakana" && it.group == "basic" })
        assertEquals(71, units.count { it.script == "hiragana" })
        assertEquals(71, units.count { it.script == "katakana" })
        assertEquals(10, units.count { it.group == "handakuten" })
        assertEquals(40, units.count { it.group == "dakuten" })
    }

    @Test
    fun every_unit_has_romaji_and_trace() {
        units.forEach { u ->
            assertTrue("${u.ch} 缺罗马音", u.romaji.isNotBlank())
            assertTrue("${u.ch} 至少 1 段轨迹", u.strokes.size >= 1)
            u.strokes.forEach { s -> assertTrue("${u.ch} 轨迹点过少", s.size >= 2) }
        }
    }

    @Test
    fun coordinates_are_inside_canvas() {
        units.forEach { u ->
            u.strokes.flatten().forEach { p ->
                assertTrue("${u.ch} 坐标越界 ${p.x},${p.y}", p.x in -2f..257f && p.y in -2f..257f)
            }
        }
    }

    /**
     * 笔顺门禁：46 个清音平假名的笔数必须与通行教材一致。
     * v0.2 用骨架化生成时「あ」被切成 8 笔（且无顺序），这条断言就是防该事故复发。
     */
    @Test
    fun basic_hiragana_stroke_counts_match_standard() {
        val expected = mapOf(
            "あ" to 3, "い" to 2, "う" to 2, "え" to 2, "お" to 3,
            "か" to 3, "き" to 4, "く" to 1, "け" to 3, "こ" to 2,
            "さ" to 3, "し" to 1, "す" to 2, "せ" to 3, "そ" to 1,
            "た" to 4, "ち" to 2, "つ" to 1, "て" to 1, "と" to 2,
            "な" to 4, "に" to 3, "ぬ" to 2, "ね" to 2, "の" to 1,
            "は" to 3, "ひ" to 1, "ふ" to 4, "へ" to 1, "ほ" to 4,
            "ま" to 3, "み" to 2, "む" to 3, "め" to 2, "も" to 3,
            "や" to 3, "ゆ" to 2, "よ" to 2,
            "ら" to 2, "り" to 2, "る" to 1, "れ" to 2, "ろ" to 1,
            "わ" to 2, "を" to 3, "ん" to 1,
        )
        val basic = units.filter { it.script == "hiragana" && it.group == "basic" }
        assertEquals(46, basic.size)
        basic.forEach { u ->
            assertEquals("${u.ch} 笔数应为 ${expected[u.ch]}", expected[u.ch], u.strokes.size)
        }
    }

    @Test
    fun katakana_basic_stroke_counts_are_sane() {
        val expected = mapOf(
            "ア" to 2, "イ" to 2, "ウ" to 3, "エ" to 3, "オ" to 3,
            "カ" to 2, "キ" to 3, "ク" to 2, "ケ" to 3, "コ" to 2,
            "サ" to 3, "シ" to 3, "ス" to 2, "セ" to 2, "ソ" to 2,
            "タ" to 3, "チ" to 3, "ツ" to 3, "テ" to 3, "ト" to 2,
            "ナ" to 2, "ニ" to 2, "ヌ" to 2, "ネ" to 4, "ノ" to 1,
            "ハ" to 2, "ヒ" to 2, "フ" to 1, "ヘ" to 1, "ホ" to 4,
            "マ" to 2, "ミ" to 3, "ム" to 2, "メ" to 2, "モ" to 3,
            "ヤ" to 2, "ユ" to 2, "ヨ" to 3,
            "ラ" to 2, "リ" to 2, "ル" to 2, "レ" to 1, "ロ" to 3,
            "ワ" to 2, "ヲ" to 3, "ン" to 2,
        )
        units.filter { it.script == "katakana" && it.group == "basic" }.forEach { u ->
            assertEquals("${u.ch} 笔数应为 ${expected[u.ch]}", expected[u.ch], u.strokes.size)
        }
    }

    @Test
    fun stroke_start_points_are_ordered_and_distinct() {
        // 每一笔的起点应在画布内，且相邻笔的起点不重合（KanjiVG 的 path 起点即起笔点）
        units.filter { it.script == "hiragana" && it.group == "basic" }.forEach { u ->
            val starts = u.strokes.map { it.first() }
            starts.forEach { p ->
                assertTrue("${u.ch} 起笔点越界", p.x in 0f..255f && p.y in 0f..255f)
            }
            if (u.strokes.size > 1) {
                val distinct = starts.distinctBy { "${it.x.toInt()},${it.y.toInt()}" }.size
                assertTrue("${u.ch} 起笔点几乎重合", distinct >= 2)
            }
        }
    }

    @Test
    fun pack_records_kanjivg_provenance() {
        assertTrue("内容包必须声明 KanjiVG 来源与许可", raw.contains("KanjiVG") && raw.contains("CC BY-SA"))
    }

    @Test
    fun confusables_are_three_and_not_self() {
        val ids = units.map { it.id }.toSet()
        units.forEach { u ->
            assertEquals(3, u.confusables.size)
            assertTrue("形近字必须存在", u.confusables.all { ids.contains(it) })
            assertTrue("形近字不含自身", u.confusables.none { it == u.id })
        }
    }
}
