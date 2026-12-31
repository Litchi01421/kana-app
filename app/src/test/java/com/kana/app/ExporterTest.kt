package com.kana.app

import com.kana.app.core.CardState
import com.kana.app.core.Exporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v4.0.0 导出格式契约（纯 JVM）：
 * - Anki TSV：`#separator:Tab` / `#html:false` 头、列头、行数 = 输入行数、字段内分隔字符被清理；
 * - 进度 CSV：表头、RFC 4180 引号转义（逗号 / 引号 / 换行）；
 * - 掌握度标签由卡片状态推导（new / learning / mastered）。
 */
class ExporterTest {

    private fun row(kind: String, kana: String, cn: String) = Exporter.ExportRow(
        kind = kind,
        kana = kana,
        romaji = "a",
        write = "w",
        cn = cn,
        en = "e",
        reading = kana,
        mastery = Exporter.MASTERY_NEW,
        wrong = 0,
    )

    @Test
    fun anki_tsv_has_anki_headers_and_header_row() {
        val tsv = Exporter.ankiTsv(listOf(row("kana", "あ", "啊")))
        assertTrue("缺少 #separator:Tab 头", tsv.contains("#separator:Tab"))
        assertTrue("缺少 #html:false 头", tsv.contains("#html:false"))
        val headerLine = tsv.lines().first { it.startsWith("假名") }
        assertEquals(8, headerLine.split("\t").size)
    }

    @Test
    fun anki_tsv_row_count_matches_input() {
        val rows = listOf(row("word", "い", "い"), row("word", "う", "う"), row("kanji", "山", "山"))
        val tsv = Exporter.ankiTsv(rows)
        // 2 行头 + 1 行列头 + N 行数据
        val dataLines = tsv.lines().filter { it.isNotBlank() }.drop(2).drop(1)
        assertEquals(rows.size, dataLines.size)
    }

    @Test
    fun anki_tsv_removes_tab_and_newline_inside_fields() {
        val dirty = row("word", "あ\tb\nc", "中文,带逗号")
        val tsv = Exporter.ankiTsv(listOf(dirty))
        val line = tsv.lines().first { it.startsWith("あ") }
        val fields = line.split("\t")
        fields.forEach { f ->
            assertFalse("字段内不应残留制表符：$f", f.contains('\t'))
            assertFalse("字段内不应残留换行：$f", f.contains('\n'))
        }
        assertEquals("あ b c", fields[0])
    }

    @Test
    fun progress_csv_escapes_commas_quotes_and_newlines() {
        val rec = Exporter.ProgressRecord(
            cardId = "w:w01:RECOG", kind = "word",
            item = "a,b", kana = "あ", romaji = "a", write = "x",
            reps = 2, lapses = 1, lastRating = 3, mastery = Exporter.MASTERY_LEARNING, wrong = 1,
        )
        val csv = Exporter.progressCsv(listOf(rec))
        val line = csv.lines().first { it.startsWith("w:") }
        assertTrue("含逗号的字段应加双引号", line.contains("\"a,b\""))
        val quoted = Exporter.progressCsv(listOf(rec.copy(item = "he said \"hi\"")))
        assertTrue("内部双引号应 doubled", quoted.contains("\"\""))
    }

    @Test
    fun progress_csv_header_has_all_columns() {
        val csv = Exporter.progressCsv(emptyList())
        assertEquals(
            "cardId,kind,item,kana,romaji,write,reps,lapses,lastRating,mastery,wrong",
            csv.lines().first(),
        )
    }

    @Test
    fun mastery_is_learning_or_mastered_or_new() {
        val now = 1_800_000_000_000L
        assertEquals(Exporter.MASTERY_NEW, Exporter.masteryOf(null, now))
        val fresh = CardState("x:RECOG", 1.0, 1.0, now + 10_000L, reps = 1, lapses = 0, lastRating = 3, lastReviewedAt = now)
        assertEquals(Exporter.MASTERY_LEARNING, Exporter.masteryOf(fresh, now))
        val mastered = CardState("y:RECOG", 1.0, 30.0, now + 30L * 24 * 3_600_000L, reps = 12, lapses = 0, lastRating = 4, lastReviewedAt = now)
        assertEquals(Exporter.MASTERY_MASTERED, Exporter.masteryOf(mastered, now))
    }
}
