package com.kana.app.data

import android.content.Context
import com.kana.app.core.KanjiUnit
import com.kana.app.core.Pt
import org.json.JSONObject

/**
 * N5 汉字笔顺包装载：assets/kanji.json。
 * 解析与 [ContentRepository] 同范式；KanjiVG 署名见 [KanjiRepository.license] / copyright。
 */
object KanjiRepository {

    const val ASSET = "kanji.json"

    fun load(context: Context): List<KanjiUnit> =
        context.assets.open(ASSET).bufferedReader().use { it.readText() }.let { parse(it) }

    fun parse(raw: String): List<KanjiUnit> {
        val root = JSONObject(raw)
        val arr = root.getJSONArray("items")
        val out = ArrayList<KanjiUnit>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val strokes = ArrayList<List<Pt>>()
            val sArr = o.getJSONArray("strokes")
            for (s in 0 until sArr.length()) {
                val pts = ArrayList<Pt>()
                val pArr = sArr.getJSONArray(s)
                for (p in 0 until pArr.length()) {
                    val pair = pArr.getJSONArray(p)
                    pts += Pt(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat())
                }
                if (pts.size >= 2) strokes += pts
            }
            out += KanjiUnit(
                id = o.getString("id"),
                char = o.getString("char"),
                on = o.getString("on"),
                kun = o.getString("kun"),
                cn = o.getString("cn"),
                en = o.getString("en"),
                ex = o.optString("ex"),
                exCn = o.optString("exCn"),
                strokes = strokes,
            )
        }
        return out
    }

    /** 四选一干扰项：优先同读音（训读/音读），不足按顺序补齐；返回含正确字在内的 count 个。 */
    fun options(kanji: KanjiUnit, all: List<KanjiUnit>, count: Int = 4): List<KanjiUnit> {
        val sameReading = all.filter { it.id != kanji.id && (it.kun == kanji.kun || it.on == kanji.on) }
        val others = all.filter { it.id != kanji.id && it.kun != kanji.kun && it.on != kanji.on }
        val picked = LinkedHashMap<String, KanjiUnit>()
        (sameReading + others).forEach { if (picked.size < count - 1) picked.putIfAbsent(it.id, it) }
        val list = picked.values.toMutableList()
        list.add(kanji)
        return list.sortedBy { it.id.hashCode() * 31 + 7 }
    }
}
