package com.kana.app.data

import android.content.Context
import com.kana.app.core.KanaUnit
import com.kana.app.core.Pt
import org.json.JSONObject

/**
 * 内容包装载（对应架构 5.4）：assets/content.json 即签名内容包中的 manifest + units。
 * 演示版直接从 assets 读取；生产版校验 Ed25519 签名后写入独立 content.db。
 */
object ContentRepository {

    const val ASSET = "content.json"

    fun load(context: Context): List<KanaUnit> =
        context.assets.open(ASSET).bufferedReader().use { it.readText() }.let { parse(it) }

    fun parse(raw: String): List<KanaUnit> {
        val root = JSONObject(raw)
        val arr = root.getJSONArray("units")
        val out = ArrayList<KanaUnit>(arr.length())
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
            val conf = ArrayList<String>()
            val cArr = o.getJSONArray("confusables")
            for (c in 0 until cArr.length()) conf += cArr.getString(c)
            out += KanaUnit(
                id = o.getString("id"),
                ch = o.getString("ch"),
                romaji = o.getString("romaji"),
                script = o.getString("script"),
                row = o.getString("row"),
                group = o.optString("group", "basic"),
                strokes = strokes,
                confusables = conf,
            )
        }
        return out
    }

    fun packId(raw: String): String = JSONObject(raw).optString("pack_id", "unknown")
}
