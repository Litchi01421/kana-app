package com.kana.app.ui

import com.kana.app.R
import com.kana.app.data.Speaker

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties

/**
 * 家长设置（v0.4「和かわ」）：NavBar + 圆角选项胶囊 + 卡通 Switch 行 + 同步卡 + 关于卡 + 危险区。
 * 危险区使用 errorLight 底 + errorText 字，破坏性操作二次确认。
 *
 * v3.2.0 新增两块：
 * - 「减少动画」开关：接 [KanaMotion.reduceMotion]，关闭角色/逐帧/镜头/集中线等无限动效；
 * - 「学习进度备份」：导出/导入 JSON（SAF），导入前弹确认框选「合并导入」或「覆盖导入」。
 */
@Composable
fun SettingsScreen(
    newLimit: Int,
    reviewLimit: Int,
    speakEnabled: Boolean,
    ttsAvailable: Boolean,
    audioCount: Int,
    autoplay: Boolean,
    bgmEnabled: Boolean,
    sfxEnabled: Boolean,
    reduceMotion: Boolean,
    pendingEvents: Int,
    totalEvents: Int,
    packId: String,
    version: String,
    backup: BackupUiState,
    diagnostics: DiagnosticsUiState,
    export: ExportUiState,
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    onNewLimit: (Int) -> Unit,
    onReviewLimit: (Int) -> Unit,
    onSpeakToggle: (Boolean) -> Unit,
    onTrySpeak: () -> Unit,
    onAutoplayToggle: (Boolean) -> Unit,
    onReduceMotionToggle: (Boolean) -> Unit,
    onBgmToggle: (Boolean) -> Unit,
    onSfxToggle: (Boolean) -> Unit,
    voice: String,
    slow: Boolean,
    onVoice: (String) -> Unit,
    onSlow: (Boolean) -> Unit,
    onOpenParentReport: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onApplyImport: (Boolean) -> Unit,
    onDismissImport: () -> Unit,
    onDismissImportError: () -> Unit,
    onExportDiagnostics: () -> Unit,
    onExportAnki: () -> Unit,
    onExportCsv: () -> Unit,
    onImportPackSample: () -> Unit,
    onImportPackFile: () -> Unit,
    onDismissPackError: () -> Unit,
    onClearPack: () -> Unit,
    onSync: () -> String,
    onReset: () -> Unit,
    onBack: () -> Unit,
) {
    val c = Wa.c
    var confirmReset by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf("") }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FoxMascot(Modifier.size(40.dp), mood = FoxMood.HAPPY)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.settings_hello),
                    style = WaType.small,
                    color = c.textSecondary,
                )
            }
            KawaiiNavBar(stringResource(R.string.settings_title), onBack = onBack, trailing = { KawaiiTag(stringResource(R.string.settings_tag_parent), tone = WaTone.Neutral) })
            Spacer(Modifier.height(4.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {

                // v3.3.0 语言（i18n 一期）：跟随系统 / 简体中文 / English，落库 settings.language
                KawaiiCard(modifier = Modifier.testTag("settingsLanguage"), padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_language_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.settings_language_desc),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    // v3.9.0 语言：system / 简体中文 / English / 繁體中文 / 日本語，落库 settings.language
                    val langRows = AppLanguage.entries.chunked(3)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        langRows.forEach { rowLangs ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowLangs.forEach { lang ->
                                    ChoiceChip(
                                        stringResource(
                                            when (lang) {
                                                AppLanguage.SYSTEM -> R.string.language_system
                                                AppLanguage.ZH -> R.string.language_zh
                                                AppLanguage.EN -> R.string.language_en
                                                AppLanguage.ZH_TW -> R.string.language_zh_tw
                                                AppLanguage.JA -> R.string.language_ja
                                            }
                                        ),
                                        lang == language,
                                        Modifier.weight(1f).testTag("lang_${lang.key}"),
                                    ) { onLanguage(lang) }
                                }
                                // 行内剩余位置补齐占位，避免最后一行芯片被压缩
                                repeat(3 - rowLangs.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_new_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.settings_new_desc),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(3, 4, 6).forEach { v ->
                            ChoiceChip(stringResource(R.string.settings_new_chip, v), v == newLimit.coerceAtMost(6), Modifier.weight(1f)) { onNewLimit(v) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // v0.7 番剧自动播放：默认开，进集就看，不需要一拍拍点
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_autoplay_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.settings_autoplay_desc),
                                style = WaType.small,
                                color = c.textSecondary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val cd_settings_autoplay_title = stringResource(R.string.settings_autoplay_title)
                        Switch(
                            checked = autoplay,
                            onCheckedChange = { onAutoplayToggle(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
                                .semantics { contentDescription = cd_settings_autoplay_title },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                // v3.2.0 减少动画（无障碍 / 易分心儿童）：默认关闭（= 动效开启），打开后全应用看门狗统一停动效
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_reduce_motion_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.settings_reduce_motion_desc),
                                style = WaType.small,
                                color = c.textSecondary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val cd_settings_reduce_motion_title = stringResource(R.string.settings_reduce_motion_title)
                        Switch(
                            checked = reduceMotion,
                            onCheckedChange = { onReduceMotionToggle(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp).testTag("reduceMotionSwitch")
                                .semantics { contentDescription = cd_settings_reduce_motion_title },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                // v1.0 开源版：没有会员/内购，全部内容免费
                KawaiiCard(modifier = Modifier.testTag("settingsOpenSource"), padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_oss_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.settings_oss_desc),
                                style = WaType.small,
                                color = c.textSecondary,
                            )
                        }
                        KawaiiTag(stringResource(R.string.settings_oss_tag), tone = WaTone.Success)
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(modifier = Modifier.testTag("settingsParentReport"), padding = PaddingValues(14.dp), onClick = onOpenParentReport) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_report_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.settings_report_desc), style = WaType.small, color = c.textSecondary)
                        }
                        KawaiiTag(stringResource(R.string.settings_report_tag), tone = WaTone.Sky)
                    }
                }

                Spacer(Modifier.height(10.dp))

                // v3.2.0 学习进度备份（JSON，经系统文件选择器导出/导入；离线文件，不上传网络）
                KawaiiCard(modifier = Modifier.testTag("settingsBackup"), padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_backup_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                stringResource(R.string.settings_backup_desc),
                                style = WaType.small,
                                color = c.textSecondary,
                            )
                        }
                        KawaiiTag(stringResource(R.string.settings_backup_tag), tone = WaTone.Sky)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        KawaiiButton(
                            stringResource(R.string.settings_backup_export),
                            onExportBackup,
                            modifier = Modifier.weight(1f).testTag("backupExport"),
                            variant = WaButtonVariant.Sky,
                            height = WaSize.controlHeight,
                        )
                        KawaiiButton(
                            stringResource(R.string.settings_backup_import),
                            onImportBackup,
                            modifier = Modifier.weight(1f).testTag("backupImport"),
                            variant = WaButtonVariant.Secondary,
                            height = WaSize.controlHeight,
                        )
                    }
                    backup.message?.let { m ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            m,
                            style = WaType.small.copy(fontWeight = FontWeight.Bold),
                            color = c.successText,
                            modifier = Modifier.testTag("backupMessage"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // v3.6.0 诊断信息：纯文本导出（版本 / 机型 / 学习数据计数 / 最近崩溃），只存本机
                KawaiiCard(modifier = Modifier.testTag("settingsDiagnostics"), padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_diag_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.settings_diag_desc),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    KawaiiButton(
                        stringResource(R.string.settings_diag_export),
                        onExportDiagnostics,
                        modifier = Modifier.fillMaxWidth().testTag("diagnosticsExport"),
                        variant = WaButtonVariant.Secondary,
                        height = WaSize.controlHeight,
                    )
                    diagnostics.message?.let { m ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            m,
                            style = WaType.small.copy(fontWeight = FontWeight.Bold),
                            color = c.successText,
                            modifier = Modifier.testTag("diagnosticsMessage"),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                ExportCard(export, onExportAnki, onExportCsv)

                Spacer(Modifier.height(10.dp))

                PackCard(export, onImportPackSample, onImportPackFile, onClearPack)

                Spacer(Modifier.height(10.dp))

                // v0.8 原创合成 BGM / 音效（不引用第三方素材）
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_bgm_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.settings_bgm_desc), style = WaType.small, color = c.textSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        val cd_settings_bgm_title = stringResource(R.string.settings_bgm_title)
                        Switch(
                            checked = bgmEnabled,
                            onCheckedChange = { onBgmToggle(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp).testTag("bgmSwitch")
                                .semantics { contentDescription = cd_settings_bgm_title },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_sfx_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.settings_sfx_desc), style = WaType.small, color = c.textSecondary)
                        }
                        val cd_settings_sfx_title = stringResource(R.string.settings_sfx_title)
                        Switch(
                            checked = sfxEnabled,
                            onCheckedChange = { onSfxToggle(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
                                .semantics { contentDescription = cd_settings_sfx_title },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // v3.8.0：音色 / 慢速（离线，离线速率-音高近似；持久化在 settings 表）
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_voice_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.settings_voice_desc), style = WaType.small, color = c.textSecondary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val voices = listOf(
                            Speaker.VOICE_STANDARD to R.string.settings_voice_standard,
                            Speaker.VOICE_CUTE to R.string.settings_voice_cute,
                            Speaker.VOICE_BOCHAN to R.string.settings_voice_bochan,
                        )
                        voices.forEach { (key, labelRes) ->
                            ChoiceChip(
                                stringResource(labelRes),
                                voice == key,
                                Modifier.weight(1f).testTag("voice-$key"),
                            ) { onVoice(key) }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_slow_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(stringResource(R.string.settings_slow_desc), style = WaType.small, color = c.textSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        val cdSettingsSlowTitle = stringResource(R.string.settings_slow_title)
                        Switch(
                            checked = slow,
                            onCheckedChange = { onSlow(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp).testTag("slowSwitch")
                                .semantics { contentDescription = cdSettingsSlowTitle },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_review_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(20, 30, 60).forEach { v ->
                            ChoiceChip(stringResource(R.string.settings_review_chip, v), v == reviewLimit, Modifier.weight(1f)) { onReviewLimit(v) }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_speak_title), style = WaType.title, color = c.textPrimary)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (ttsAvailable) pluralStringResource(R.plurals.settings_speak_desc_on, audioCount, audioCount)
                                else stringResource(R.string.settings_speak_desc_off),
                                style = WaType.small,
                                color = c.textSecondary,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        val cd_settings_speak_title = stringResource(R.string.settings_speak_title)
                        Switch(
                            checked = speakEnabled && ttsAvailable,
                            onCheckedChange = { onSpeakToggle(it) },
                            modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp)
                                .semantics { contentDescription = cd_settings_speak_title },
                            enabled = ttsAvailable,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = c.brand,
                                checkedThumbColor = c.onBrand,
                                uncheckedTrackColor = c.containerAlt,
                                uncheckedThumbColor = c.container,
                                uncheckedBorderColor = c.ink,
                            ),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (speakEnabled && ttsAvailable) stringResource(R.string.settings_speak_state_on) else stringResource(R.string.settings_speak_state_off),
                            style = WaType.small.copy(fontWeight = FontWeight.Bold),
                            color = if (speakEnabled && ttsAvailable) c.successText else c.textSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        KawaiiButton(
                            stringResource(R.string.settings_try_speak),
                            onTrySpeak,
                            variant = WaButtonVariant.Sky,
                            height = 44.dp,
                            enabled = ttsAvailable,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_sync_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_sync_pending), style = WaType.small, color = c.textSecondary)
                            Text("$pendingEvents", fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = c.brandText)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_sync_total), style = WaType.small, color = c.textSecondary)
                            Text("$totalEvents", fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = c.textPrimary)
                        }
                    }
                    if (syncMessage.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(syncMessage, style = WaType.small.copy(fontWeight = FontWeight.Bold), color = c.successText)
                    }
                    Spacer(Modifier.height(10.dp))
                    KawaiiButton(
                        stringResource(R.string.settings_sync_button),
                        { syncMessage = onSync() },
                        modifier = Modifier.fillMaxWidth(),
                        variant = WaButtonVariant.Sky,
                        height = WaSize.controlHeight,
                    )
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Text(stringResource(R.string.settings_about_title), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    InfoRow(stringResource(R.string.settings_about_version), version)
                    InfoRow(stringResource(R.string.settings_about_pack), packId)
                    InfoRow(stringResource(R.string.settings_about_params), stringResource(R.string.settings_about_params_value))
                    InfoRow(stringResource(R.string.settings_about_scoring), stringResource(R.string.settings_about_scoring_value))
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.settings_about_note),
                        style = WaType.small,
                        color = c.textSecondary,
                    )
                }

                Spacer(Modifier.height(10.dp))

                KawaiiCard(fill = c.errorLight, padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.settings_reset_title), style = WaType.title, color = c.errorText)
                            Spacer(Modifier.height(4.dp))
                            Text(stringResource(R.string.settings_reset_desc), style = WaType.small, color = c.textSecondary)
                        }
                        Spacer(Modifier.width(8.dp))
                        KawaiiButton(
                            stringResource(R.string.settings_reset_button),
                            { confirmReset = true },
                            variant = WaButtonVariant.Danger,
                            height = WaSize.controlHeight,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (confirmReset) {
        LocalizedDialog(onDismissRequest = { confirmReset = false }) {
            val shape = RoundedCornerShape(WaSize.radiusSheet)
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val d = 4.dp.toPx()
                        drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                    }
                    .background(c.container, shape)
                    .border(WaSize.stroke, c.ink, shape)
                    .padding(18.dp),
            ) {
                Text(stringResource(R.string.settings_reset_confirm_title), style = WaType.h2, color = c.errorText)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.settings_reset_confirm_desc),
                    style = WaType.caption,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KawaiiButton(
                        stringResource(R.string.common_cancel),
                        { confirmReset = false },
                        modifier = Modifier.weight(1f),
                        variant = WaButtonVariant.Secondary,
                    )
                    KawaiiButton(
                        stringResource(R.string.settings_reset_confirm_button),
                        { confirmReset = false; onReset() },
                        modifier = Modifier.weight(1f),
                        variant = WaButtonVariant.Danger,
                    )
                }
            }
        }
    }

    // v3.2.0 导入确认：解析与校验通过后才走到这里，由家长选「合并」还是「覆盖」
    backup.pending?.let { p ->
        ImportConfirmDialog(
            p = p,
            onCancel = onDismissImport,
            onMerge = { onApplyImport(false) },
            onReplace = { onApplyImport(true) },
        )
    }

    // v3.2.0 备份导入失败（不是本应用备份 / 版本更新 / 校验失败 / 文件过大……）
    backup.error?.let { err ->
        LocalizedDialog(onDismissRequest = onDismissImportError) {
            val shape = RoundedCornerShape(WaSize.radiusSheet)
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val d = 4.dp.toPx()
                        drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                    }
                    .background(c.container, shape)
                    .border(WaSize.stroke, c.ink, shape)
                    .padding(18.dp)
                    .testTag("backupErrorDialog"),
            ) {
                Text(stringResource(R.string.settings_import_fail_title), style = WaType.h2, color = c.errorText)
                Spacer(Modifier.height(8.dp))
                Text(err, style = WaType.caption, color = c.textPrimary)
                Spacer(Modifier.height(16.dp))
                KawaiiButton(
                    stringResource(R.string.common_got_it),
                    onDismissImportError,
                    modifier = Modifier.fillMaxWidth().testTag("backupErrorOk"),
                    variant = WaButtonVariant.Secondary,
                    height = WaSize.controlHeight,
                )
            }
        }
    }

    // v4.0.0 内容包导入失败（schema / 缺字段 / 重复 id / 冲突……），本地化文案按错误码取
    export.packError?.let { err ->
        LocalizedDialog(onDismissRequest = onDismissPackError) {
            val shape = RoundedCornerShape(WaSize.radiusSheet)
            Column(
                Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val d = 4.dp.toPx()
                        drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                    }
                    .background(c.container, shape)
                    .border(WaSize.stroke, c.ink, shape)
                    .padding(18.dp)
                    .testTag("packErrorDialog"),
            ) {
                Text(stringResource(R.string.settings_pack_fail_title), style = WaType.h2, color = c.errorText)
                Spacer(Modifier.height(8.dp))
                Text(err, style = WaType.caption, color = c.textPrimary)
                Spacer(Modifier.height(16.dp))
                KawaiiButton(
                    stringResource(R.string.common_got_it),
                    onDismissPackError,
                    modifier = Modifier.fillMaxWidth().testTag("packErrorOk"),
                    variant = WaButtonVariant.Secondary,
                    height = WaSize.controlHeight,
                )
            }
        }
    }
}

