package com.kana.app.core

import java.security.MessageDigest
import java.time.LocalDate
import java.time.format.DateTimeParseException
import org.json.JSONArray
import org.json.JSONObject

/**
 * 学习进度备份（v3.2.0）：导出 / 导入用**自描述 JSON**，纯 Kotlin + org.json，无 IO、无 Android 依赖。
 *
 * 文件结构（schema 2；schema 1 旧备份继续兼容）：
 * ```json
 * {
 *   "app": "kana-app",
 *   "schema": 2,
 *   "appVersion": "4.4.0-oss",
 *   "exportedAt": 1790000000000,
 *   "checksum": "sha256:…",
 *   "data": {
 *     "cards":   [ { "cardId": "h3042:RECOG", "d": 3.0, "s": 12.0, "dueAt": …, "reps": 4,
 *                    "lapses": 0, "lastRating": 3, "lastReviewedAt": … } ],
 *     "reviews": [ { "ts": …, "day": "2026-12-25", "cardId": "h3042:RECOG",
 *                    "skill": "RECOG", "correct": true, "rating": 3 } ],
 *     "settings": [ ["bgm", "1"], ["new_limit", "6"] ],
 *     "packs":  [ { "packId": "alpha-pack", "name": "…", "version": "1.0", "license": "…",
 *                    "entries": [ { "id": "…", "type": "word", "write": "…", "kana": "…",
 *                                   "romaji": "…", "cn": "…", "en": "…" } ] } ]
 *   }
 * }
 * ```
 *
 * 为什么这样设计：
 * - **schema 版本**：导入时先读 `schema`。比当前版本新 → 明确拒绝并提示先升级 App，不猜字段；
 *   缺失或非法 → 直接判定不是本应用的备份。
 * - **校验和**：`checksum` 是对「语义规范化文本」的 SHA-256（不是对 JSON 文本本身），
 *   所以文件被格式化/换行/改键序都不影响，但任何字段被改动都会校验失败。
 * - **白名单设置**：只允许 [EXPORTABLE_SETTINGS] 里的键，且每个值都要落在合法取值集合内。
 *   备份**永远不会**包含 `consent_v1`（监护人同意）与 `mig_*` 这类内部标记——换机恢复进度不等于重新同意隐私政策。
 * - **上限**：卡片 4000 张、复习记录 20 万条、单文件 8MB，防止被畸形文件撑爆内存。
 */
object Backup {

    const val APP_ID = "kana-app"
    const val SCHEMA = 2
    const val MIME = "application/json"
    const val MAX_BYTES = 8 * 1024 * 1024
    const val MAX_CARDS = 4_000
    const val MAX_REVIEWS = 200_000
    const val MAX_SETTING_VALUE = 2048
    const val MAX_PACKS = 20

    /** 可以随进度一起导出/恢复的家长设置白名单（不含 consent_v1 等内部标记） */
    val EXPORTABLE_SETTINGS: List<String> = listOf(
        "new_limit",
        "review_limit",
        "speak",
        "bgm",
        "sfx",
        "theater_autoplay",
        "theater_speed",
        "theater_done",
        "reduce_motion",
        "voice",
        "slow",
        "language",
    )

    private val ALLOWED_SETTING_VALUES: Map<String, Set<String>> = mapOf(
        "new_limit" to setOf("3", "4", "6"),
        "review_limit" to setOf("20", "30", "60"),
        "speak" to setOf("true", "false"),
        "bgm" to setOf("0", "1"),
        "sfx" to setOf("0", "1"),
        "theater_autoplay" to setOf("0", "1"),
        "theater_speed" to setOf("0", "1", "2"),
        "reduce_motion" to setOf("0", "1"),
        "voice" to setOf("standard", "cute", "bochan"),
        "slow" to setOf("0", "1"),
        "language" to setOf("system", "zh", "en", "zh-TW", "ja"),
        // theater_done 是逗号分隔的剧集 id（如 "e01,e02"），单独校验
        "theater_done" to emptySet(),
    )

    private val EPISODE_ID = Regex("^e\\d{2}$")
    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val SKILLS = Skill.entries.map { it.name }.toSet()

    data class Review(
        val ts: Long,
        val day: String,
        val cardId: String,
        val skill: String,
        val correct: Boolean,
        val rating: Int,
    )

