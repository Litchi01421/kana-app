package com.kana.app.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max

/**
 * v4.6.0 双线 golden 契约（纯 JVM，夹具 oracle 来自 APP 编译产物，不改夹具、不放宽容差）：
 * - FSRS：first 20 / review 28 / retrievability 9 / retentionFactor 8 / intervalOf 24 / mastery 8（含 null state）；
 * - Planner：7 场景 `SessionBuilder.build` 的 cardId 序列 + `snapshot` 5 字段；
 * - ContentPack：30 条 `Backup.decode` → OK / `BackupException.code`。
 *
 * 容差（夹具 `tolerance`）：浮点按相对 `1e-9 * max(1,|expect|)`；`dueAt` 允许 ±1 ms；
 * `cards` 顺序与 `snapshot` 整数必须完全相等。每个列表均做条数自检，防止读空假绿。
 */
class GoldenContractTest {

    private val root: JSONObject = JSONObject(load("golden_cases.json"))
    private val packs: JSONObject = JSONObject(load("contentpack_cases.json"))
    private val relTol: Double = root.getJSONObject("tolerance").getDouble("floatRel")
    private val dueAtTolMs: Long = root.getJSONObject("tolerance").getLong("dueAtAbsMs")

    private fun load(name: String): String =
        requireNotNull(javaClass.classLoader).getResource("contract/v4.6.0/$name")
            .readText(Charsets.UTF_8)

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

    private fun assertClose(actual: Double, expect: Double, label: String) {
        val tol = relTol * max(1.0, abs(expect))
        assertTrue("$label: actual=$actual expect=$expect tol=$tol", abs(actual - expect) <= tol)
    }

    private fun assertScheduled(actual: Scheduled, e: JSONObject, label: String) {
        assertClose(actual.d, e.getDouble("d"), "$label.d")
        assertClose(actual.s, e.getDouble("s"), "$label.s")
        assertClose(actual.intervalDays, e.getDouble("intervalDays"), "$label.intervalDays")
        assertTrue("$label.dueAt: actual=${actual.dueAt} expect=${e.getLong("dueAt")} tol=${dueAtTolMs}ms",
            abs(actual.dueAt - e.getLong("dueAt")) <= dueAtTolMs)
    }

    @Test
    fun fsrs_first_review_matches_golden() {
        val arr = root.getJSONObject("fsrs").getJSONArray("first")
        assertEquals(20, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val scheduled = Fsrs.firstReview(
                Rating.of(o.getInt("rating")), o.getLong("now"), o.getString("cardId"), 0.9,
            )
            assertScheduled(scheduled, o.getJSONObject("expect"), o.getString("id"))
        }
    }

    @Test
    fun fsrs_review_matches_golden() {
        val arr = root.getJSONObject("fsrs").getJSONArray("review")
        assertEquals(28, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val scheduled = Fsrs.review(
                stateOf(o.getJSONObject("state")), Rating.of(o.getInt("rating")),
                o.getLong("now"), 0.9,
            )
            assertScheduled(scheduled, o.getJSONObject("expect"), o.optString("id", "review-$i"))
        }
    }

    @Test
    fun fsrs_retrievability_matches_golden() {
        val arr = root.getJSONObject("fsrs").getJSONArray("retrievability")
        assertEquals(9, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertClose(Fsrs.retrievability(o.getDouble("elapsedDays"), o.getDouble("s")),
                o.getDouble("expect"), "retrievability-$i")
        }
    }

    @Test
    fun fsrs_retention_factor_matches_golden() {
        val arr = root.getJSONObject("fsrs").getJSONArray("retentionFactor")
        assertEquals(8, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            assertClose(Fsrs.retentionFactor(o.getDouble("retention")),
                o.getDouble("expect"), "retentionFactor-$i")
        }
    }

    @Test
    fun fsrs_interval_of_matches_golden() {
        val arr = root.getJSONObject("fsrs").getJSONArray("intervalOf")
        assertEquals(24, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val interval = Fsrs.intervalOf(
                o.getDouble("s"), Rating.of(o.getInt("rating")), o.getString("cardId"),
                o.getInt("reps"), 0.9,
            )
            assertClose(interval, o.getDouble("expect"), "intervalOf-$i")
        }
    }

    @Test
    fun mastery_matches_golden() {
        val arr = root.getJSONArray("mastery")
        assertEquals(8, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val st = if (o.isNull("state")) null else stateOf(o.getJSONObject("state"))
            val now = o.getLong("now")
            val e = o.getJSONObject("expect")
            assertEquals(e.getBoolean("mastered21"), Fsrs.mastered(st, now, 21.0))
            assertEquals(e.getBoolean("mastered30"), Fsrs.mastered(st, now, 30.0))
            assertEquals(e.getBoolean("dueSoon"), Fsrs.isDueSoon(st, now, 600000L))
        }
    }

    @Test
    fun planner_build_and_snapshot_match_golden() {
        val arr = root.getJSONArray("planner")
        assertEquals(7, arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val now = o.getLong("now")
            val units = o.getJSONArray("units").let { u: JSONArray ->
                List(u.length()) { j ->
                    KanaUnit(u.getString(j), "", "", "", "", "", emptyList(), emptyList())
                }
            }
            val states = LinkedHashMap<String, CardState>()
            val stateArr = o.optJSONArray("states")
            if (stateArr != null) {
                for (j in 0 until stateArr.length()) {
                    val st = stateOf(stateArr.getJSONObject(j))
                    states[st.cardId] = st
                }
            }
            val cards = SessionBuilder.build(
                units, states, now, o.getInt("newLimit"), o.getInt("reviewLimit"), o.getInt("size"),
            )
            val expectCards = o.getJSONObject("expect").getJSONArray("cards")
            assertEquals("${o.getString("id")} 卡片序列", expectCards.length(), cards.size)
            for (j in 0 until expectCards.length()) {
                assertEquals("${o.getString("id")} 第 $j 张", expectCards.getString(j), cards[j].cardId)
            }
            val snap = SessionBuilder.snapshot(units, states, now)
            val e = o.getJSONObject("expect").getJSONObject("snapshot")
            assertEquals("${o.getString("id")} due", e.getInt("due"), snap.due)
            assertEquals("${o.getString("id")} learned", e.getInt("learned"), snap.learned)
            assertEquals("${o.getString("id")} mastered", e.getInt("mastered"), snap.mastered)
            assertEquals("${o.getString("id")} newAvailable", e.getInt("newAvailable"), snap.newAvailable)
            assertEquals("${o.getString("id")} total", e.getInt("total"), snap.total)
        }
    }

    @Test
    fun content_pack_cases_match_expected_code() {
        val cases = packs.getJSONArray("cases")
        assertEquals(30, cases.length())
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val name = c.getString("name")
            val expect = c.getString("expect")
            val raw = c.getJSONObject("backup").toString()
            val actual = try {
                Backup.decode(raw)
                "OK"
            } catch (e: Backup.BackupException) {
                e.code
            }
            assertEquals(name, expect, actual)
        }
    }
}
