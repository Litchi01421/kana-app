package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.kana.app.core.AppInfo
import com.kana.app.core.Backup
import com.kana.app.core.ContentPack
import com.kana.app.core.Diagnostics
import com.kana.app.core.Card
import com.kana.app.core.ExportBuilder
import com.kana.app.core.Exporter
import com.kana.app.core.KanaUnit
import com.kana.app.core.KanjiUnit
import com.kana.app.core.KanjiPlanner
import com.kana.app.core.LearningScience
import com.kana.app.core.N5Kanji
import com.kana.app.core.N5Sentences
import com.kana.app.core.N5Words
import com.kana.app.core.SessionPlanner
import com.kana.app.core.WordPlanner
import com.kana.app.core.WrongDrill
import com.kana.app.data.BackupIo
import com.kana.app.data.ExportIo
import com.kana.app.data.KanjiRepository
import com.kana.app.data.PackStore
import com.kana.app.data.Repo
import com.kana.app.data.Sfx
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import java.time.LocalDate
import org.json.JSONObject

private sealed interface Screen {
    data object Home : Screen
    data object Chart : Screen
    data object Write : Screen
    data object Games : Screen
    data object Theater : Screen
    data object Stats : Screen
    data object Settings : Screen
    data object Session : Screen
    data object ParentReport : Screen
    data object Words : Screen
    data object WordSession : Screen
    data object Dictate : Screen
    data object Sentences : Screen
    data object Kanji : Screen
    data object KanjiSession : Screen
}

/**
 * @param backupHooks 仅供真机 instrumentation 测试注入（默认 null）：把系统文件选择器那一步换成测试手里的 JSON，
 *                    其余解析 / 校验 / 确认框 / 落库全部走真实代码。
 */