    data class Snapshot(
        val exportedAt: Long,
        val appVersion: String,
        val cards: List<CardState>,
        val reviews: List<Review>,
        val settings: Map<String, String>,
        val packs: List<ContentPack.Pack> = emptyList(),
        val schema: Int = SCHEMA,
    ) {
        val isEmpty: Boolean get() = cards.isEmpty() && reviews.isEmpty() && packs.isEmpty()
    }

    /**
     * 导入失败原因（不暴露堆栈）。
     * @property code 稳定错误码：界面按它取本地化文案（见 ui/L10n.kt 的 `backupErrorText`）
     * @property args 占位参数，顺序与该错误码对应字符串资源的占位符一致
     * @property message 简体中文原文（仅供日志 / 单测 / 未知码兜底；界面展示一律走 [code]）
     */
    class BackupException(
        val code: String,
        val args: List<Any> = emptyList(),
        message: String,
    ) : Exception(message)

    // ------------------------------------------------------------------ 编码

    /**
     * 把快照编码成本应用的备份 JSON 文本。
     * 编码前会**静默丢弃**不合法/不可导出的条目（编码必须永远能成功，导出不能因为一条脏数据失败）；
     * 解码端则严格校验，任何一条非法即整份拒绝。
     */
    fun encode(snapshot: Snapshot): String {
        val cards = snapshot.cards.filterIndexed { _, c -> cardError(c) == null }.sortedBy { it.cardId }
        val reviews = snapshot.reviews.filter { reviewError(it) == null }
            .sortedWith(compareBy({ it.ts }, { it.cardId }, { it.skill }, { it.rating }))
        val settings = snapshot.settings.filter { (k, v) -> settingError(k, v) == null }.toSortedMap()
        val packs = snapshot.packs.mapNotNull { BackupPacks.encodePack(it) }.sortedBy { it.packId }
        val clean = Snapshot(
            exportedAt = snapshot.exportedAt,
            appVersion = snapshot.appVersion,
            cards = cards,
            reviews = reviews,
            settings = settings,
            packs = packs,
            schema = snapshot.schema,
        )

        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("schema", clean.schema)
        root.put("appVersion", clean.appVersion)
        root.put("exportedAt", clean.exportedAt)
        root.put("checksum", checksumOf(clean))

        val data = JSONObject()
        val cardsArr = JSONArray()
        clean.cards.forEach { c ->
            cardsArr.put(
                JSONObject().apply {
                    put("cardId", c.cardId)
                    put("d", c.d)
                    put("s", c.s)
                    put("dueAt", c.dueAt)
                    put("reps", c.reps)
                    put("lapses", c.lapses)
                    put("lastRating", c.lastRating)
                    put("lastReviewedAt", c.lastReviewedAt)
                },
            )
        }
        data.put("cards", cardsArr)

        val reviewsArr = JSONArray()
        clean.reviews.forEach { r ->
            reviewsArr.put(
                JSONObject().apply {
                    put("ts", r.ts)
                    put("day", r.day)
                    put("cardId", r.cardId)
                    put("skill", r.skill)
                    put("correct", r.correct)
                    put("rating", r.rating)
                },
            )
        }
        data.put("reviews", reviewsArr)

        val settingsArr = JSONArray()
        clean.settings.forEach { (k, v) -> settingsArr.put(JSONArray().put(k).put(v)) }
        data.put("settings", settingsArr)

        if (clean.schema >= 2) {
            val packsArr = JSONArray()
            clean.packs.forEach { p ->
                val entriesArr = JSONArray()
                p.entries.sortedBy { it.id }.forEach { e ->
                    entriesArr.put(
                        JSONObject().apply {
                            put("id", e.id)
                            put("type", e.type.key)
                            put("write", e.write)
                            put("kana", e.kana)
                            put("romaji", e.romaji)
                            put("cn", e.cn)
                            put("en", e.en)
                        },
                    )
                }
                packsArr.put(
                    JSONObject().apply {
                        put("packId", p.packId)
                        put("name", p.name)
                        put("version", p.version)
                        put("license", p.license)
                        put("entries", entriesArr)
                    },
                )
            }
            data.put("packs", packsArr)
        }

        root.put("data", data)
        return root.toString(2)
    }

    // ------------------------------------------------------------------ 解码

