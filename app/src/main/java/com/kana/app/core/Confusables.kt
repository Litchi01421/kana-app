package com.kana.app.core

/**
 * 形近假名对比卡（v3.2.0）。
 *
 * 现状：`content.json` 里每个假名都带 3 个 `confusables`（用于做题干扰项与 [Games] 的干扰项排序），
 * 但孩子做题选错后只知道「错」，没有一处能**并排看清**「シ / ツ 到底差在哪」。
 * 这里维护一份经过挑选的教学分组（每组 2~3 个假名 + 一句可读的区分要点），
 * 供五十音图的「易混假名对比卡」使用；分组与内容包保持可校验关系（[validate] 在单测里跑）。
 *
 * 选题依据：
 * - 平假名：ぬ/め、ね/れ/わ、る/ろ、き/さ、は/ば/ぱ、ふ/ぶ/ぷ（来自「女・礼・留」等草书同源或只差浊点）；
 * - 片假名：シ/ツ、ソ/ン、ク/ワ/フ、コ/ヨ/ロ、ハ/バ/パ、チ/テ（同源偏旁或只差一笔/浊点）；
 * - 其中大多数组合在 `content.json` 的 `confusables` 里互为干扰项（单测要求 ≥9 组有数据支撑），
 *   经典的 シ/ツ 与 ソ/ン 在数据里没有互指，由本表补上。
 */
data class ConfusableGroup(
    /** 稳定 id（测试与埋点用） */
    val id: String,
    /** "hiragana" | "katakana" */
    val script: String,
    /** 2~3 个假名，顺序即并排展示顺序（通常按「先学、更常见」在前） */
    val chars: List<String>,
    /** 一句区分要点（中文，面向家长与 8 岁以上孩子；含形状/笔顺/浊点线索） */
    val hint: String,
) {
    /** 英文要点（v3.4.0 国际化二期：来自 [ContentEn.CONFUSABLE_EN]，键 = [id]；非中文界面使用） */
    val hintEn: String get() = ContentEn.CONFUSABLE_EN[id].orEmpty()
}

object Confusables {

    val groups: List<ConfusableGroup> = listOf(
        // ---------------- 平假名 ----------------
        ConfusableGroup(
            id = "h_nu_me", script = "hiragana", chars = listOf("ぬ", "め"),
            hint = "ぬ 的结尾要多绕一个小圈；め 是「女」的草书，写到中间就收笔，没有圈。",
        ),
        ConfusableGroup(
            id = "h_ne_re_wa", script = "hiragana", chars = listOf("ね", "れ", "わ"),
            hint = "三胞胎：ね 结尾打圈；れ 竖笔穿出去向右上挑；わ 竖笔往右绕一下就回钩。",
        ),
        ConfusableGroup(
            id = "h_ru_ro", script = "hiragana", chars = listOf("る", "ろ"),
            hint = "ろ 写完就收笔；る 末尾还要绕一个小圈，看到圈就念 ru。",
        ),
        ConfusableGroup(
            id = "h_ki_sa", script = "hiragana", chars = listOf("き", "さ"),
            hint = "き 下面有两横（ki）；さ 下面只有一横（sa）。",
        ),
        ConfusableGroup(
            id = "h_ha_ba_pa", script = "hiragana", chars = listOf("は", "ば", "ぱ"),
            hint = "は 右上加两点（浊点）念 ba → ば；加一个小圈（半浊点）念 pa → ぱ。",
        ),
        ConfusableGroup(
            id = "h_fu_bu_pu", script = "hiragana", chars = listOf("ふ", "ぶ", "ぷ"),
            hint = "ふ 加两点念 bu → ぶ；加小圈念 pu → ぷ。点和圈的位置都在右上角。",
        ),
        // ---------------- 片假名 ----------------
        ConfusableGroup(
            id = "k_shi_tsu", script = "katakana", chars = listOf("シ", "ツ"),
            hint = "シ（shi）两点偏竖排、长撇从左下往右上挑；ツ（tsu）两点偏横排、长撇从右上往左下撇。",
        ),
        ConfusableGroup(
            id = "k_so_n", script = "katakana", chars = listOf("ソ", "ン"),
            hint = "ソ（so）起笔在右上、长撇往左下甩；ン（n）起笔在左下、往右上挑。",
        ),
        ConfusableGroup(
            id = "k_ku_wa_fu", script = "katakana", chars = listOf("ク", "ワ", "フ"),
            hint = "フ 只有一笔；ク 的第二笔穿过第一笔；ワ 的第二笔不穿出去，末端往里收。",
        ),
        ConfusableGroup(
            id = "k_ko_yo_ro", script = "katakana", chars = listOf("コ", "ヨ", "ロ"),
            hint = "コ 只有两笔、开口向左；ヨ 里面多两横；ロ 四边封口，像一个小方框。",
        ),
        ConfusableGroup(
            id = "k_ha_ba_pa", script = "katakana", chars = listOf("ハ", "バ", "パ"),
            hint = "ハ 右上加两点念 ba → バ；加小圈念 pa → パ。",
        ),
        ConfusableGroup(
            id = "k_chi_te", script = "katakana", chars = listOf("チ", "テ"),
            hint = "チ 先撇后横，像「千」；テ 先横后撇，像「天」。",
        ),
    )

