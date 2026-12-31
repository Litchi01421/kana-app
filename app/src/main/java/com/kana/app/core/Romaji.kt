package com.kana.app.core

/**
 * 假名 → 罗马音（给刚学五十音的孩子一个"能读出来"的拐杖）。
 *
 * 覆盖：46 清音 + 浊音/半浊音 + 常见拗音 + 小っ（促音）+ ー（长音）。
 * 例：あさの そら → "asa no sora"；けーき → "keeki"；がっこう → "gakkou"。
 */
object Romaji {

    private val single: Map<Char, String> = run {
        val m = HashMap<Char, String>()
        val groups = listOf(
            "あいうえお" to listOf("a", "i", "u", "e", "o"),
            "かきくけこ" to listOf("ka", "ki", "ku", "ke", "ko"),
            "さしすせそ" to listOf("sa", "shi", "su", "se", "so"),
            "たちつてと" to listOf("ta", "chi", "tsu", "te", "to"),
            "なにぬねの" to listOf("na", "ni", "nu", "ne", "no"),
            "はひふへほ" to listOf("ha", "hi", "fu", "he", "ho"),
            "まみむめも" to listOf("ma", "mi", "mu", "me", "mo"),
            "やゆよ" to listOf("ya", "yu", "yo"),
            "らりるれろ" to listOf("ra", "ri", "ru", "re", "ro"),
            "わをん" to listOf("wa", "o", "n"),
            "がぎぐげご" to listOf("ga", "gi", "gu", "ge", "go"),
            "ざじずぜぞ" to listOf("za", "ji", "zu", "ze", "zo"),
            "だぢづでど" to listOf("da", "ji", "zu", "de", "do"),
            "ばびぶべぼ" to listOf("ba", "bi", "bu", "be", "bo"),
            "ぱぴぷぺぽ" to listOf("pa", "pi", "pu", "pe", "po"),
        )
        for ((kana, roma) in groups) kana.forEachIndexed { i, ch -> m[ch] = roma[i] }
        // 片假名与平假名同音
        for ((ch, r) in m.entries.toList()) {
            val c = ch.code
            if (c in 0x3041..0x3096) m[(c + 0x60).toChar()] = r
        }
        m
    }

    /** 拗音：きゃ 等（两个字符） */
    private val combo: Map<String, String> = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
    )

    fun of(text: String): String {
        val out = StringBuilder()
        var i = 0
        val s = text
        while (i < s.length) {
            val c = s[i]
            if (c == 'っ') {
                i++
                if (i < s.length) {
                    val next = single[s[i]] ?: combo.getOrNull(s, i)?.take(1) ?: ""
                    out.append(next.firstOrNull() ?: "")
                }
                continue
            }
            if (c == 'ー') {
                val last = out.lastOrNull()
                if (last != null && last in "aeiou") out.append(last)
                i++
                continue
            }
            if (i + 1 < s.length) {
                val two = s.substring(i, i + 2)
                val c2 = combo[two]
                if (c2 != null) {
                    out.append(c2)
                    i += 2
                    continue
                }
            }
            val r = single[c]
            if (r != null) {
                out.append(r)
            } else if (c == ' ' || c == '　') {
                out.append(' ')
            }
            i++
        }
        return out.toString().trim().replace(Regex(" +"), " ")
    }

    private fun Map<String, String>.getOrNull(s: String, i: Int): String? =
        if (i + 1 < s.length) this[s.substring(i, i + 2)] else null
}