    /** 校验细节（内部用）：错误码 + 额外占位参数（拼在序号 / 设置键之后）+ 拼中文 message 用的后缀。 */
    private class Detail(val code: String, val args: List<Any>, val zh: String)

    /**
     * 严格解析并校验备份文本；任何一步不通过都抛 [BackupException]。
     * 每一步都带稳定错误码（`code`）：界面展示用 `backupErrorText(res, code, args)`，
     * 这样英文界面不会漏出中文原文。
     */
    fun decode(raw: String): Snapshot {
        if (raw.isBlank()) throw BackupException("backup_err_empty", message = "备份文件是空的")
        if (raw.length > MAX_BYTES) {
            val mb = MAX_BYTES / 1024 / 1024
            throw BackupException("backup_err_too_big", listOf(mb), "备份文件过大（超过 $mb MB）")
        }
        val root = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw BackupException("backup_err_not_json", message = "这不是有效的 JSON 备份文件")
        }
        if (root.optString("app", "") != APP_ID) {
            throw BackupException("backup_err_not_kana", message = "这不是「小新假名大冒险」的进度备份文件")
        }
        val schema = if (root.has("schema")) root.optInt("schema", -1) else -1
        if (schema < 1) throw BackupException("backup_err_no_schema", message = "备份文件缺少版本号（schema），无法识别")
        if (schema > SCHEMA) {
            throw BackupException(
                "backup_err_newer_schema",
                listOf(schema, SCHEMA),
                "备份来自更新版本的应用（schema $schema，本机只支持到 $SCHEMA），请先升级 App 再导入",
            )
        }
        val data = root.optJSONObject("data") ?: throw BackupException("backup_err_no_data", message = "备份文件缺少 data 段")
        val exportedAt = root.optLong("exportedAt", 0L)
        val appVersion = root.optString("appVersion", "unknown").take(40)

        val cardsArr = data.optJSONArray("cards") ?: JSONArray()
        if (cardsArr.length() > MAX_CARDS) {
            throw BackupException(
                "backup_err_too_many_cards",
                listOf(cardsArr.length(), MAX_CARDS),
                "备份中的卡片数量超出上限（${cardsArr.length()} > $MAX_CARDS）",
            )
        }
        val cards = ArrayList<CardState>(cardsArr.length())
        val cardIds = HashSet<String>(cardsArr.length() * 2)
        for (i in 0 until cardsArr.length()) {
            val o = cardsArr.optJSONObject(i) ?: throw BackupException(
                "backup_err_card_not_object",
                listOf(i + 1),
                "备份文件不合法：第 ${i + 1} 张卡片不是对象",
            )
            val c = CardState(
                cardId = o.optString("cardId", ""),
                d = o.optDouble("d", Double.NaN),
                s = o.optDouble("s", Double.NaN),
                dueAt = o.optLong("dueAt", -1L),
                reps = o.optInt("reps", -1),
                lapses = o.optInt("lapses", -1),
                lastRating = o.optInt("lastRating", -1),
                lastReviewedAt = o.optLong("lastReviewedAt", -1L),
            )
            cardError(c)?.let { d ->
                throw BackupException(d.code, listOf(i + 1) + d.args, "备份文件不合法：第 ${i + 1} 张卡片${d.zh}")
            }
            if (!cardIds.add(c.cardId)) {
                throw BackupException("backup_err_card_dup", listOf(c.cardId), "备份文件不合法：卡片 ${c.cardId} 重复出现")
            }
            cards += c
        }

        val reviewsArr = data.optJSONArray("reviews") ?: JSONArray()
        if (reviewsArr.length() > MAX_REVIEWS) {
            throw BackupException(
                "backup_err_too_many_reviews",
                listOf(reviewsArr.length(), MAX_REVIEWS),
                "备份中的复习记录超出上限（${reviewsArr.length()} > $MAX_REVIEWS）",
            )
        }
        val reviews = ArrayList<Review>(reviewsArr.length())
        for (i in 0 until reviewsArr.length()) {
            val o = reviewsArr.optJSONObject(i) ?: throw BackupException(
                "backup_err_review_not_object",
                listOf(i + 1),
                "备份文件不合法：第 ${i + 1} 条复习记录不是对象",
            )
            val r = Review(
                ts = o.optLong("ts", -1L),
                day = o.optString("day", ""),
                cardId = o.optString("cardId", ""),
                skill = o.optString("skill", ""),
                correct = o.optBoolean("correct", false),
                rating = o.optInt("rating", -1),
            )
            reviewError(r)?.let { d ->
                throw BackupException(d.code, listOf(i + 1) + d.args, "备份文件不合法：第 ${i + 1} 条复习记录${d.zh}")
            }
            reviews += r
        }