/** v3.2.0 导入确认框：把「备份里有什么」和「合并 vs 覆盖」的后果讲清楚，再让家长选 */
@Composable
private fun ImportConfirmDialog(
    p: PendingImport,
    onCancel: () -> Unit,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
) {
    val c = Wa.c
    val snap = p.snapshot
    val shape = RoundedCornerShape(WaSize.radiusSheet)
    LocalizedDialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .drawBehind {
                    val d = 4.dp.toPx()
                    drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(WaSize.radiusSheet.toPx()))
                }
                .background(c.container, shape)
                .border(WaSize.stroke, c.ink, shape)
                .padding(18.dp)
                .testTag("backupImportDialog"),
        ) {
            Text(stringResource(R.string.settings_import_confirm_title), style = WaType.h2, color = c.textPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_import_source, p.source),
                style = WaType.small,
                color = c.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                pluralStringResource(R.plurals.settings_import_contents, snap.cards.size, snap.cards.size, snap.reviews.size, snap.settings.size),
                style = WaType.small,
                color = c.textSecondary,
            )
            Text(
                stringResource(R.string.settings_import_exported, formatExportTime(snap.exportedAt), snap.appVersion),
                style = WaType.small,
                color = c.textSecondary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.settings_import_merge_desc),
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.textPrimary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.settings_import_replace_desc),
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.errorText,
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KawaiiButton(
                    stringResource(R.string.common_cancel),
                    onCancel,
                    modifier = Modifier.weight(1f).testTag("backupCancel"),
                    variant = WaButtonVariant.Secondary,
                    height = WaSize.controlHeight,
                )
                KawaiiButton(
                    stringResource(R.string.settings_import_merge_btn),
                    onMerge,
                    modifier = Modifier.weight(1f).testTag("backupMerge"),
                    variant = WaButtonVariant.Sky,
                    height = WaSize.controlHeight,
                )
                KawaiiButton(
                    stringResource(R.string.settings_import_replace_btn),
                    onReplace,
                    modifier = Modifier.weight(1f).testTag("backupReplace"),
                    variant = WaButtonVariant.Danger,
                    height = WaSize.controlHeight,
                )
            }
        }
    }
}

