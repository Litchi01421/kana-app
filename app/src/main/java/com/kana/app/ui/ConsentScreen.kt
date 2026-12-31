package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.KanaUnit
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice

/**
 * 首次启动的儿童个人信息保护告知与监护人同意闸门（v0.8.0 商业版合规）。
 *
 * 口径：App 不注册账号、不联网、不收集任何个人信息；学习数据只存本机 SQLite。
 * 因此告知内容只陈述事实（本地存储、无 SDK、无广告、无麦克风/定位权限），并留下可撤回路径
 * （家长设置里可清空全部数据）。
 */
@Composable
fun KanaGate(
    units: List<KanaUnit>,
    repo: Repo,
    speaker: Speaker,
    voice: Voice,
    onExit: () -> Unit,
    backupHooks: BackupHooks? = null,
) {
    var accepted by remember { mutableStateOf(repo.getSetting("consent_v1", "0") == "1") }
    // v3.3.0：同意闸门也遵循已保存的界面语言（重置数据后回到同意页时保持 English，不闪回中文）
    val language = remember { AppLanguage.fromKey(repo.getSetting("language", "system")) }
    ProvideAppLanguage(language) {
        if (accepted) {
            AppRoot(units, repo, speaker, voice, backupHooks)
        } else {
            ConsentScreen(
                onAgree = {
                    repo.setSetting("consent_v1", "1")
                    repo.appendEvent("CONSENT", null, null)
                    accepted = true
                },
                onExit = onExit,
            )
        }
    }
}

/** 告知摘要（与 docs/合规/儿童个人信息保护规则.md 同源） */
@Composable
private fun consentPoints(): List<String> = listOf(
    stringResource(R.string.consent_point1),
    stringResource(R.string.consent_point2),
    stringResource(R.string.consent_point3),
    stringResource(R.string.consent_point4),
    stringResource(R.string.consent_point5),
)

@Composable
fun ConsentScreen(onAgree: () -> Unit, onExit: () -> Unit) {
    val c = Wa.c
    var checked by remember { mutableStateOf(false) }
    var legal by remember { mutableIntStateOf(0) } // 0 无 / 1 儿童隐私政策 / 2 用户协议

    if (legal != 0) {
        LegalScreen(kind = legal, onBack = { legal = 0 })
        return
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp)) { FoxMascot(Modifier.fillMaxSize(), FoxMood.HAPPY) }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(stringResource(R.string.app_name), fontSize = 24.sp, fontWeight = FontWeight.Black, color = c.brandText)
                    Text(stringResource(R.string.consent_subtitle), style = WaType.small, color = c.textSecondary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                KawaiiCard(padding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.consent_card_title), style = WaType.title, color = c.textPrimary)
                        Spacer(Modifier.weight(1f))
                        KawaiiTag(stringResource(R.string.consent_tag_important), tone = WaTone.Sun)
                    }
                    Spacer(Modifier.height(8.dp))
                    consentPoints().forEach { t ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = c.success,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(t, style = WaType.caption, color = c.textPrimary)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                        KawaiiButton(
                            stringResource(R.string.consent_privacy_btn),
                            { legal = 1 },
                            modifier = Modifier.weight(1f).testTag("consentPrivacy"),
                            variant = WaButtonVariant.Sky,
                            height = 44.dp,
                        )
                        KawaiiButton(
                            stringResource(R.string.consent_terms_btn),
                            { legal = 2 },
                            modifier = Modifier.weight(1f).testTag("consentTerms"),
                            variant = WaButtonVariant.Soft,
                            height = 44.dp,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                // 监护人勾选
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip16(c.brandLight)
                        .clickable { checked = !checked }
                        .testTag("consentCheck")
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(if (checked) c.brand else c.container, RoundedCornerShape(8.dp))
                            .border(2.dp, c.ink, RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (checked) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = stringResource(R.string.consent_checked), tint = c.onBrand, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.consent_check_text),
                        style = WaType.caption.copy(fontWeight = FontWeight.Bold),
                        color = c.textPrimary,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            KawaiiButton(
                stringResource(R.string.consent_agree),
                onAgree,
                modifier = Modifier.fillMaxWidth().testTag("consentAgree"),
                height = 54.dp,
                enabled = checked,
            )
            Spacer(Modifier.height(8.dp))
            val text = stringResource(R.string.consent_decline)
            Box(
                Modifier.fillMaxWidth().clickable(onClick = onExit).padding(vertical = 10.dp).testTag("consentDecline"),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, style = WaType.caption, color = c.textSecondary)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/** 圆角背景辅助（18dp） */
@Composable
private fun Modifier.clip16(bg: androidx.compose.ui.graphics.Color): Modifier {
    val shape = RoundedCornerShape(18.dp)
    return this.background(bg, shape).border(2.dp, Wa.c.ink, shape)
}

@Composable
private fun LegalScreen(kind: Int, onBack: () -> Unit) {
    val c = Wa.c
    val title = stringResource(if (kind == 1) R.string.consent_privacy_title else R.string.consent_terms_title)
    val bodyMap = if (kind == 1) PRIVACY_TEXT else TERMS_TEXT
    val body = bodyMap[currentAppLanguage()] ?: bodyMap[AppLanguage.ZH]
    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(title, onBack = onBack, trailing = { KawaiiTag("v1.0", tone = WaTone.Neutral) })
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .background(c.container, RoundedCornerShape(20.dp))
                    .border(2.dp, c.ink, RoundedCornerShape(20.dp))
                    .padding(14.dp)
                    .testTag("legalBody"),
            ) {
                Text(body ?: "", style = WaType.caption, color = c.textPrimary)
                Spacer(Modifier.height(16.dp))
            }
            Spacer(Modifier.height(10.dp))
            KawaiiButton(stringResource(R.string.consent_read_done), onBack, modifier = Modifier.fillMaxWidth(), height = 50.dp)
            Spacer(Modifier.height(10.dp))
        }
    }
}