        val settings = LinkedHashMap<String, String>()
        val settingsArr = data.optJSONArray("settings") ?: JSONArray()
        for (i in 0 until settingsArr.length()) {
            val pair = settingsArr.optJSONArray(i) ?: throw BackupException(
                "backup_err_setting_not_pair",
                listOf(i + 1),
                "备份文件不合法：第 ${i + 1} 个设置项不是 [键, 值] 数组",
            )
            if (pair.length() != 2) throw BackupException(
                "backup_err_setting_not_pair",
                listOf(i + 1),
                "备份文件不合法：第 ${i + 1} 个设置项不是 [键, 值] 数组",
            )
            val k = pair.optString(0, "")
            val v = pair.optString(1, "")
            if (k !in EXPORTABLE_SETTINGS) {
                throw BackupException("backup_err_setting_unsupported", listOf(k), "备份文件包含不支持的设置项「$k」")
            }
            settingError(k, v)?.let { d ->
                throw BackupException(d.code, listOf(k) + d.args, "备份文件不合法：设置项「$k」${d.zh}")
            }
            settings[k] = v
        }

        val packs = if (schema >= 2) BackupPacks.decodePacks(data) else emptyList()

        val snapshot = Snapshot(
            exportedAt = exportedAt,
            appVersion = appVersion,
            cards = cards,
            reviews = reviews,
            settings = settings,
            packs = packs,
            schema = schema,
        )
        val stored = root.optString("checksum", "")
        if (stored.isBlank()) throw BackupException("backup_err_no_checksum", message = "备份文件缺少校验值（checksum），无法确认完整性")
        if (stored != checksumOf(snapshot)) {
            throw BackupException("backup_err_checksum", message = "备份文件校验失败：内容被修改或已损坏，请重新导出后再试")
        }
        return snapshot
    }

    // ------------------------------------------------------------------ 校验

    private fun cardError(c: CardState): Detail? = when {
        c.cardId.isBlank() || c.cardId.length > 80 -> Detail("backup_err_card_id_missing", emptyList(), "缺少合法的 cardId")
        c.cardId.contains('\n') || c.cardId.contains('|') -> Detail("backup_err_card_id_chars", emptyList(), "的 cardId 含非法字符")
        c.cardId.substringAfterLast(':', "") !in SKILLS -> Detail("backup_err_card_id_skill", emptyList(), "的 cardId 缺少合法技能后缀（RECOG/WRITE/AUDIO）")
        c.d.isNaN() || c.d.isInfinite() || c.d < 0.1 || c.d > 3650.0 -> Detail("backup_err_card_d", emptyList(), "的难度 d 超出范围（0.1~3650）")
        c.s.isNaN() || c.s.isInfinite() || c.s < 0.0 || c.s > 10_000.0 -> Detail("backup_err_card_s", emptyList(), "的稳定度 s 超出范围（0~10000）")
        c.dueAt < 0L || c.dueAt > MAX_TIME -> Detail("backup_err_card_due", emptyList(), "的到期时间 dueAt 超出范围")
        c.reps < 0 || c.reps > 1_000_000 -> Detail("backup_err_card_reps", emptyList(), "的复习次数 reps 超出范围")
        c.lapses < 0 || c.lapses > 1_000_000 -> Detail("backup_err_card_lapses", emptyList(), "的遗忘次数 lapses 超出范围")
        c.lastRating !in 0..4 -> Detail("backup_err_card_last_rating", emptyList(), "的评分 lastRating 超出范围（0~4）")
        c.lastReviewedAt < 0L || c.lastReviewedAt > MAX_TIME -> Detail("backup_err_card_last_reviewed", emptyList(), "的上次复习时间 lastReviewedAt 超出范围")
        else -> null
    }

    private fun reviewError(r: Review): Detail? = when {
        r.ts <= 0L || r.ts > MAX_TIME -> Detail("backup_err_review_ts", emptyList(), "的时间戳 ts 超出范围")
        !DAY.matches(r.day) -> Detail("backup_err_review_day_fmt", emptyList(), "的日期 day 格式不是 YYYY-MM-DD")
        else -> {
            val parsed = try {
                LocalDate.parse(r.day)
            } catch (e: DateTimeParseException) {
                null
            }
            when {
                parsed == null -> Detail("backup_err_review_day_real", emptyList(), "的日期 day 不是真实日期")
                r.cardId.isBlank() || r.cardId.length > 80 || r.cardId.contains('\n') -> Detail("backup_err_review_card_id", emptyList(), "缺少合法的 cardId")
                r.skill !in SKILLS -> Detail("backup_err_review_skill", emptyList(), "的技能 skill 不是 RECOG/WRITE/AUDIO")
                r.rating !in 1..4 -> Detail("backup_err_review_rating", emptyList(), "的评分 rating 超出范围（1~4）")
                else -> null
            }
        }
    }

    private fun settingError(key: String, value: String): Detail? {
        if (key !in EXPORTABLE_SETTINGS) return Detail("backup_err_setting_not_allowed", emptyList(), "不在允许导出的设置名单内")
        if (value.length > MAX_SETTING_VALUE) return Detail("backup_err_setting_too_long", emptyList(), "的值过长")
        if (value.any { it == '\n' || it == '\r' || it == '\u0000' }) return Detail("backup_err_setting_ctrl", emptyList(), "的值含非法控制字符")
        if (key == "theater_done") {
            if (value.isEmpty()) return null
            val ids = value.split(",")
            val known = Anime2.episodes.map { it.id }.toSet()
            if (ids.any { !EPISODE_ID.matches(it) || it !in known }) return Detail("backup_err_setting_theater_list", emptyList(), "的值不是合法的剧集列表")
            if (ids.size != ids.toSet().size) return Detail("backup_err_setting_theater_dup", emptyList(), "的值有重复剧集")
            return null
        }
        val allowed = ALLOWED_SETTING_VALUES[key] ?: return Detail("backup_err_setting_not_allowed", emptyList(), "不在允许导出的设置名单内")
        if (value !in allowed) {
            val listText = allowed.sorted().joinToString("/")
            return Detail("backup_err_setting_value", listOf(value, listText), "的值「$value」不在允许取值内（$listText）")
        }
        return null
    }

    private const val MAX_TIME = 10_000_000_000_000L // 约公元 2286 年；防止异常时间戳破坏调度

    // ------------------------------------------------------------------ 校验和

    /** 语义规范化文本：只依赖字段值，与 JSON 空白/键序无关 */
    internal fun canonical(s: Snapshot): String = buildString(256) {
        append("schema=").append(s.schema).append('\n')
        append("app=").append(APP_ID).append('\n')
        s.cards.forEach { c ->
            append("card|").append(c.cardId).append('|').append(c.d).append('|').append(c.s).append('|')
                .append(c.dueAt).append('|').append(c.reps).append('|').append(c.lapses).append('|')
                .append(c.lastRating).append('|').append(c.lastReviewedAt).append('\n')
        }
        s.reviews.forEach { r ->
            append("review|").append(r.ts).append('|').append(r.day).append('|').append(r.cardId).append('|')
                .append(r.skill).append('|').append(if (r.correct) 1 else 0).append('|').append(r.rating).append('\n')
        }
        s.settings.toSortedMap().forEach { (k, v) -> append("set|").append(k).append('=').append(v).append('\n') }
        if (s.schema >= 2) {
            s.packs.sortedBy { it.packId }.forEach { p ->
                append("pack|").append(p.packId).append('|').append(p.name).append('|')
                    .append(p.version).append('|').append(p.license).append('\n')
                p.entries.sortedBy { it.id }.forEach { e ->
                    append("packentry|").append(p.packId).append('|').append(e.id).append('|')
                        .append(e.type.key).append('|').append(e.write).append('|').append(e.kana)
                        .append('|').append(e.romaji).append('|').append(e.cn).append('|')
                        .append(e.en).append('\n')
                }
            }
        }
    }

    private fun checksumOf(s: Snapshot): String = "sha256:" + sha256(canonical(s))

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}