package com.kana.app.ui

import com.kana.app.core.ContentEn
import com.kana.app.core.KanaUnit
import java.text.Normalizer
import java.util.Locale

/**
 * 字源记忆法（平假名 = 汉字草书、片假名 = 汉字偏旁）。
 *
 * 学术依据：Paivio 双重编码 + Mnemonic keyword 法对第二语言假名形音联结的保持效果优于纯重复
 * （Levin 等 1992；Kikuchi 等 2006 的假名记忆法实验）。对儿童而言，把「あ」挂到熟悉的「安」上，
 * 比孤立记形状更省工作记忆。学习路径里：新字在认读前展示字源，复习答完后展示，书写页常驻提示。
 */
data class KanaOrigin(
    val kanji: String,
    val hint: String,
    /** 浊音/半浊音时指向基础假名；清音为 null */
    val derivedFrom: Char? = null,
)

private val HIRA: Map<Char, String> = mapOf(
    'あ' to "安", 'い' to "以", 'う' to "宇", 'え' to "衣", 'お' to "於",
    'か' to "加", 'き' to "幾", 'く' to "久", 'け' to "計", 'こ' to "己",
    'さ' to "左", 'し' to "之", 'す' to "寸", 'せ' to "世", 'そ' to "曽",
    'た' to "太", 'ち' to "知", 'つ' to "川", 'て' to "天", 'と' to "止",
    'な' to "奈", 'に' to "仁", 'ぬ' to "奴", 'ね' to "祢", 'の' to "乃",
    'は' to "波", 'ひ' to "比", 'ふ' to "不", 'へ' to "部", 'ほ' to "保",
    'ま' to "末", 'み' to "美", 'む' to "武", 'め' to "女", 'も' to "毛",
    'や' to "也", 'ゆ' to "由", 'よ' to "与",
    'ら' to "良", 'り' to "利", 'る' to "留", 'れ' to "礼", 'ろ' to "呂",
    'わ' to "和", 'を' to "遠", 'ん' to "无",
)

private val KATA: Map<Char, String> = mapOf(
    'ア' to "阿", 'イ' to "伊", 'ウ' to "宇", 'エ' to "江", 'オ' to "於",
    'カ' to "加", 'キ' to "幾", 'ク' to "久", 'ケ' to "介", 'コ' to "己",
    'サ' to "散", 'シ' to "之", 'ス' to "須", 'セ' to "世", 'ソ' to "曽",
    'タ' to "多", 'チ' to "千", 'ツ' to "川", 'テ' to "天", 'ト' to "止",
    'ナ' to "奈", 'ニ' to "仁", 'ヌ' to "奴", 'ネ' to "祢", 'ノ' to "乃",
    'ハ' to "八", 'ヒ' to "比", 'フ' to "不", 'ヘ' to "部", 'ホ' to "保",
    'マ' to "万", 'ミ' to "三", 'ム' to "牟", 'メ' to "女", 'モ' to "毛",
    'ヤ' to "也", 'ユ' to "由", 'ヨ' to "与",
    'ラ' to "良", 'リ' to "利", 'ル' to "流", 'レ' to "礼", 'ロ' to "呂",
    'ワ' to "和", 'ヲ' to "乎", 'ン' to "尓",
)

private fun baseOrigin(ch: Char, english: Boolean = false): KanaOrigin? {
    HIRA[ch]?.let {
        val hint = if (english) ContentEn.MNEMONIC_HIRA[ch].orEmpty() else "平假名「$ch」来自汉字「$it」的草书"
        return KanaOrigin(it, hint)
    }
    KATA[ch]?.let {
        val hint = if (english) ContentEn.MNEMONIC_KATA[ch].orEmpty() else "片假名「$ch」取自汉字「$it」的偏旁"
        return KanaOrigin(it, hint)
    }
    return null
}

/**
 * 查询某个假名的字源。浊音 / 半浊音会回落到基础假名，并说明「加了浊点」。
 * 例：が → 字源「加」；提示「「が」是「か」加上浊点，读作 ga；字源同样来自「加」」。
 */
fun originOf(unit: KanaUnit, english: Boolean = false): KanaOrigin? = originOf(unit.ch, unit.romaji, english)

fun originOf(ch: String, romaji: String = "", english: Boolean = false): KanaOrigin? {
    if (ch.isEmpty()) return null
    val plain = ch.first()
    val nfd = Normalizer.normalize(ch, Normalizer.Form.NFD)
    val hasMark = nfd.any { it == '\u3099' || it == '\u309A' }
    if (!hasMark) return baseOrigin(plain, english)
    val base = nfd.firstOrNull { it != '\u3099' && it != '\u309A' } ?: return null
    val origin = baseOrigin(base) ?: return null
    val handaku = nfd.contains('\u309A')
    val hint = if (english) {
        val markEn = if (handaku) ContentEn.MARK_HANDAKUTEN else ContentEn.MARK_DAKUTEN
        val read = if (romaji.isNotEmpty()) romaji else "-"
        String.format(Locale.US, ContentEn.VOICED_HINT_TEMPLATE, ch, base.toString(), markEn, read, origin.kanji)
    } else {
        val mark = if (handaku) "半浊点" else "浊点"
        val read = if (romaji.isNotEmpty()) "，读作 $romaji" else ""
        "「$ch」是「$base」加上$mark$read；字源同样来自「${origin.kanji}」"
    }
    return KanaOrigin(kanji = origin.kanji, hint = hint, derivedFrom = base)
}