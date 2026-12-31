package com.kana.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kana.app.R
import com.kana.app.core.Backup
import com.kana.app.core.ConfusableGroup
import com.kana.app.core.ContentPack
import com.kana.app.core.GameKind
import com.kana.app.core.LearnPolicy
import com.kana.app.core.SessionPlanner
import com.kana.app.core.Skill
import com.kana.app.core.StrokeEvaluator
import com.kana.app.core.VocabWord
import java.util.Locale

/**
 * v3.3.0 国际化一期：界面语言。
 *
 * - [SYSTEM]：跟随系统 —— 直接读系统资源（`values/` 简体中文为默认，`values-en/` 覆盖英文设备）；
 * - [ZH] / [EN]：用户在「家长设置 → 语言」里手动指定后，用 [ProvideAppLanguage] 覆盖
 *   `LocalContext` 与 `LocalConfiguration`，`stringResource()` 立即解析到对应语言的 `Resources`，
 *   不需要重建 Activity，也不改动系统语言。
 *
 * 落库键：`language`（`system` / `zh` / `en`），由 `Repo.getSetting/setSetting` 读写（见 AppRoot）。
 */
enum class AppLanguage(val key: String) {
    SYSTEM("system"),
    ZH("zh"),
    EN("en"),
    ZH_TW("zh-TW"),
    JA("ja"),
    ;

    companion object {
        fun fromKey(raw: String?): AppLanguage = entries.firstOrNull { it.key == raw } ?: SYSTEM
    }

    /** 手动指定语言对应的 Locale；[SYSTEM] 由系统资源透传，不在这里覆盖。 */
    fun locale(): Locale = when (this) {
        ZH -> Locale.SIMPLIFIED_CHINESE
        EN -> Locale.ENGLISH
        ZH_TW -> Locale.TRADITIONAL_CHINESE
        JA -> Locale.JAPAN
        SYSTEM -> Locale.getDefault()
    }
}

/**
 * 把 `language` 生效到整棵 Compose 树；`SYSTEM` 时不做任何覆盖，直接透传。
 *
 * 说明：Lint 的 AppBundleLocaleChanges 针对「App Bundle + Play Core 按需下发语言包」场景；
 * 本项目 100% 离线、以单个 APK 分发且所有语言资源已打进包内，不存在需要下载的语言包，此处为该检查的误报。
 */
