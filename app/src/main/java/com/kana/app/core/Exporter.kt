package com.kana.app.core

/**
 * v4.0.0 导出构建（纯 Kotlin，无 Android 依赖，便于 JVM 单测断言）。
 *
 * 两块产物都在本地离线生成，不联网、不读取设备标识：
 * - [ankiTsv]：Anki 兼容 TSV（Tab 分隔、`#html:false`），列：假名 / 罗马音 / 汉字 / 中文 / 英文 / 读音 / 掌握度 / 错题；
 * - [progressCsv]：通用进度 CSV，列：cardId / 类型 / 条目 / 假名 / 罗马音 / 书写形 / 复习次数 / 遗忘次数 / 最近评分 / 掌握度 / 错题。
 *
 * 字段转义规则：
 * - TSV：制表符、回车、换行属于分隔/换行字符，统一替换为空格（不允许字段内出现）；
 * - CSV：字段含 `,` `"` 换行时整体用双引号包裹，内部双引号 doubled（RFC 4180）。
 */
object Exporter {

    /** 一条可导出的学习条目（假名 / 单词 / 短句 / 汉字共用）。 */
    data class ExportRow(
        val kind: String,
        val kana: String,
        val romaji: String,
        val write: String,
        val cn: String,
        val en: String,
        val reading: String,
        val mastery: String,
        val wrong: Int,
    )

    /** 一条进度记录（对应本机 card_state 一行）。 */
    data class ProgressRecord(
        val cardId: String,
        val kind: String,
        val item: String,
        val kana: String,
        val romaji: String,
        val write: String,
        val reps: Int,
        val lapses: Int,
        val lastRating: Int,
        val mastery: String,
        val wrong: Int,
    )

    const val HEADER_KANA = "假名"
    const val HEADER_ROMAJI = "罗马音"
    const val HEADER_WRITE = "汉字"
    const val HEADER_CN = "中文"
    const val HEADER_EN = "英文"
    const val HEADER_READING = "读音"
    const val HEADER_MASTERY = "掌握度"
    const val HEADER_WRONG = "错题"

    /** 掌握度标签（与卡片状态推导一致，详见 [Repo] 的 masterCount 口径）。 */
    const val MASTERY_NEW = "new"
    const val MASTERY_LEARNING = "learning"
    const val MASTERY_MASTERED = "mastered"

    private const val MASTED_S = 21.0
    private const val MASTERED_WINDOW_MS = 10L * 60L * 1000L

    /** 由卡片状态推导掌握度；无记录视为新词。 */
    fun masteryOf(state: CardState?, now: Long): String = when {
        state == null -> MASTERY_NEW
        state.reps <= 0 -> MASTERY_NEW
        state.s >= MASTED_S && state.dueAt - now > MASTERED_WINDOW_MS -> MASTERY_MASTERED
        else -> MASTERY_LEARNING
    }

    /** Anki 兼容 TSV 文本（不含 BOM；BOM 由 IO 层在写盘时补）。 */
    fun ankiTsv(rows: List<ExportRow>): String {
        val header = listOf(
            HEADER_KANA, HEADER_ROMAJI, HEADER_WRITE, HEADER_CN, HEADER_EN,
            HEADER_READING, HEADER_MASTERY, HEADER_WRONG,
        ).joinToString("\t")
        val body = rows.joinToString("\n") { r ->
            listOf(
                tsv(r.kana), tsv(r.romaji), tsv(r.write), tsv(r.cn), tsv(r.en),
                tsv(r.reading), tsv(r.mastery), r.wrong.toString(),
            ).joinToString("\t")
        }
        return "#separator:Tab\n#html:false\n$header\n$body\n"
    }

    /** 通用进度 CSV 文本（RFC 4180 引号转义）。 */
    fun progressCsv(records: List<ProgressRecord>): String {
        val header = listOf(
            "cardId", "kind", "item", "kana", "romaji", "write",
            "reps", "lapses", "lastRating", "mastery", "wrong",
        ).joinToString(",")
        val body = records.joinToString("\n") { r ->
            listOf(
                csv(r.cardId), csv(r.kind), csv(r.item), csv(r.kana), csv(r.romaji), csv(r.write),
                r.reps.toString(), r.lapses.toString(), r.lastRating.toString(),
                csv(r.mastery), r.wrong.toString(),
            ).joinToString(",")
        }
        return "$header\n$body\n"
    }

    /** TSV 字段：分隔/换行字符替换为空格。 */
    private fun tsv(v: String): String = v.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim()

    /** CSV 字段：必要时双引号包裹并转义内部引号。 */
    private fun csv(v: String): String {
        val needsQuote = v.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuote) return v
        return "\"" + v.replace("\"", "\"\"") + "\""
    }
}
