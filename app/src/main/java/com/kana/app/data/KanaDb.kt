package com.kana.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.kana.app.core.AppInfo
import com.kana.app.core.Backup
import com.kana.app.core.CardState
import com.kana.app.core.Skill
import com.kana.app.core.WrongDrill
import org.json.JSONObject
import java.time.LocalDate

/**
 * 本地库（对应架构 5.4 的 learning.db）。
 * 演示版用 SQLiteOpenHelper 直写；生产版换成 Room，表结构与迁移脚本保持不变。
 *
 * 表：
 * - card_state  卡片物化状态（由事件推导）
 * - events      事件出站队列（离线追加，联网后 push）
 * - review_log  作答流水（统计与连续天数，按自然日）
 * - settings    用户偏好
 */
class KanaDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "kana.db"
        const val DB_VERSION = 1
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE card_state(
                card_id TEXT PRIMARY KEY,
                d REAL NOT NULL,
                s REAL NOT NULL,
                due_at INTEGER NOT NULL,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                last_rating INTEGER NOT NULL DEFAULT 0,
                last_reviewed_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_due ON card_state(due_at)")
        db.execSQL(
            """
            CREATE TABLE events(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                type TEXT NOT NULL,
                card_id TEXT,
                payload TEXT,
                synced INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE review_log(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                ts INTEGER NOT NULL,
                day TEXT NOT NULL,
                card_id TEXT NOT NULL,
                skill TEXT NOT NULL,
                correct INTEGER NOT NULL,
                rating INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_day ON review_log(day)")
        db.execSQL("CREATE TABLE settings(key TEXT PRIMARY KEY, value TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // 演示版无破坏性迁移（P8：正式版必须提供向前迁移 + 回滚说明）
    }
}

class Repo(private val db: KanaDb) {

    fun states(): Map<String, CardState> {
        val out = HashMap<String, CardState>()
        db.readableDatabase.rawQuery("SELECT * FROM card_state", null).use { c ->
            while (c.moveToNext()) {
                val cardId = c.getString(0)
                out[cardId] = CardState(
                    cardId = cardId,
                    d = c.getDouble(1),
                    s = c.getDouble(2),
                    dueAt = c.getLong(3),
                    reps = c.getInt(4),
                    lapses = c.getInt(5),
                    lastRating = c.getInt(6),
                    lastReviewedAt = c.getLong(7),
                )
            }
        }
        return out
    }

    fun upsert(state: CardState) {
        val v = ContentValues().apply {
            put("card_id", state.cardId)
            put("d", state.d)
            put("s", state.s)
            put("due_at", state.dueAt)
            put("reps", state.reps)
            put("lapses", state.lapses)
            put("last_rating", state.lastRating)
            put("last_reviewed_at", state.lastReviewedAt)
        }
        db.writableDatabase.insertWithOnConflict("card_state", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun logReview(cardId: String, skill: String, correct: Boolean, rating: Int, at: Long = System.currentTimeMillis()) {
        val day = LocalDate.now().toString()
        val v = ContentValues().apply {
            put("ts", at)
            put("day", day)
            put("card_id", cardId)
            put("skill", skill)
            put("correct", if (correct) 1 else 0)
            put("rating", rating)
        }
        db.writableDatabase.insert("review_log", null, v)
    }

    /** 事件出站（对应架构 5.5 的 event_outbox） */
    fun appendEvent(type: String, cardId: String?, payload: JSONObject?, at: Long = System.currentTimeMillis()) {
        val v = ContentValues().apply {
            put("ts", at)
            put("type", type)
            put("card_id", cardId)
            put("payload", payload?.toString())
            put("synced", 0)
        }
        db.writableDatabase.insert("events", null, v)
    }

    fun pendingEvents(): Int =
        db.readableDatabase.rawQuery("SELECT COUNT(*) FROM events WHERE synced=0", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    fun totalEvents(): Int =
        db.readableDatabase.rawQuery("SELECT COUNT(*) FROM events", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    /**
     * 演示版同步桩：正式版调用 POST /v1/sync/push 并按 server_seq 拉取。
     * 这里只把出站事件标记为已同步，用于向用户展示「本地事件 → 待同步」的真实计数。
     */
    fun simulateSync(): Int {
        val n = pendingEvents()
        db.writableDatabase.execSQL("UPDATE events SET synced=1 WHERE synced=0")
        return n
    }

    fun todayStats(): Pair<Int, Int> {
        val day = LocalDate.now().toString()
        var total = 0
        var correct = 0
        db.readableDatabase.rawQuery("SELECT correct FROM review_log WHERE day=?", arrayOf(day)).use { c ->
            while (c.moveToNext()) {
                total++
                if (c.getInt(0) == 1) correct++
            }
        }
        return total to correct
    }

    fun streakDays(): Int {
        var n = 0
        var day = LocalDate.now()
        while (true) {
            var has = false
            db.readableDatabase.rawQuery("SELECT COUNT(*) FROM review_log WHERE day=?", arrayOf(day.toString())).use { c ->
                if (c.moveToFirst()) has = c.getInt(0) > 0
            }
            if (!has) break
            n++
            day = day.minusDays(1)
        }
        return n
    }

    fun last7Days(): List<Pair<String, Int>> {
        val out = ArrayList<Pair<String, Int>>(7)
        for (i in 6 downTo 0) {
            val d = LocalDate.now().minusDays(i.toLong())
            var n = 0
            db.readableDatabase.rawQuery("SELECT COUNT(*) FROM review_log WHERE day=?", arrayOf(d.toString())).use { c ->
                if (c.moveToFirst()) n = c.getInt(0)
            }
            out += (d.dayOfMonth.toString()) to n
        }
        return out
    }

    /**
     * 近 n 次作答正确率，仅用于自适应调节（SessionPlanner）。
     * 样本 <8 时返回 0.85 的保守先验——**这是内部规划参数，禁止直接显示到界面**，
     * 界面今日正确率请走 [com.kana.app.ui.todayAccuracyPercent]。
     */
    fun recentAccuracy(n: Int = 20): Double {
        var correct = 0
        var total = 0
        db.readableDatabase.rawQuery("SELECT correct FROM review_log ORDER BY id DESC LIMIT $n", null).use { c ->
            while (c.moveToNext()) {
                total++
                if (c.getInt(0) == 1) correct++
            }
        }
        return if (total < 8) 0.85 else correct.toDouble() / total
    }

    fun getSetting(key: String, def: String): String {
        db.readableDatabase.rawQuery("SELECT value FROM settings WHERE key=?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) return c.getString(0)
        }
        return def
    }

    fun setSetting(key: String, value: String) {
        val v = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        db.writableDatabase.insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun masterCount(now: Long): Int {
        var n = 0
        db.readableDatabase.rawQuery("SELECT s, due_at FROM card_state", null).use { c ->
            while (c.moveToNext()) {
                val s = c.getDouble(0)
                val due = c.getLong(1)
                if (s >= 21.0 && due - now > 10L * 60L * 1000L) n++
            }
        }
        return n
    }

    fun resetAll() {
        db.writableDatabase.apply {
            execSQL("DELETE FROM card_state")
            execSQL("DELETE FROM events")
            execSQL("DELETE FROM review_log")
        }
    }

    // ------------------------------------------------------------------ v3.2.0 进度备份

    /** 导出用的复习流水（按时间、写入顺序排序，保证同机重复导出结果稳定） */
    fun exportReviews(): List<Backup.Review> {
        val out = ArrayList<Backup.Review>()
        db.readableDatabase.rawQuery(
            "SELECT ts, day, card_id, skill, correct, rating FROM review_log ORDER BY ts ASC, id ASC",
            null,
        ).use { c ->
            while (c.moveToNext()) {
                out += Backup.Review(
                    ts = c.getLong(0),
                    day = c.getString(1),
                    cardId = c.getString(2),
                    skill = c.getString(3),
                    correct = c.getInt(4) == 1,
                    rating = c.getInt(5),
                )
            }
        }
        return out
    }

    /** v3.5.0 错题复现：取 ts ≥ [since] 的作答流水（只读 ts/card_id/skill/correct，按时间升序；未知技能行跳过） */
    fun reviewsSince(since: Long): List<WrongDrill.Log> {
        val out = ArrayList<WrongDrill.Log>()
        db.readableDatabase.rawQuery(
            "SELECT ts, card_id, skill, correct FROM review_log WHERE ts >= ? ORDER BY ts ASC, id ASC",
            arrayOf(since.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val skill = runCatching { Skill.valueOf(c.getString(2)) }.getOrNull() ?: continue
                out += WrongDrill.Log(c.getString(1), skill, c.getLong(0), c.getInt(3) == 1)
            }
        }
        return out
    }

    /** 只导出白名单里的设置（永远不包含 consent_v1、mig_* 等内部标记） */
    fun exportSettings(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        db.readableDatabase.rawQuery("SELECT key, value FROM settings ORDER BY key ASC", null).use { c ->
            while (c.moveToNext()) {
                val k = c.getString(0)
                if (k in Backup.EXPORTABLE_SETTINGS) out[k] = c.getString(1)
            }
        }
        return out
    }

    fun exportBackup(now: Long = System.currentTimeMillis(), appVersion: String = AppInfo.VERSION): Backup.Snapshot =
        Backup.Snapshot(
            exportedAt = now,
            appVersion = appVersion,
            cards = states().values.sortedBy { it.cardId },
            reviews = exportReviews(),
            settings = exportSettings(),
        )

    /** 一次导入的结果摘要（用于给家长看的结果文案与测试断言） */
    data class ImportSummary(
        val replace: Boolean,
        val cardsAdded: Int,
        val cardsUpdated: Int,
        val cardsKept: Int,
        val reviewsAdded: Int,
        val settingsApplied: Int,
        val totalCards: Int,
        val totalReviews: Int,
    ) {
        fun message(): String = if (replace) {
            "已覆盖导入：$totalCards 张卡片 · $totalReviews 条复习记录 · $settingsApplied 项设置"
        } else {
            "已合并导入：新增 $cardsAdded 张卡片、更新 $cardsUpdated 张、保留本机较新 $cardsKept 张；" +
                "新增 $reviewsAdded 条复习记录（设置保持本机不变）"
        }
    }

    /**
     * 覆盖导入：先清空 `card_state`、`review_log` 与白名单设置，再整套写入备份内容。
     * **不动** `events`（审计流水）、`consent_v1`（监护人同意）与 `mig_*`（内部迁移标记）——
     * 恢复学习进度 ≠ 替用户重新同意隐私政策。
     */
    fun importReplace(snapshot: Backup.Snapshot): ImportSummary {
        val w = db.writableDatabase
        w.beginTransaction()
        try {
            w.delete("card_state", null, null)
            w.delete("review_log", null, null)
            snapshot.cards.forEach { backupUpsertCard(w, it) }
            snapshot.reviews.forEach { backupInsertReview(w, it) }
            val keys = snapshot.settings.keys.toList()
            if (keys.isNotEmpty()) {
                w.delete("settings", "key IN (" + keys.joinToString(",") { "?" } + ")", keys.toTypedArray())
                snapshot.settings.forEach { (k, v) -> backupPutSetting(w, k, v) }
            }
            backupAudit(w, "replace", snapshot.cards.size, snapshot.reviews.size)
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        return ImportSummary(
            replace = true,
            cardsAdded = snapshot.cards.size,
            cardsUpdated = 0,
            cardsKept = 0,
            reviewsAdded = snapshot.reviews.size,
            settingsApplied = snapshot.settings.size,
            totalCards = snapshot.cards.size,
            totalReviews = snapshot.reviews.size,
        )
    }

    /**
     * 合并导入（同一账号多设备/旧备份合并）：
     * - 卡片：本机没有 → 新增；本机已有 → 取 `lastReviewedAt` 更新的一份（相同则取 `reps` 更多的一份），
     *   另一份计入「保留本机较新」；永不删除本机卡片；
     * - 复习记录：按 (ts, cardId, skill, correct, rating) 去重后追加，幂等（重复导入同一份不会翻倍）；
     * - 设置：**不改**（合并只补进度，不覆盖家长当前的偏好）。
     */
    fun importMerge(snapshot: Backup.Snapshot): ImportSummary {
        val w = db.writableDatabase
        var added = 0
        var updated = 0
        var kept = 0
        var reviewsAdded = 0
        w.beginTransaction()
        try {
            val existing = states()
            for (c in snapshot.cards) {
                val old = existing[c.cardId]
                if (old == null) {
                    backupUpsertCard(w, c)
                    added++
                } else if (c.lastReviewedAt > old.lastReviewedAt ||
                    (c.lastReviewedAt == old.lastReviewedAt && c.reps > old.reps)
                ) {
                    backupUpsertCard(w, c)
                    updated++
                } else {
                    kept++
                }
            }
            val seen = HashSet<String>()
            db.readableDatabase.rawQuery(
                "SELECT ts, card_id, skill, correct, rating FROM review_log",
                null,
            ).use { c ->
                while (c.moveToNext()) {
                    seen += backupReviewKey(c.getLong(0), c.getString(1), c.getString(2), c.getInt(3) == 1, c.getInt(4))
                }
            }
            for (r in snapshot.reviews) {
                val k = backupReviewKey(r.ts, r.cardId, r.skill, r.correct, r.rating)
                if (seen.add(k)) {
                    backupInsertReview(w, r)
                    reviewsAdded++
                }
            }
            backupAudit(w, "merge", added + updated, reviewsAdded)
            w.setTransactionSuccessful()
        } finally {
            w.endTransaction()
        }
        return ImportSummary(
            replace = false,
            cardsAdded = added,
            cardsUpdated = updated,
            cardsKept = kept,
            reviewsAdded = reviewsAdded,
            settingsApplied = 0,
            totalCards = snapshot.cards.size,
            totalReviews = snapshot.reviews.size,
        )
    }

    private fun backupUpsertCard(w: SQLiteDatabase, state: CardState) {
        val v = ContentValues().apply {
            put("card_id", state.cardId)
            put("d", state.d)
            put("s", state.s)
            put("due_at", state.dueAt)
            put("reps", state.reps)
            put("lapses", state.lapses)
            put("last_rating", state.lastRating)
            put("last_reviewed_at", state.lastReviewedAt)
        }
        w.insertWithOnConflict("card_state", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun backupInsertReview(w: SQLiteDatabase, r: Backup.Review) {
        val v = ContentValues().apply {
            put("ts", r.ts)
            put("day", r.day)
            put("card_id", r.cardId)
            put("skill", r.skill)
            put("correct", if (r.correct) 1 else 0)
            put("rating", r.rating)
        }
        w.insert("review_log", null, v)
    }

    private fun backupPutSetting(w: SQLiteDatabase, key: String, value: String) {
        val v = ContentValues().apply {
            put("key", key)
            put("value", value)
        }
        w.insertWithOnConflict("settings", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun backupReviewKey(ts: Long, cardId: String, skill: String, correct: Boolean, rating: Int): String =
        "$ts|$cardId|$skill|${if (correct) 1 else 0}|$rating"

    /** 记一条导入审计事件（出站队列），便于家长报告/调试时看到「何时从哪导入过」 */
    private fun backupAudit(w: SQLiteDatabase, mode: String, cards: Int, reviews: Int) {
        val payload = JSONObject()
            .put("mode", mode)
            .put("cards", cards)
            .put("reviews", reviews)
        val v = ContentValues().apply {
            put("ts", System.currentTimeMillis())
            put("type", "BACKUP_IMPORT")
            putNull("card_id")
            put("payload", payload.toString())
            put("synced", 0)
        }
        w.insert("events", null, v)
    }
}