private val PRIVACY_TEXT: Map<AppLanguage, String> = mapOf(
    AppLanguage.ZH to """《小新假名大冒险 · 儿童隐私政策》
生效日期：2026-12-22　版本：v1.0

一、我们是谁
本应用是一款面向 4–10 岁儿童的日语五十音启蒙学习工具，由应用开发者（以下称“我们”）提供。我们深知儿童个人信息保护的重要性，遵循《中华人民共和国个人信息保护法》《未成年人保护法》《儿童个人信息网络保护规定》等法律法规。

二、我们收集什么
本应用不注册账号、不要求登录、不接入网络服务，不收集任何可识别个人身份的信息：
1. 不收集姓名、手机号、邮箱、地址、位置、照片、通讯录、设备标识符。
2. 不调用麦克风：发音全部为安装包内置的离线音频。
3. 不接入第三方广告、统计、推送、社交 SDK。

三、学习数据保存在哪里
学习进度、答题记录、剧集观看进度、设置项，仅保存在本机应用私有数据库（SQLite）中，用于展示学习报告与安排复习。卸载应用或使用「家长设置 → 清空全部学习数据」即彻底删除，不会传输到任何服务器。

四、监护人权利
1. 知情权：首次启动时向监护人完整告知本政策，并需勾选同意后方可使用。
2. 拒绝权：不同意可退出应用，不影响其他功能。
3. 查询与删除权：可在「家长设置」中查看数据统计、清空全部数据。
4. 「家长报告」「家长设置」需要家长验证（算术题）后方可进入。

五、开源与免费
本应用为开源软件（GNU GPL v3.0 + 禁止商用声明），全部 46 集小剧场、五十音图、书写练习、小游戏与家长报告均免费提供，没有会员、没有内购、没有广告，也不会向儿童推送任何付费内容。

六、政策更新与联系方式
本政策如有更新，将在应用内以显著方式提示。如有疑问或投诉，可通过应用商店页面的开发者联系方式与我们联系。

七、关键词说明
离线运行 / 无账号 / 无广告 / 无第三方 SDK / 数据仅本地存储。""",

    AppLanguage.EN to """《Shin-chan Kana Adventure · Children's Privacy Policy》
Effective: 2026-12-22  Version: v1.0

1. Who We Are
This app is a Japanese kana learning tool for children aged 4–10, provided by the developer. We take the protection of children's personal information seriously and comply with the applicable personal information protection and juvenile protection laws and regulations.

2. What We Collect
The app has no account, no login, and no network service, and collects no personally identifiable information:
1. We do not collect name, phone number, email, address, location, photos, contacts, or device identifiers.
2. We do not use the microphone: all pronunciation audio is bundled offline in the app.
3. We do not integrate third-party ads, analytics, push, or social SDKs.

3. Where Learning Data Is Stored
Progress, answers, episode views, and settings are stored only in this device's private local database (SQLite), to show learning reports and schedule review. They are fully deleted when you uninstall the app or choose "Clear all learning data" in Parent Settings; nothing is sent to any server.

4. Guardian Rights
1. Right to know: this policy is fully shown to the guardian on first launch; the app can be used only after agreeing.
2. Right to refuse: declining exits the app and does not affect other functions.
3. Right to access and delete: view statistics and clear all data in Parent Settings.
4. Parent Report and Parent Settings require a parent-verification arithmetic question before entry.

5. Open Source and Free
This app is open source software (GNU GPL v3.0 + no-commercial-use notice). All 46 episodes, kana charts, writing practice, mini-games, and parent reports are provided free: no membership, no in-app purchase, no ads, and no paid content pushed to children.

6. Policy Updates and Contact
If this policy changes, we will show a clear notice in the app. For questions or complaints, contact the developer through the app store listing.

7. Key Terms
Offline / no account / no ads / no third-party SDK / data stored locally only.""",

    AppLanguage.ZH_TW to """《小新假名大冒險 · 兒童隱私政策》
生效日期：2026-12-22　版本：v1.0

一、我們是誰
本應用程式是一款面向 4–10 歲兒童的日語五十音啟蒙學習工具，由應用開發者（以下稱「我們」）提供。我們重視兒童個人資訊保護，遵循個人資料保護、兒童及少年福利與權益保障等相關法規。

二、我們收集什麼
本應用程式不註冊帳號、不要求登入、不連接網路服務，不收集任何可識別個人身份的資訊：
1. 不收集姓名、手機號碼、電子郵件、地址、位置、照片、通訊錄、設備識別碼。
2. 不呼叫麥克風：發音全部為安裝包內建的離線音訊。
3. 不接入第三方廣告、統計、推送、社交 SDK。

三、學習資料保存在哪裡
學習進度、答題記錄、劇集觀看進度、設定項，僅保存在本機應用程式私有資料庫（SQLite），用於顯示學習報告與安排複習。解除安裝應用程式，或在「家長設定 → 清空全部學習資料」後即徹底刪除，不會傳送到任何伺服器。

四、監護人權利
1. 知情權：首次啟動時向監護人完整告知本政策，勾選同意後方可使用。
2. 拒絕權：不同意可退出應用程式，不影響其他功能。
3. 查詢與刪除權：可在「家長設定」中檢視資料統計、清空全部資料。
4. 「家長報告」「家長設定」需通過家長驗證（算術題）後方可進入。

五、開源與免費
本應用程式為開源軟體（GNU GPL v3.0 + 禁止商用聲明），全部 46 集小劇場、五十音圖、書寫練習、小遊戲與家長報告均免費提供，沒有會員、沒有內購、沒有廣告，也不會向兒童推送任何付費內容。

六、政策更新與聯絡方式
本政策如有更新，將在應用程式內以顯著方式提示。如有疑問或申訴，可透過應用程式商店頁面的開發者聯絡方式與我們聯繫。

七、關鍵詞說明
離線執行 / 無帳號 / 無廣告 / 無第三方 SDK / 資料僅本地儲存。""",

    AppLanguage.JA to """『しんちゃんの かな だいぼうけん · お子さま向けプライバシーポリシー』
発効日：2026-12-22　バージョン：v1.0

一、私たちについて
このアプリは 4–10 歳のお子さま向け日本語五十音の学習アプリで、アプリ開発者（以下「私たち」）が提供します。お子さまの個人情報保護を重視し、個人情報保護および未成年保護に関する法令に従います。

二、収集する情報
このアプリはアカウント登録・ログイン・ネットワーク接続を行わず、個人を特定できる情報を一切収集しません。
1. お名前、電話番号、メールアドレス、住所、位置情報、写真、連絡先、端末識別子を収集しません。
2. マイクは使用しません。発音の音声はすべてアプリ内蔵のオフライン音声です。
3. 第三者広告・分析・プッシュ・ソーシャル SDK は組み込んでいません。

三、学習データの保存場所
学習の進捗、解答記録、話の視聴履歴、設定は、この端末のプライベートなローカルデータベース（SQLite）にのみ保存され、学習レポートと復習のスケジュールに使われます。アプリをアンインストールするか、「保護者設定 → 学習データを一括削除」を選ぶと完全に削除され、どのサーバーにも送信されません。

四、保護者の権利
1. 知る権利：初回起動時に本ポリシーを保護者に説明し、同意のチェックをいただいてからご利用いただけます。
2. 拒否する権利：同意しない場合はアプリを終了でき、他の機能には影響しません。
3. 閲覧・削除の権利：「保護者設定」で統計の閲覧やデータの一括削除ができます。
4. 「保護者レポート」「保護者設定」に入るには、保護者確認（計算問題）が必要です。

五、オープンソースと無料提供
このアプリはオープンソースソフトウェア（GNU GPL v3.0 + 商用利用禁止の声明）です。全 46 話のシアター、五十音図、書き取り練習、ミニゲーム、保護者レポートはすべて無料で提供します。会員課金・アプリ内課金・広告はなく、有料コンテンツをお子さまに推送することもありません。

六、ポリシーの更新と連絡先
本ポリシーを更新する場合はアプリ内で分かりやすくお知らせします。ご質問やご相談は、アプリストアの開発者連絡先までご連絡ください。

七、キーワード
オフライン / アカウント不要 / 広告なし / 第三者 SDK なし / データはローカルのみ保存。""",
)

