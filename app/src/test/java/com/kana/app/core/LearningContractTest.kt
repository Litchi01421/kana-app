package com.kana.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/**
 * v4.7.0 学习科学黄金契约（纯 JVM，夹具 oracle = APP 编译产物，不改夹具、不放宽容差）：
 * - `LearningScience`：retentionFor 12 / predictedRetention 26（含 state=null）/ forecast 14 天 +
 *   forecastEmpty 7 个 0 / intervalFactor 9 / adaptiveNewLimit 63 / estimatedMinutes 8 / stars 36 /
 *   rankProgress 9；
 * - `ChannelMastery.report`：summaries 3 / rowWeak / weakest / drillCards 逐字段全等。
 *
 * 容差：Float 按相对 `1e-6 * max(1,|expect|)`；Double 按相对 `1e-9 * max(1,|expect|)`；
 * Int / String / Boolean / null 全等。每个列表均做条数自检，防止读空假绿。
 */
class LearningContractTest {

    private val root: JSONObject = JSONObject(load("learning_cases.json"))
    private val floatRel: Double = root.getJSONObject("tolerance").getDouble("floatRel")
    private val doubleRel = 1e-9

    private fun load(name: String): String =
        requireNotNull(javaClass.classLoader).getResource("contract/v4.7.0/$name")
            .readText(Charsets.UTF_8)

    private fun assertDoubleClose(actual: Double, expect: Double, label: String) {
        val tol = doubleRel * max(1.0, abs(expect))
        assertTrue("$label: actual=$actual expect=$expect tol=$tol", abs(actual - expect) <= tol)
    }

    private fun assertFloatClose(actual: Float, expect: Float, label: String) {
        val tol = floatRel * max(1.0, abs(expect.toDouble())).toFloat()
        assertTrue("$label: actual=$actual expect=$expect tol=$tol", abs(actual - expect) <= tol)
    }

    private fun stateOf(o: JSONObject): CardState = CardState(
        cardId = o.getString("cardId"),
        d = o.getDouble("d"),
        s = o.getDouble("s"),
        dueAt = o.getLong("dueAt"),
        reps = o.optInt("reps", 0),
        lapses = o.optInt("lapses", 0),
        lastRating = o.optInt("lastRating", 0),
        lastReviewedAt = o.optLong("lastReviewedAt", 0L),
    )

    private fun unitOf(o: JSONObject): KanaUnit = KanaUnit(
        id = o.getString("id"),
        ch = o.getString("ch"),
        romaji = "",
        script = "hira",
        row = o.getString("row"),
        group = "basic",
        strokes = emptyList(),
        confusables = emptyList(),
    )

    @Test
    fun retention_for_matches_golden() {
        val arr = root.getJSONArray("retentionFor")
        assertEquals(12, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertDoubleClose(
                LearningScience.retentionFor(o.getInt("learnedCards"), o.getInt("lapses")),
                o.getDouble("expect"),
                "retentionFor-$i",
            )
        }
    }

    @Test
    fun predicted_retention_matches_golden() {
        val arr = root.getJSONArray("predictedRetention")
        assertEquals(26, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val state = if (o.isNull("state")) null else stateOf(o.getJSONObject("state"))
            assertDoubleClose(
                LearningScience.predictedRetention(state, o.getLong("now")),
                o.getDouble("expect"),
                "predictedRetention-$i",
            )
        }
    }

    @Test
    fun forecast_matches_golden() {
        val o = root.getJSONObject("forecast")
        val states = o.getJSONArray("states").let { arr ->
            List(arr.length()) { stateOf(arr.getJSONObject(it)) }
        }
        val expect = o.getJSONArray("expect")
        assertEquals(14, expect.length())
        val curve = LearningScience.forecast(states, o.getLong("now"), o.getInt("days"))
        assertEquals(14, curve.size)
        for (i in 0 until expect.length()) {
            assertFloatClose(curve[i], expect.getDouble(i).toFloat(), "forecast-$i")
        }
    }

    @Test
    fun forecast_empty_is_all_zero() {
        val o = root.getJSONObject("forecastEmpty")
        val expect = o.getJSONArray("expect")
        assertEquals(7, expect.length())
        val curve = LearningScience.forecast(emptyList(), o.getLong("now"), o.getInt("days"))
        assertEquals(7, curve.size)
        for (i in 0 until expect.length()) {
            assertFloatClose(curve[i], expect.getDouble(i).toFloat(), "forecastEmpty-$i")
        }
    }

    @Test
    fun interval_factor_matches_golden() {
        val arr = root.getJSONArray("intervalFactor")
        assertEquals(9, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertDoubleClose(
                LearningScience.intervalFactor(o.getDouble("retention")),
                o.getDouble("expect"),
                "intervalFactor-$i",
            )
        }
    }

    @Test
    fun adaptive_new_limit_matches_golden() {
        val arr = root.getJSONArray("adaptiveNewLimit")
        assertEquals(63, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertEquals(
                "adaptiveNewLimit-$i",
                o.getInt("expect"),
                LearningScience.adaptiveNewLimit(o.getInt("base"), o.getDouble("recentAccuracy")),
            )
        }
    }

    @Test
    fun estimated_minutes_matches_golden() {
        val arr = root.getJSONArray("estimatedMinutes")
        assertEquals(8, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertFloatClose(
                LearningScience.estimatedMinutes(o.getInt("cards")),
                o.getDouble("expect").toFloat(),
                "estimatedMinutes-$i",
            )
        }
    }