@Composable
private fun formatExportTime(ms: Long): String =
    if (ms <= 0L) stringResource(R.string.settings_unknown_time) else java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(ms))

@Composable
private fun ChoiceChip(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = Wa.c
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .drawBehind {
                if (active) {
                    val d = 3.dp.toPx()
                    drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(16.dp.toPx()))
                }
            }
            .background(if (active) c.brand else c.container, shape)
            .border(WaSize.stroke, c.ink, shape)
            .toggleable(value = active, role = Role.Tab, onValueChange = { onClick() })
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = WaType.body.copy(fontWeight = FontWeight.ExtraBold),
            color = if (active) c.onBrand else c.textPrimary,
            maxLines = 2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun InfoRow(k: String, v: String) {
    val c = Wa.c
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Text(k, style = WaType.small, color = c.textSecondary, modifier = Modifier.width(76.dp))
        Text(v, style = WaType.small, color = c.textPrimary, modifier = Modifier.weight(1f))
    }
}

/** v4.0.0 导出学习数据卡：Anki 卡片包（TSV）/ 进度 CSV（SAF 落盘，离线，免存储权限）。 */
@Composable
private fun ExportCard(
    export: ExportUiState,
    onExportAnki: () -> Unit,
    onExportCsv: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(modifier = Modifier.testTag("settingsExport"), padding = PaddingValues(14.dp)) {
        Text(stringResource(R.string.settings_export_title), style = WaType.title, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_export_desc), style = WaType.small, color = c.textSecondary)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KawaiiButton(
                stringResource(R.string.settings_export_anki_btn),
                onExportAnki,
                modifier = Modifier.weight(1f).testTag("exportAnki"),
                variant = WaButtonVariant.Sky,
                height = WaSize.controlHeight,
            )
            KawaiiButton(
                stringResource(R.string.settings_export_csv_btn),
                onExportCsv,
                modifier = Modifier.weight(1f).testTag("exportCsv"),
                variant = WaButtonVariant.Secondary,
                height = WaSize.controlHeight,
            )
        }
        export.ankiMessage?.let { m ->
            Spacer(Modifier.height(8.dp))
            Text(
                m,
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.successText,
                modifier = Modifier.testTag("exportAnkiMessage"),
            )
        }
        export.csvMessage?.let { m ->
            Spacer(Modifier.height(8.dp))
            Text(
                m,
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.successText,
                modifier = Modifier.testTag("exportCsvMessage"),
            )
        }
    }
}