    fun forScript(script: String): List<ConfusableGroup> = groups.filter { it.script == script }

    /** 某字所属的对比组；不在表里返回 null（大多数假名没有易混组） */
    fun of(char: String): ConfusableGroup? = groups.firstOrNull { char in it.chars }

    /** 与 [char] 易混的其他字（不含自己）；不在表里返回空列表 */
    fun othersOf(char: String): List<String> = of(char)?.chars?.filter { it != char } ?: emptyList()

    /**
     * 与内容包做一致性校验；返回错误清单（空 = 通过）。
     * 单测 [ConfusablesTest] 要求返回空，所以新增分组时写错字会立刻在 CI 暴露。
     */
    fun validate(units: List<KanaUnit>): List<String> {
        val errors = ArrayList<String>()
        val byChar = units.associateBy { it.ch }
        val seenChars = HashSet<String>()
        val seenIds = HashSet<String>()
        if (groups.size < 8) errors += "对比组少于 8 组：${groups.size}"
        for (g in groups) {
            if (!seenIds.add(g.id)) errors += "重复的组 id：${g.id}"
            if (g.script != "hiragana" && g.script != "katakana") errors += "${g.id} 的 script 非法：${g.script}"
            if (g.chars.size !in 2..3) errors += "${g.id} 的字数应为 2~3：${g.chars}"
            if (g.hint.isBlank() || g.hint.length < 8) errors += "${g.id} 缺少可读的区分要点"
            for (ch in g.chars) {
                val u = byChar[ch] ?: run { errors += "${g.id} 的字「$ch」不在内容包里"; null } ?: continue
                if (u.script != g.script) errors += "${g.id} 混入了另一种文字：$ch (${u.script})"
                if (!seenChars.add("${g.script}:$ch")) errors += "字「$ch」(${g.script}) 出现在多个对比组里"
            }
        }
        for (script in listOf("hiragana", "katakana")) {
            if (forScript(script).size < 4) errors += "$script 对比组少于 4 组"
        }
        return errors
    }

    /**
     * 组内有多少对在内容包 `confusables` 里互为干扰项（用于说明分组有数据依据）。
     * 例：["ね","れ","わ"] 三对全中 → 3。
     */
    fun mutualPairCount(group: ConfusableGroup, units: List<KanaUnit>): Int {
        val byChar = units.associateBy { it.ch }
        var n = 0
        for (i in group.chars.indices) {
            for (j in i + 1 until group.chars.size) {
                val a = byChar[group.chars[i]] ?: continue
                val b = byChar[group.chars[j]] ?: continue
                if (b.id in a.confusables && a.id in b.confusables) n++
            }
        }
        return n
    }
}