    @Test
    fun stars_matches_golden() {
        val arr = root.getJSONArray("stars")
        assertEquals(36, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertEquals(
                "stars-$i",
                o.getInt("expect"),
                LearningScience.stars(o.getInt("correct"), o.getInt("total"), o.getDouble("avgStroke").toFloat()),
            )
        }
    }

    @Test
    fun rank_progress_matches_golden() {
        val arr = root.getJSONArray("rankProgress")
        assertEquals(9, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val pair = LearningScience.rankProgress(o.getInt("masteredCards"))
            val e = o.getJSONObject("expect")
            assertEquals("rankProgress-$i.rank", e.getInt("rank"), pair.first)
            assertFloatClose(pair.second, e.getDouble("into").toFloat(), "rankProgress-$i.into")
        }
    }

    @Test
    fun mastery_report_matches_golden() {
        val m = root.getJSONObject("mastery")
        val now = m.getLong("now")
        val minAttempts = m.getInt("minAttempts")
        val limit = m.getInt("limit")

        val units = m.getJSONArray("units").let { arr -> List(arr.length()) { unitOf(arr.getJSONObject(it)) } }
        val states = LinkedHashMap<String, CardState>()
        m.getJSONArray("states").let { arr ->
            for (i in 0 until arr.length()) {
                val st = stateOf(arr.getJSONObject(i))
                states[st.cardId] = st
            }
        }
        val logs = m.getJSONArray("logs").let { arr ->
            List(arr.length()) { i ->
                val l = arr.getJSONObject(i)
                WrongDrill.Log(
                    cardId = l.getString("cardId"),
                    skill = Skill.valueOf(l.getString("skill")),
                    ts = l.getLong("ts"),
                    correct = l.getBoolean("correct"),
                )
            }
        }

        val rep = ChannelMastery.report(units, states, logs, now, minAttempts, limit)
        val expect = m.getJSONObject("expect")

        // summaries（CHANNELS 顺序：RECOG / AUDIO / WRITE）
        val expectSummaries = expect.getJSONArray("summaries")
        assertEquals("summaries 条数", expectSummaries.length(), rep.summaries.size)
        for (i in 0 until expectSummaries.length()) {
            val e = expectSummaries.getJSONObject(i)
            val s = rep.summaries[i]
            assertEquals("summaries[$i].skill", e.getString("skill"), s.skill.name)
            assertEquals("summaries[$i].attempts", e.getInt("attempts"), s.attempts)
            assertEquals("summaries[$i].correct", e.getInt("correct"), s.correct)
            assertEquals("summaries[$i].mastered", e.getInt("mastered"), s.mastered)
            assertEquals("summaries[$i].measured", e.getInt("measured"), s.measured)
            if (e.isNull("accuracyPercent")) {
                assertEquals("summaries[$i].accuracyPercent null", null, s.accuracyPercent)
            } else {
                assertEquals("summaries[$i].accuracyPercent", e.getInt("accuracyPercent"), s.accuracyPercent)
            }
        }

        // rowWeak
        val expectRowWeak = expect.getJSONArray("rowWeak")
        assertEquals("rowWeak 条数", expectRowWeak.length(), rep.rowWeak.size)
        for (i in 0 until expectRowWeak.length()) {
            val e = expectRowWeak.getJSONObject(i)
            val w = rep.rowWeak[i]
            assertEquals("rowWeak[$i].row", e.getString("row"), w.row)
            if (e.isNull("skill")) {
                assertEquals("rowWeak[$i].skill null", null, w.skill)
            } else {
                assertEquals("rowWeak[$i].skill", e.getString("skill"), w.skill?.name)
            }
            if (e.isNull("accuracyPercent")) {
                assertEquals("rowWeak[$i].accuracyPercent null", null, w.accuracyPercent)
            } else {
                assertEquals("rowWeak[$i].accuracyPercent", e.getInt("accuracyPercent"), w.accuracyPercent)
            }
            assertEquals("rowWeak[$i].attempts", e.getInt("attempts"), w.attempts)
        }

        // weakest
        val expectWeakest = expect.getJSONArray("weakest")
        assertEquals("weakest 条数", expectWeakest.length(), rep.weakest.size)
        for (i in 0 until expectWeakest.length()) {
            val e = expectWeakest.getJSONObject(i)
            val w = rep.weakest[i]
            assertEquals("weakest[$i].unitId", e.getString("unitId"), w.unitId)
            assertEquals("weakest[$i].ch", e.getString("ch"), w.ch)
            assertEquals("weakest[$i].skill", e.getString("skill"), w.skill.name)
            assertEquals("weakest[$i].attempts", e.getInt("attempts"), w.attempts)
            assertEquals("weakest[$i].correct", e.getInt("correct"), w.correct)
            assertEquals("weakest[$i].accuracyPercent", e.getInt("accuracyPercent"), w.accuracyPercent)
            assertEquals("weakest[$i].cardId", e.getString("cardId"), w.cardId)
        }

        // drillCards：weakest 按 cardId 去重后的卡片序列
        val drill = ChannelMastery.drillCards(rep.weakest)
        val expectDrill = expect.getJSONArray("drillCards")
        assertEquals("drillCards 条数", expectDrill.length(), drill.size)
        for (i in 0 until expectDrill.length()) {
            assertEquals("drillCards[$i]", expectDrill.getString(i), drill[i].cardId)
        }
    }
}