/** v4.0.0 开放内容包卡：示例包 / 从文件导入；校验通过才采纳。v4.1.0 起持久化到本机，重启后仍在。 */
@Composable
private fun PackCard(
    export: ExportUiState,
    onImportSample: () -> Unit,
    onImportFile: () -> Unit,
    onClearPack: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(modifier = Modifier.testTag("settingsPack"), padding = PaddingValues(14.dp)) {
        Text(stringResource(R.string.settings_pack_title), style = WaType.title, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_pack_desc), style = WaType.small, color = c.textSecondary)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KawaiiButton(
                stringResource(R.string.settings_pack_sample_btn),
                onImportSample,
                modifier = Modifier.weight(1f).testTag("packSample"),
                variant = WaButtonVariant.Sky,
                height = WaSize.controlHeight,
            )
            KawaiiButton(
                stringResource(R.string.settings_pack_file_btn),
                onImportFile,
                modifier = Modifier.weight(1f).testTag("packFile"),
                variant = WaButtonVariant.Secondary,
                height = WaSize.controlHeight,
            )
        }
        export.packName?.let { name ->
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.settings_pack_status, name, export.packCount),
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.successText,
                modifier = Modifier.testTag("packStatus"),
            )
            Spacer(Modifier.height(8.dp))
            KawaiiButton(
                stringResource(R.string.settings_pack_clear_btn),
                onClearPack,
                modifier = Modifier.testTag("packClear"),
                variant = WaButtonVariant.Secondary,
                height = WaSize.controlHeight,
            )
        }
        export.packMessage?.let { m ->
            Spacer(Modifier.height(8.dp))
            Text(
                m,
                style = WaType.small.copy(fontWeight = FontWeight.Bold),
                color = c.successText,
                modifier = Modifier.testTag("packMessage"),
            )
        }
    }
}