private val TERMS_TEXT: Map<AppLanguage, String> = mapOf(
    AppLanguage.ZH to """《小新假名大冒险 · 用户协议》
生效日期：2026-12-22　版本：v1.0

一、服务内容
本应用为开源免费的儿童日语五十音学习软件，提供五十音认读、书写练习、记忆曲线复习、小游戏与假名小剧场《蜡笔小新 · 假名小剧场》等学习内容。

二、使用许可
1. 我们授予监护人及儿童用户在个人设备上安装、使用本应用的有限、非排他、不可转让的许可。
2. 应用内台词、分集剧情、插画、音频等均为本项目原创内容。

三、开源许可与免费使用
1. 本应用以 GNU GPL v3.0 + 禁止商用声明开源：可免费学习、修改与分发，但不得用于商业用途；分发修改后的作品（含 Fork）须公开源代码并以相同许可发布。
2. 应用不提供任何付费内容或内购项目，全部功能永久免费。

四、免责与限制
应用内容为启蒙学习辅助，不承诺任何考试或学习结果；因设备、系统差异导致的问题，我们会尽力修复。

五、协议变更
我们可能根据法律法规或产品调整更新本协议，更新后将在应用内提示。""",

    AppLanguage.EN to """《Shin-chan Kana Adventure · User Agreement》
Effective: 2026-12-22  Version: v1.0

1. Service
This free, open-source children's Japanese kana app provides kana recognition, writing practice, spaced-repetition review, mini-games, and the kana cartoon theater.

2. License
1. We grant the guardian and child user a limited, non-exclusive, non-transferable license to install and use the app on personal devices.
2. Lines, episode plots, illustrations, and audio are original content of this project.

3. Open Source and Free Use
1. The app is released under GNU GPL v3.0 + a no-commercial-use notice: it may be studied, modified, and redistributed freely, but not used for commercial purposes; distributing modified works (including Forks) requires publishing the source under the same license.
2. The app provides no paid content or in-app purchase; all features are free permanently.

4. Disclaimer and Limits
The app is a learning aid; no exam or learning result is promised. Issues caused by device or system differences will be fixed to the best of our ability.

5. Changes to This Agreement
We may update this agreement for legal or product reasons, and will notify you in the app after changes.""",

    AppLanguage.ZH_TW to """《小新假名大冒險 · 使用者協議》
生效日期：2026-12-22　版本：v1.0

一、服務內容
本應用程式為開源免費的兒童日語五十音學習軟體，提供五十音認讀、書寫練習、記憶曲線複習、小遊戲與假名小劇場等學習內容。

二、使用許可
1. 我們授予監護人及兒童使用者在個人裝置上安裝、使用本應用程式的有限、非排他、不可轉讓許可。
2. 應用程式台詞、分集劇情、插畫、音訊等均為本專案原創內容。

三、開源許可與免費使用
1. 本應用程式以 GNU GPL v3.0 + 禁止商用聲明開源：可免費學習、修改與散發，但不得用於商業用途；散發修改後的作品（含 Fork）須公開原始碼並以相同許可發布。
2. 應用程式不提供任何付費內容或內購項目，全部功能永久免費。

四、免責與限制
應用程式內容為啟蒙學習輔助，不承諾任何考試或學習結果；因裝置、系統差異導致的問題，我們會盡力修復。

五、協議變更
我們可能依法規或產品調整更新本協議，更新後將在應用程式內提示。""",

    AppLanguage.JA to """『しんちゃんの かな だいぼうけん · 利用規約』
発効日：2026-12-22　バージョン：v1.0

一、サービス内容
このアプリはオープンソース・無料のお子さま向け日本語五十音学習アプリで、五十音の認読、書き取り練習、記憶曲線による復習、ミニゲーム、かなシアターを提供します。

二、利用許諾
1. 保護者とお子さまは、個人の端末で本アプリをインストール・使用する限られた、非独占的、譲渡不可の許諾を受けます。
2. アプリのセリフ、各話の筋、イラスト、音声は本プロジェクトのオリジナルコンテンツです。

三、オープンソースと無料利用
1. 本アプリは GNU GPL v3.0 + 商用利用禁止の声明のもと公開されています。学習・改変・再配布は自由ですが、商用利用は禁止します。改変した作品（Fork を含む）を配布する場合は、ソースを公開し同じライセンスで公開してください。
2. 有料コンテンツやアプリ内課金はなく、すべての機能は永久に無料です。

四、免責と制限
アプリは学習の補助であり、試験や学習成果を保証するものではありません。端末やシステムの違いによる問題は、可能な限り修正します。

五、規約の変更
法令や製品の調整により本規約を更新することがあります。更新後はアプリ内でお知らせします。""",
)