@SuppressLint("AppBundleLocaleChanges")
@Composable
fun ProvideAppLanguage(language: AppLanguage, content: @Composable () -> Unit) {
    if (language == AppLanguage.SYSTEM) {
        content()
        return
    }
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val locale = language.locale()
    val config = remember(language, baseConfig) {
        Configuration(baseConfig).apply {
            setLocale(locale)
            setLayoutDirection(locale)
        }
    }
    val localizedContext = remember(language, baseContext, config) {
        baseContext.createConfigurationContext(config)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides config,
        content = content,
    )
}
/** 非 Composable 场景（Toast、SAF 回调）取当前语言下的资源，保证与界面同一套文案。 */
@SuppressLint("AppBundleLocaleChanges")
fun localizedResources(context: Context, language: AppLanguage): Resources {
    if (language == AppLanguage.SYSTEM) return context.resources
    val locale = language.locale()
    val config = Configuration(context.resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return context.createConfigurationContext(config).resources
}

/** v3.5.0 三通道名称：认读 / 听辨 / 书写（家长报告用） */
@Composable
fun channelName(skill: Skill): String = stringResource(
    when (skill) {
        Skill.RECOG -> R.string.channel_recog
        Skill.AUDIO -> R.string.channel_audio
        Skill.WRITE -> R.string.channel_write
    },
)

/** 环行名（あ行 → 「あ行」/「あ-row」），五十音图与学习报告共用。 */
@Composable
fun rowLabel(row: String): String = stringResource(R.string.row_label, row.removeSuffix("行"))

/**
 * 首页「今日任务」下方的说明行。判定顺序与 [SessionPlanner.plan] 的 `note` 完全一致，
 * 只是改成按当前界面语言取资源（原 `plan.note` 是中文硬编码，英文界面会漏出一行中文）。
 */
fun planNoteText(res: Resources, plan: SessionPlanner.Plan, masteredClear: Int): String {
    val gateOpen = masteredClear >= LearnPolicy.CLEAR_GATE
    return when {
        plan.cards.isEmpty() -> res.getString(R.string.plan_note_empty)
        !gateOpen && plan.mix.gatedUnits > 0 -> res.getQuantityString(R.plurals.plan_note_gate, masteredClear, masteredClear, LearnPolicy.CLEAR_GATE)
        plan.mix.fresh == 0 -> res.getString(R.string.plan_note_review)
        else -> res.getString(R.string.plan_note_mix, plan.mix.review, plan.mix.fresh)
    }
}

/** 首页「下一步里程碑」的本地化文案（与 LearningScience.nextMilestone 同一判定顺序；该纯函数保留给单测与旧调用）。 */
fun milestoneText(res: Resources, learned: Int, total: Int, masteredClear: Int): String = when {
    learned == 0 -> res.getString(R.string.milestone_first)
    masteredClear < LearnPolicy.CLEAR_GATE -> {
        val remain = LearnPolicy.CLEAR_GATE - masteredClear
        res.getQuantityString(R.plurals.milestone_clear, remain, remain)
    }
    learned < total / 2 -> res.getString(R.string.milestone_half)
    learned < total -> res.getString(R.string.milestone_rest)
    else -> res.getString(R.string.milestone_all)
}

/** 例词条来源标签的本地化（按 [com.kana.app.core.VocabHit.kind]）。 */
@Composable
fun vocabLabel(kind: String): String = stringResource(
    when (kind) {
        "direct" -> R.string.vocab_label_direct
        "sameSound" -> R.string.vocab_label_same
        "contains" -> R.string.vocab_label_contains
        else -> R.string.vocab_label_none
    }
)

/** 当前界面语言是否是中文（用于「内容层仍为简体中文」的提示只在非中文界面显示）。 */
@Composable
fun isChineseUi(): Boolean = LocalConfiguration.current.locales[0]?.language?.startsWith("zh") == true

/**
 * v4.1.0：解析当前生效的界面语言（含简中 / 繁中 / 英 / 日）。
 * 供内容层（小剧场例词、短语、拍释义）按四语取字段，不再把 zh-TW 误判为简体中文。
 */
@Composable
fun currentAppLanguage(): AppLanguage {
    val loc = LocalConfiguration.current.locales[0] ?: return AppLanguage.SYSTEM
    return when (loc.language) {
        "zh" -> if (loc.script.equals("Hant", ignoreCase = true)) AppLanguage.ZH_TW else AppLanguage.ZH
        "en" -> AppLanguage.EN
        "ja" -> AppLanguage.JA
        else -> AppLanguage.SYSTEM
    }
}

/**
 * v3.4.0：带应用语言覆盖的 Dialog。
 *
 * Compose 的 [Dialog] 内容运行在独立窗口的根组合里，`LocalContext` 取的是 Activity 默认 locale，
 * 外层 [ProvideAppLanguage] 提供的 `LocalContext` / `LocalConfiguration` 不会自动继承进去——
 * 结果就是「家长设置里选 English」后，弹窗里的 `stringResource(...)` 仍回落成系统语言（中文）。
 * 这里把外层已本地化的 LocalContext / LocalConfiguration 重新 provide 进 Dialog 内容，
 * 让弹窗文案与界面其余部分保持同一套语言。
 */
@Composable
fun LocalizedDialog(
    onDismissRequest: () -> Unit,
    properties: DialogProperties = DialogProperties(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    Dialog(onDismissRequest = onDismissRequest, properties = properties) {
        CompositionLocalProvider(
            LocalContext provides context,
            LocalConfiguration provides config,
            content = content,
        )
    }
}

/**
 * 内容层英文（v3.4.0 国际化二期）：例词释义按界面语言取中文或英文。
 * 中文界面用 [VocabWord.cn]；非中文界面用 [VocabWord.en]（来自 ContentEn，空则回退中文）。
 */
@Composable
fun vocabMeaning(word: VocabWord): String = if (isChineseUi()) word.cn else word.en.ifBlank { word.cn }

/** 内容层英文（v3.4.0）：形近假名对比卡要点按界面语言取中文或英文。 */
@Composable
fun confusableHint(group: ConfusableGroup): String = if (isChineseUi()) group.hint else group.hintEn.ifBlank { group.hint }

/**
 * 备份 / 导入错误文案的本地化（v3.4.0）。
 * 入参是 [Backup.BackupException.code] 与占位参数；未知码回退 [R.string.backup_err_unreadable]。
 */
fun backupErrorText(res: Resources, code: String, args: List<Any> = emptyList()): String {
    val id = when (code) {
        "backup_err_empty" -> R.string.backup_err_empty
        "backup_err_too_big" -> R.string.backup_err_too_big
        "backup_err_not_json" -> R.string.backup_err_not_json
        "backup_err_not_kana" -> R.string.backup_err_not_kana
        "backup_err_no_schema" -> R.string.backup_err_no_schema
        "backup_err_newer_schema" -> R.string.backup_err_newer_schema
        "backup_err_no_data" -> R.string.backup_err_no_data
        "backup_err_too_many_cards" -> R.string.backup_err_too_many_cards
        "backup_err_too_many_reviews" -> R.string.backup_err_too_many_reviews
        "backup_err_no_checksum" -> R.string.backup_err_no_checksum
        "backup_err_checksum" -> R.string.backup_err_checksum
        "backup_err_card_not_object" -> R.string.backup_err_card_not_object
        "backup_err_card_id_missing" -> R.string.backup_err_card_id_missing
        "backup_err_card_id_chars" -> R.string.backup_err_card_id_chars
        "backup_err_card_id_skill" -> R.string.backup_err_card_id_skill
        "backup_err_card_d" -> R.string.backup_err_card_d
        "backup_err_card_s" -> R.string.backup_err_card_s
        "backup_err_card_due" -> R.string.backup_err_card_due
        "backup_err_card_reps" -> R.string.backup_err_card_reps
        "backup_err_card_lapses" -> R.string.backup_err_card_lapses
        "backup_err_card_last_rating" -> R.string.backup_err_card_last_rating
        "backup_err_card_last_reviewed" -> R.string.backup_err_card_last_reviewed
        "backup_err_card_dup" -> R.string.backup_err_card_dup
        "backup_err_review_not_object" -> R.string.backup_err_review_not_object
        "backup_err_review_ts" -> R.string.backup_err_review_ts
        "backup_err_review_day_fmt" -> R.string.backup_err_review_day_fmt
        "backup_err_review_day_real" -> R.string.backup_err_review_day_real
        "backup_err_review_card_id" -> R.string.backup_err_review_card_id
        "backup_err_review_skill" -> R.string.backup_err_review_skill
        "backup_err_review_rating" -> R.string.backup_err_review_rating
        "backup_err_setting_not_pair" -> R.string.backup_err_setting_not_pair
        "backup_err_setting_unsupported" -> R.string.backup_err_setting_unsupported
        "backup_err_setting_not_allowed" -> R.string.backup_err_setting_not_allowed
        "backup_err_setting_too_long" -> R.string.backup_err_setting_too_long
        "backup_err_setting_ctrl" -> R.string.backup_err_setting_ctrl
        "backup_err_setting_theater_list" -> R.string.backup_err_setting_theater_list
        "backup_err_setting_theater_dup" -> R.string.backup_err_setting_theater_dup
        "backup_err_setting_value" -> R.string.backup_err_setting_value
        "backup_err_io_open" -> R.string.backup_err_io_open
        "backup_err_io_too_big" -> R.string.backup_err_io_too_big
        "backup_err_packs_not_array" -> R.string.backup_err_packs_not_array
        "backup_err_too_many_packs" -> R.string.backup_err_too_many_packs
        "backup_err_pack_not_object" -> R.string.backup_err_pack_not_object
        "backup_err_pack_id" -> R.string.backup_err_pack_id
        "backup_err_pack_dup" -> R.string.backup_err_pack_dup
        "backup_err_pack_field" -> R.string.backup_err_pack_field
        "backup_err_pack_entries" -> R.string.backup_err_pack_entries
        "backup_err_pack_entry_not_object" -> R.string.backup_err_pack_entry_not_object
        "backup_err_pack_entry_id" -> R.string.backup_err_pack_entry_id
        "backup_err_pack_entry_dup" -> R.string.backup_err_pack_entry_dup
        "backup_err_pack_entry_type" -> R.string.backup_err_pack_entry_type
        "backup_err_pack_entry_field" -> R.string.backup_err_pack_entry_field
        else -> R.string.backup_err_unreadable
    }
    return runCatching { res.getString(id, *args.toTypedArray()) }
        .getOrElse { res.getString(R.string.backup_err_unreadable) }
}

/** 任意 Throwable → 本地化文案：BackupException 按 code 取资源，其余用原 message（或本地化兜底）。 */
fun backupErrorText(res: Resources, t: Throwable): String = when (t) {
    is Backup.BackupException -> backupErrorText(res, t.code, t.args)
    else -> t.message?.takeIf { it.isNotBlank() } ?: res.getString(R.string.backup_err_unreadable)
}

/**
 * v4.0.0 内容包导入错误文案本地化（[ContentPack.PackException.code]）；未知码兜底 unreadable。
 */
private val packErrorResIds: Map<String, Int> = mapOf(
    "pack_err_empty" to R.string.pack_err_empty,
    "pack_err_not_json" to R.string.pack_err_not_json,
    "pack_err_no_spec" to R.string.pack_err_no_spec,
    "pack_err_schema" to R.string.pack_err_schema,
    "pack_err_missing_pack_id" to R.string.pack_err_missing_pack_id,
    "pack_err_missing_name" to R.string.pack_err_missing_name,
    "pack_err_missing_license" to R.string.pack_err_missing_license,
    "pack_err_missing_entries" to R.string.pack_err_missing_entries,
    "pack_err_too_many_entries" to R.string.pack_err_too_many_entries,
    "pack_err_entry_not_object" to R.string.pack_err_entry_not_object,
    "pack_err_entry_incomplete" to R.string.pack_err_entry_incomplete,
    "pack_err_too_long" to R.string.pack_err_too_long,
    "pack_err_duplicate_id" to R.string.pack_err_duplicate_id,
    "pack_err_id_conflict" to R.string.pack_err_id_conflict,
    "pack_err_bad_type" to R.string.pack_err_bad_type,
)

fun packErrorText(res: Resources, e: ContentPack.PackException): String {
    val id = packErrorResIds[e.code] ?: R.string.backup_err_unreadable
    val args = e.args.toTypedArray()
    return runCatching { res.getString(id, *args) }
        .getOrElse { res.getString(R.string.backup_err_unreadable) }
}

/** 书写评分建议的本地化（按 [StrokeEvaluator.Result.adviceCode]；未知码回退中文原文）。 */
fun strokeAdviceText(res: Resources, r: StrokeEvaluator.Result): String = when (r.adviceCode) {
    "NO_GUIDE" -> res.getString(R.string.advice_no_guide)
    "EMPTY" -> res.getString(R.string.advice_empty)
    "MISSING" -> res.getQuantityString(R.plurals.advice_missing, (r.guideCount - r.strokeCount).coerceAtLeast(0), (r.guideCount - r.strokeCount).coerceAtLeast(0))
    "EXTRA" -> res.getQuantityString(R.plurals.advice_extra, (r.strokeCount - r.guideCount).coerceAtLeast(0), (r.strokeCount - r.guideCount).coerceAtLeast(0))
    "INK_HEAVY" -> res.getString(R.string.advice_ink_heavy)
    "TOO_SMALL" -> res.getString(R.string.advice_too_small)
    "REVERSED" -> res.getString(R.string.advice_reversed)
    "START_OFF" -> res.getString(R.string.advice_start_off)
    "SHAPE_OFF" -> res.getString(R.string.advice_shape_off)
    "SHORT" -> res.getString(R.string.advice_short)
    "GOOD" -> res.getString(R.string.advice_good)
    else -> r.advice
}

@Composable
fun strokeAdvice(r: StrokeEvaluator.Result): String = strokeAdviceText(LocalContext.current.resources, r)

/** 逐笔指错文案（v3.5.0）：按 [StrokeEvaluator.StrokeHint.code] 取资源，唯一占位符 = 1-based 笔序号。 */
fun strokeHintText(res: Resources, h: StrokeEvaluator.StrokeHint): String = res.getString(
    when (h.code) {
        StrokeEvaluator.HINT_REVERSED -> R.string.stroke_hint_reversed
        StrokeEvaluator.HINT_START_OFF -> R.string.stroke_hint_start
        StrokeEvaluator.HINT_SHORT -> R.string.stroke_hint_short
        StrokeEvaluator.HINT_LONG -> R.string.stroke_hint_long
        StrokeEvaluator.HINT_SHAPE_OFF -> R.string.stroke_hint_shape
        else -> R.string.stroke_hint_good
    },
    h.index,
)

@Composable
fun strokeHint(h: StrokeEvaluator.StrokeHint): String = strokeHintText(LocalContext.current.resources, h)

/** 会话结束页鼓励语的本地化（与 LearningScience.encouragement 同一取模规则）。 */
fun encouragementText(res: Resources, seed: Int): String {
    val ids = intArrayOf(
        R.string.encourage_0, R.string.encourage_1, R.string.encourage_2, R.string.encourage_3,
        R.string.encourage_4, R.string.encourage_5, R.string.encourage_6,
    )
    return res.getString(ids[Math.floorMod(seed, ids.size)])
}

/** 小游戏名称与一句话说明的本地化（[GameKind] 里保留中文原文供逻辑与测试使用）。 */
fun gameKindTitle(res: Resources, kind: GameKind): String = res.getString(
    when (kind) {
        GameKind.MOLE -> R.string.games_mole_title
        GameKind.MEMORY -> R.string.games_memory_title
        GameKind.MATCH -> R.string.games_swap_title
    }
)

fun gameKindTagline(res: Resources, kind: GameKind): String = res.getString(
    when (kind) {
        GameKind.MOLE -> R.string.games_mole_tagline
        GameKind.MEMORY -> R.string.games_memory_tagline
        GameKind.MATCH -> R.string.games_swap_tagline
    }
)

/** 小剧场每拍镜头提示语的本地化（[Director.hintOf] 的中文原文保留给测试与未知码兜底）。 */
fun shotHintText(res: Resources, kind: BeatKind): String = res.getString(
    when (kind) {
        BeatKind.OPEN -> R.string.shot_open
        BeatKind.WORD -> R.string.shot_word
        BeatKind.SHOUT -> R.string.shot_shout
        BeatKind.FIND -> R.string.shot_find
        BeatKind.SPELL -> R.string.shot_spell
        BeatKind.PHRASE -> R.string.shot_phrase
        BeatKind.REPEAT -> R.string.shot_repeat
        BeatKind.BYE -> R.string.shot_bye
    }
)