@Composable
fun AppRoot(units: List<KanaUnit>, repo: Repo, speaker: Speaker, voice: Voice, backupHooks: BackupHooks? = null) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var writeUnit by remember { mutableStateOf<KanaUnit?>(null) }
    var nonce by remember { mutableIntStateOf(0) }
    var sessionCards by remember { mutableStateOf<List<Card>>(emptyList()) }
    var sessionIsDrill by remember { mutableStateOf(false) }
    var wordSessionWords by remember { mutableStateOf<List<com.kana.app.core.N5Word>>(emptyList()) }
    var kanjiSessionList by remember { mutableStateOf<List<KanjiUnit>>(emptyList()) }
    var lastResult by remember { mutableStateOf<SessionResult?>(null) }

    val context = LocalContext.current
    // v3.3.0 语言：家长设置里选择（system / zh / en），下面用 ProvideAppLanguage 覆盖整棵树的 LocalContext
    val language = remember(nonce) { AppLanguage.fromKey(repo.getSetting("language", "system")) }
    val strRes = remember(language, context) { localizedResources(context, language) }
    val unitMap = remember(units) { units.associateBy { it.id } }
    val states = remember(nonce) { repo.states() }
    val now = System.currentTimeMillis()
    val snapshot = remember(nonce) { SessionPlanner.snapshot(units, states, now) }
    val newLimit = remember(nonce) { repo.getSetting("new_limit", "6").toIntOrNull() ?: 6 }
    val reviewLimit = remember(nonce) { repo.getSetting("review_limit", "30").toIntOrNull() ?: 30 }
    val speakEnabled = remember(nonce) { repo.getSetting("speak", "true").toBoolean() }
    val pending = remember(nonce) { repo.pendingEvents() }
    val totalEvents = remember(nonce) { repo.totalEvents() }
    val streak = remember(nonce) { repo.streakDays() }
    val today = remember(nonce) { repo.todayStats() }
    val last7 = remember(nonce) { repo.last7Days() }
    val accuracy = remember(nonce) { repo.recentAccuracy() }
    val masteredClear = remember(nonce) { SessionPlanner.countMastered(units, states, now, "basic") }
    val rank = remember(nonce) { LearningScience.rankProgress(snapshot.mastered) }
    val packId = remember(nonce) { AppInfo.PACK_ID }
    // v1.0 开源版：没有任何会员/付费状态，全部内容免费；这里只剩声音开关
    val bgmEnabled = remember(nonce) { repo.getSetting("bgm", "1") != "0" }
    val sfxEnabled = remember(nonce) { repo.getSetting("sfx", "1") != "0" }
    // v3.2.0 减少动画（默认关闭 = 动效开启）；改变后 KanaMotion 是可观察状态，所有无限动画立即停/启
    val reduceMotion = remember(nonce) { repo.getSetting("reduce_motion", "0") == "1" }
    SideEffect { KanaMotion.reduceMotion = reduceMotion }
    // v3.8.0：汉字笔顺包（assets/kanji.json），离线加载；缺失时回退空列表
    val kanji = remember(context) { runCatching { KanjiRepository.load(context) }.getOrDefault(emptyList()) }
    // v3.8.0：音色 / 慢速设置（离线，持久化在 settings 表，随备份导出）
    val audioVoice = remember(nonce) { repo.getSetting("voice", Speaker.VOICE_STANDARD) }
    val slow = remember(nonce) { repo.getSetting("slow", "0") == "1" }
    SideEffect { speaker.setAudioConfig(audioVoice, slow) }
    val backupUi = remember { BackupUiState() }
    val diagUi = remember { DiagnosticsUiState() }
    val exportUi = remember { ExportUiState() }
    // v4.1.0：内容包持久化到 filesDir/packs/，应用/Activity 重启后读回；不建新表、不进备份
    var appliedPack by remember { mutableStateOf<ContentPack.Pack?>(null) }
    SideEffect {
        val stored = PackStore.current(context)
        appliedPack = stored
        exportUi.packName = stored?.name
        exportUi.packCount = stored?.entries?.size ?: 0
    }

    val plan = remember(nonce) {
        SessionPlanner.plan(
            units = units,
            states = repo.states(),
            now = now,
            newLimit = newLimit,
            reviewLimit = reviewLimit,
            size = 20,
            recentAccuracy = accuracy,
        )
    }

    // v3.5.0 错题小复习：隔天错题 + lapses≥3 的顽固错题（非 FSRS 专项会话，不改卡片状态与今日正确率）
    val wrongDrill = remember(nonce) {
        WrongDrill.choose(
            units = units,
            states = states,
            logs = repo.reviewsSince(now - (WrongDrill.LOOKBACK_DAYS + 1L) * WrongDrill.DAY_MS),
            now = now,
        )
    }

    fun refresh() { nonce++ }

    fun syncAudioSettings() {
        Sfx.configure(repo.getSetting("bgm", "1") != "0", repo.getSetting("sfx", "1") != "0")
    }

    // ---------------- v3.2.0 学习进度备份（SAF：系统「保存 / 打开文件」，不需要任何存储权限） ----------------
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME)) { uri ->
        if (uri != null) {
            val res = runCatching {
                // v4.4.0：导出带上当前已装的内容包（SCHEMA 2 互通）；本地无包时 packs 为空
                val snap = repo.exportBackup().copy(packs = PackStore.loadAll(context))
                BackupIo.write(context, uri, Backup.encode(snap))
                snap
            }
            backupUi.message = res.fold(
                onSuccess = { snap -> strRes.getQuantityString(R.plurals.root_export_ok, snap.cards.size, snap.cards.size, snap.reviews.size) },
                onFailure = { strRes.getString(R.string.root_export_fail, it.message ?: strRes.getString(R.string.root_cannot_write)) },
            )
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { BackupIo.read(context, uri, Backup.MAX_BYTES) }
                .onSuccess { raw -> backupUi.submitImport(raw, BackupIo.displayName(context, uri, strRes.getString(R.string.backup_file_default_name)), strRes) }
                .onFailure { e ->
                    backupUi.pending = null
                    backupUi.message = null
                    backupUi.error = e.message ?: strRes.getString(R.string.root_cannot_read)
                }
        }
    }

    // v3.6.0 诊断导出（SAF 纯文本，不需要任何存储权限）：内容由 Diagnostics 纯函数生成，不含账号等个人标识
    val diagLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            val res = runCatching {
                val text = Diagnostics.render(Diagnostics.collect(context, repo))
                BackupIo.write(context, uri, text)
            }
            diagUi.message = res.fold(
                onSuccess = { strRes.getString(R.string.settings_diag_ok) },
                onFailure = { strRes.getString(R.string.settings_diag_fail) },
            )
        }
    }

    // ---------------- v4.0.0 导出学习数据（Anki TSV / 进度 CSV，SAF 落盘，离线） ----------------
    val builtInIds: Set<String> = remember(units, kanji) {
        units.map { it.id }.toSet() + N5Words.all.map { it.id } +
            N5Sentences.all.map { it.id } + kanji.map { it.id }
    }

    fun ankiText(): String = Exporter.ankiTsv(
        ExportBuilder.ankiRows(units, N5Words.all, N5Sentences.all, kanji, states, now),
    )

    fun csvText(): String = Exporter.progressCsv(
        ExportBuilder.progressRecords(units, kanji, states, now),
    )

    val exportAnkiLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/tab-separated-values"),
    ) { uri ->
        if (uri != null) {
            val res = runCatching { ExportIo.writeBomText(context, uri, ankiText()) }
            exportUi.ankiMessage = res.fold(
                onSuccess = { strRes.getString(R.string.settings_export_anki_ok) },
                onFailure = { strRes.getString(R.string.settings_export_fail) },
            )
        }
    }
    val exportCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            val res = runCatching { ExportIo.writeBomText(context, uri, csvText()) }
            exportUi.csvMessage = res.fold(
                onSuccess = { strRes.getString(R.string.settings_export_csv_ok) },
                onFailure = { strRes.getString(R.string.settings_export_fail) },
            )
        }
    }

    // ---------------- v4.0.0 开放内容包（校验通过才采纳；内存态，不改内置进度） ----------------
    fun submitPack(raw: String) {
        runCatching { ContentPack.parse(raw, builtInIds) }
            .onSuccess { pack ->
                exportUi.packError = null
                runCatching { PackStore.save(context, pack) }
                    .onSuccess {
                        appliedPack = pack
                        exportUi.packName = pack.name
                        exportUi.packCount = pack.entries.size
                        exportUi.packMessage = strRes.getString(
                            R.string.settings_pack_ok, pack.name, pack.entries.size,
                        )
                    }
                    .onFailure { e ->
                        exportUi.packMessage = null
                        exportUi.packError = e.message?.takeIf { it.isNotBlank() }
                            ?: strRes.getString(R.string.backup_err_unreadable)
                    }
            }
            .onFailure { e ->
                exportUi.packMessage = null
                exportUi.packError = when (e) {
                    is ContentPack.PackException -> packErrorText(strRes, e)
                    else -> e.message?.takeIf { it.isNotBlank() } ?: strRes.getString(R.string.backup_err_unreadable)
                }
            }
    }

    fun clearPack() {
        appliedPack?.let { PackStore.remove(context, it.packId) }
        appliedPack = null
        exportUi.packName = null
        exportUi.packCount = 0
        exportUi.packMessage = strRes.getString(R.string.settings_pack_cleared)
    }

    val packImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { BackupIo.read(context, uri, Backup.MAX_BYTES) }
                .onSuccess { raw -> submitPack(raw) }
                .onFailure { e ->
                    exportUi.packMessage = null
                    exportUi.packError = when (e) {
                        is Backup.BackupException -> backupErrorText(strRes, e)
                        else -> e.message?.takeIf { it.isNotBlank() } ?: strRes.getString(R.string.backup_err_unreadable)
                    }
                }
        }
    }

    fun applyBackupImport(replace: Boolean) {
        val pending = backupUi.pending ?: return
        val res = runCatching {
            val result = if (replace) repo.importReplace(pending.snapshot) else repo.importMerge(pending.snapshot)
            // v4.4.0：备份里的内容包写回本地 store；WEB 导出 packs=[] 时不动本地已有包（不删包）
            pending.snapshot.packs.forEach { pack -> PackStore.save(context, pack) }
            result
        }
        backupUi.pending = null
        res.onSuccess { s ->
            backupUi.message = if (s.replace) {
                strRes.getQuantityString(R.plurals.root_import_replaced, s.totalCards, s.totalCards, s.totalReviews, s.settingsApplied)
            } else {
                strRes.getQuantityString(R.plurals.root_import_merged, s.cardsAdded, s.cardsAdded, s.cardsUpdated, s.cardsKept, s.reviewsAdded)
            }
        }.onFailure { backupUi.error = strRes.getString(R.string.root_import_fail, it.message ?: strRes.getString(R.string.root_write_db_fail)) }
        refresh()
    }

    // 真机测试桥：与 SAF 回调共用 BackupUiState.submitImport / Backup.encode（正常使用不会触发）
    SideEffect {
        backupHooks?.importText = { raw, name -> backupUi.submitImport(raw, name, strRes) }
        backupHooks?.exportText = { Backup.encode(repo.exportBackup().copy(packs = PackStore.loadAll(context))) }
        backupHooks?.diagnosticsText = { Diagnostics.render(Diagnostics.collect(context.applicationContext, repo)) }
        backupHooks?.exportAnkiText = { ankiText() }
        backupHooks?.exportCsvText = { csvText() }
        backupHooks?.importPackText = { raw, _ -> submitPack(raw) }
    }

    BackHandler(enabled = screen !is Screen.Home) {
        screen = Screen.Home
        refresh()
    }

    ProvideAppLanguage(language) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (screen) {
            Screen.Home -> HomeScreen(
                ui = HomeUi(
                    due = plan.mix.review,
                    newAvailable = plan.mix.fresh,
                    learned = snapshot.learned,
                    total = units.size,
                    mastered = snapshot.mastered,
                    streak = streak,
                    todayReviews = today.first,
                    todayCorrect = today.second,
                    pending = pending,
                    packId = packId,
                    planNote = planNoteText(strRes, plan, masteredClear),
                    minutes = plan.minutes,
                    milestone = milestoneText(strRes, snapshot.learned, snapshot.total, masteredClear),
                    rank = rank.first + 1,
                    todayAccuracy = todayAccuracyPercent(today.first, today.second),
                ),
                onStart = {
                    if (plan.cards.isEmpty()) {
                        Toast.makeText(context, strRes.getString(R.string.root_no_due), Toast.LENGTH_SHORT).show()
                    } else {
                        sessionIsDrill = false
                        sessionCards = plan.cards
                        screen = Screen.Session
                    }
                },
                onChart = { screen = Screen.Chart; refresh() },
                onStats = { screen = Screen.Stats; refresh() },
                onWrite = { writeUnit = null; screen = Screen.Write; refresh() },
                onGames = { screen = Screen.Games; refresh() },
                onTheater = { screen = Screen.Theater; refresh() },
                onSettings = { screen = Screen.Settings; refresh() },
                onWords = { screen = Screen.Words; refresh() },
                onDictate = { screen = Screen.Dictate; refresh() },
                onSentences = { screen = Screen.Sentences; refresh() },
                onKanji = { screen = Screen.Kanji; refresh() },
                lastSession = lastResult,
            )

            Screen.Chart -> ChartScreen(
                units = units,
                states = states,
                speaker = speaker,
                onWrite = { u ->
                    writeUnit = u
                    screen = Screen.Write
                },
            ) { screen = Screen.Home; refresh() }

            Screen.Write -> WriteScreen(
                units = units,
                initialUnit = writeUnit,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Games -> GamesScreen(
                units = units,
                states = states,
                repo = repo,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Theater -> TheaterScreen(
                repo = repo,
                voice = voice,
                speakEnabled = speakEnabled,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Stats -> StatsScreen(
                units = units,
                states = states,
                todayReviews = today.first,
                todayCorrect = today.second,
                streak = streak,
                last7 = last7,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Settings -> SettingsScreen(
                newLimit = newLimit,
                reviewLimit = reviewLimit,
                speakEnabled = speakEnabled,
                ttsAvailable = speaker.available,
                audioCount = speaker.bundledCount + speaker.extraCount,
                autoplay = repo.getSetting("theater_autoplay", "0") != "0",
                bgmEnabled = bgmEnabled,
                sfxEnabled = sfxEnabled,
                reduceMotion = reduceMotion,
                pendingEvents = pending,
                totalEvents = totalEvents,
                packId = packId,
                version = AppInfo.VERSION,
                backup = backupUi,
                diagnostics = diagUi,
                export = exportUi,
                language = language,
                onLanguage = { repo.setSetting("language", it.key); refresh() },
                onNewLimit = { repo.setSetting("new_limit", it.toString()); refresh() },
                onReviewLimit = { repo.setSetting("review_limit", it.toString()); refresh() },
                onSpeakToggle = {
                    repo.setSetting("speak", it.toString())
                    if (it && speaker.available) speaker.speak("あ")
                    refresh()
                },
                onTrySpeak = { speaker.speak("あ") },
                onAutoplayToggle = { repo.setSetting("theater_autoplay", if (it) "1" else "0") },
                onReduceMotionToggle = {
                    repo.setSetting("reduce_motion", if (it) "1" else "0")
                    KanaMotion.reduceMotion = it
                    refresh()
                },
                onBgmToggle = {
                    repo.setSetting("bgm", if (it) "1" else "0")
                    syncAudioSettings()
                    refresh()
                },
                onSfxToggle = {
                    repo.setSetting("sfx", if (it) "1" else "0")
                    syncAudioSettings()
                    if (it) Sfx.play("tap")
                    refresh()
                },
                voice = audioVoice,
                slow = slow,
                onVoice = { repo.setSetting("voice", it); refresh() },
                onSlow = { repo.setSetting("slow", if (it) "1" else "0"); refresh() },
                onOpenParentReport = { screen = Screen.ParentReport; refresh() },
                onExportBackup = {
                    backupUi.message = null
                    exportLauncher.launch("kana-backup-${LocalDate.now()}.json")
                },
                onImportBackup = {
                    backupUi.error = null
                    importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
                onExportDiagnostics = {
                    diagUi.message = null
                    diagLauncher.launch("kana-diagnostics-${LocalDate.now()}.txt")
                },
                onExportAnki = {
                    exportUi.ankiMessage = null
                    exportAnkiLauncher.launch("kana-anki-${LocalDate.now()}.tsv")
                },
                onExportCsv = {
                    exportUi.csvMessage = null
                    exportCsvLauncher.launch("kana-progress-${LocalDate.now()}.csv")
                },
                onImportPackSample = {
                    exportUi.packMessage = null
                    runCatching { ExportIo.readSamplePack(context) }
                        .onSuccess { raw -> submitPack(raw) }
                        .onFailure { e ->
                            exportUi.packMessage = null
                            exportUi.packError = e.message?.takeIf { it.isNotBlank() }
                                ?: strRes.getString(R.string.backup_err_unreadable)
                        }
                },
                onImportPackFile = {
                    exportUi.packError = null
                    packImportLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
                },
                onDismissPackError = { exportUi.packError = null },
                onClearPack = { clearPack() },
                onApplyImport = { replace -> applyBackupImport(replace) },
                onDismissImport = { backupUi.pending = null },
                onDismissImportError = { backupUi.error = null },
                onSync = {
                    val n = repo.simulateSync()
                    refresh()
                    strRes.getQuantityString(R.plurals.root_sync_done, n, n)
                },
                onReset = { repo.resetAll(); refresh() },
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.ParentReport -> ParentReportScreen(
                units = units,
                states = states,
                repo = repo,
                wrongDrill = wrongDrill,
                onStartDrill = {
                    if (wrongDrill.isNotEmpty()) {
                        sessionIsDrill = true
                        sessionCards = wrongDrill
                        screen = Screen.Session
                    }
                },
                onStartWeakDrill = { cards ->
                    if (cards.isNotEmpty()) {
                        sessionIsDrill = true
                        sessionCards = cards
                        screen = Screen.Session
                    }
                },
                onBack = { screen = Screen.Settings; refresh() },
            )

            Screen.Session -> SessionScreen(
                cards = sessionCards,
                units = unitMap,
                allUnits = units,
                repo = repo,
                speaker = speaker,
                speakEnabled = speakEnabled,
                persistFsrs = !sessionIsDrill,
                onExit = { screen = Screen.Home; refresh() },
                onDone = { result ->
                    lastResult = result
                    screen = Screen.Home
                    refresh()
                },
            )

            Screen.Words -> WordScreen(
                words = N5Words.all,
                states = states,
                speaker = speaker,
                onStartSession = {
                    wordSessionWords = WordPlanner.plan(N5Words.all, states, now, size = 8)
                    screen = Screen.WordSession
                    refresh()
                },
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.WordSession -> WordSessionScreen(
                words = wordSessionWords,
                repo = repo,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onExit = { screen = Screen.Words; refresh() },
                onDone = { result ->
                    lastResult = result
                    screen = Screen.Home
                    refresh()
                },
            )

            Screen.Dictate -> DictationScreen(
                units = units,
                repo = repo,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Sentences -> SentenceScreen(
                sentences = N5Sentences.all,
                states = states,
                speaker = speaker,
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.Kanji -> KanjiScreen(
                kanji = kanji,
                states = states,
                speaker = speaker,
                onStartQuiz = {
                    kanjiSessionList = KanjiPlanner.plan(kanji, states, now, size = 8)
                    screen = Screen.KanjiSession
                    refresh()
                },
                onBack = { screen = Screen.Home; refresh() },
            )

            Screen.KanjiSession -> KanjiSessionScreen(
                kanji = kanjiSessionList,
                repo = repo,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onExit = { screen = Screen.Kanji; refresh() },
                onDone = { result ->
                    lastResult = result
                    screen = Screen.Home
                    refresh()
                },
            )
        }
    }
    }
}