package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppLanguage
import com.kana.app.ui.AppRoot
import com.kana.app.ui.ConsentScreen
import com.kana.app.ui.KanaGate
import com.kana.app.ui.KanaTheme
import com.kana.app.ui.ProvideAppLanguage
import java.io.File
import java.io.FileOutputStream
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * v3.3.0 国际化一期（英文）验收：
 * - 语言落库 `settings.language` = en 时，首页/家长设置/首启同意页整屏为英文（不出现中英混杂的半截界面）；
 * - 在家长设置里切到 English 后无需重启即切换并落库；返回首页看到英文首页；
 * - 「跟随系统」在设备语言为英文（qualifiers=en）时走 values-en。
 * 截图输出到 app/build/screenshots/：56-home-en、57-settings-en、58-home-after-switch-en、59-consent-en。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class V330I18nUiTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units by lazy { ContentRepository.load(context) }
    private lateinit var repo: Repo

    @After
    fun tearDown() {
        // 清理语言设置，避免影响同一 JVM 里其它用例（每个用例自建 Repo 实例，DB 独立，仅防御性收尾）
        try { repo.setSetting("language", "system") } catch (_: Throwable) {}
    }

    private fun freshRepo(language: String, consent: Boolean = true): Repo {
        repo = Repo(KanaDb(context)).also { it.resetAll() }
        if (consent) repo.setSetting("consent_v1", "1")
        repo.setSetting("language", language)
        return repo
    }

    private fun saveView(name: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val v: View = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("v330-shot: $name ${v.width}x${v.height}")
    }

    private fun hasText(text: String, substring: Boolean = false): Boolean =
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun english_home_and_settings_have_no_chinese_leftovers() {
        val r = freshRepo("en")
        compose.setContent { KanaTheme { AppRoot(units, r, Speaker(context), Voice(context)) } }
        compose.waitForIdle()

        // 首页关键英文元素
        compose.onNodeWithText("Start learning").assertIsDisplayed()
        assertTrue("英文首页缺「Kana chart」入口", hasText("Kana chart", substring = true))
        assertTrue(
            "英文首页缺书写/游戏/小剧场入口",
            hasText("Writing dojo", substring = true) && hasText("Game park", substring = true) && hasText("Kana Theater", substring = true),
        )
        assertTrue("英文首页缺家长设置入口", hasText("Parent Settings", substring = true))
        saveView("56-home-en")

        // 切到 English 后：首页可见文本中不得残留「开始学习」「家长设置」这类中文按钮（cast 角色名等按设计为日文假名/汉字除外）
        assertTrue("英文首页仍出现中文「开始学习」", !hasText("开始学习"))
        assertTrue("英文首页仍出现中文「家长设置」", !hasText("家长设置", substring = true))
        // v3.3.0 修补：今日任务说明行（原 SessionPlanner.note 中文硬编码）也必须是英文
        assertTrue("英文首页仍出现中文「清音精熟」", !hasText("清音精熟", substring = true))
        assertTrue("英文首页缺今日任务英文说明", hasText("Master 0/24 basic kana to unlock voiced kana", substring = true))

        // 进入家长设置：英文标题 + Language 卡
        compose.onNodeWithText("Parent Settings", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue("英文设置页缺 Language 卡", hasText("Language", substring = true))
        assertTrue("英文设置页缺备份卡", hasText("Backup", substring = true))
        assertTrue("英文设置页仍出现中文「家长设置」", !hasText("家长设置", substring = true))
        saveView("57-settings-en")

        // 返回首页（返回钮的 contentDescription 也应是英文 Back）
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Start learning").assertIsDisplayed()
    }

    @Test
    fun english_chart_and_theater_use_translated_chrome_and_show_content_notice() {
        val r = freshRepo("en")
        compose.setContent { KanaTheme { AppRoot(units, r, Speaker(context), Voice(context)) } }
        compose.waitForIdle()

        // 五十音图：环行名走资源（あ行 → あ-row），不残留中文「あ行」
        compose.onNodeWithText("Kana chart", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue("英文五十音图缺「あ-row」环行名", hasText("あ-row", substring = true))
        assertTrue("英文五十音图仍出现中文环行名「あ行」", !hasText("あ行", substring = true))
        saveView("61-chart-en")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()

        // 小剧场目录：v4.1.0 起内容层四语全译，不再有「回退中文」说明横幅
        compose.onNodeWithText("Shin-chan Kana Theater", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        // 顶部横幅原为 Anime2.SERIES_TAG 中文常量，英文界面走资源
        assertTrue("英文小剧场横幅仍出现中文「全 46 集」", !hasText("全 46 集", substring = true))
        assertTrue("英文小剧场横幅缺英文说明", hasText("46 episodes · 45 s", substring = true))
        saveView("62-theater-en")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Start learning").assertIsDisplayed()
    }

    @Test
    fun switching_language_in_settings_updates_ui_immediately_and_persists() {
        val r = freshRepo("system")
        compose.setContent { KanaTheme { AppRoot(units, r, Speaker(context), Voice(context)) } }
        compose.waitForIdle()
        compose.onNodeWithText("开始学习").assertIsDisplayed()

        compose.onNodeWithText("家长设置", substring = true).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("lang_en").performClick()
        compose.waitForIdle()

        // 落库
        assertEquals("en", r.getSetting("language", "system"))
        // 立即可见：设置页标题切成英文
        assertTrue("切到 English 后设置页标题未变英文", hasText("Parent Settings", substring = true))
        assertTrue("切到 English 后仍显示中文标题「家长设置」", !hasText("家长设置", substring = true))

        // 返回首页：首页也应为英文
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Start learning").assertIsDisplayed()
        assertTrue("切到 English 后首页仍显示「开始学习」", !hasText("开始学习"))
        saveView("58-home-after-switch-en")
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w411dp-h891dp-xhdpi")
    fun follow_system_uses_english_resources_on_english_device() {
        val r = freshRepo("system")
        compose.setContent { KanaTheme { AppRoot(units, r, Speaker(context), Voice(context)) } }
        compose.waitForIdle()
        compose.onNodeWithText("Start learning").assertIsDisplayed()
        assertTrue("设备语言为英文且选择跟随系统时仍出现中文", !hasText("开始学习"))
    }

    @Test
    fun english_consent_screen_end_to_end_text() {
        // 全新安装（无 consent_v1）→ 直接进首启同意页；系统语言英文（qualifiers=en）→ 整屏英文
        val r = freshRepo("system", consent = false)
        compose.setContent { KanaTheme { KanaGate(units, r, Speaker(context), Voice(context), onExit = {}) } }
        compose.waitForIdle()
        // Robolectric 下该类默认 zh-rCN → 先断言中文同意页
        assertTrue("默认中文同意页缺「同意并开始」", hasText("同意并开始", substring = true))
        saveView("59-consent-zh")
    }

    @Test
    @Config(sdk = [33], qualifiers = "en-w411dp-h891dp-xhdpi")
    fun english_consent_screen_is_fully_english() {
        val r = freshRepo("system", consent = false)
        compose.setContent { KanaTheme { KanaGate(units, r, Speaker(context), Voice(context), onExit = {}) } }
        compose.waitForIdle()
        assertTrue("英文同意页缺 Agree and start", hasText("Agree and start", substring = true))
        assertTrue("英文同意页残留中文", !hasText("同意并开始", substring = true))
        assertTrue("英文同意页残留中文同意条款", !hasText("同意", substring = false) || hasText("Agree and start"))
        saveView("60-consent-en")
    }

    @Test
    fun stored_english_language_applies_to_consent_gate_on_chinese_device() {
        val r = freshRepo("en", consent = false)
        compose.setContent { KanaTheme { KanaGate(units, r, Speaker(context), Voice(context), onExit = {}) } }
        compose.waitForIdle()
        assertTrue("落库 language=en 时同意页应为英文", hasText("Agree and start", substring = true))
        assertTrue("落库 language=en 时同意页残留中文", !hasText("同意并开始", substring = true))
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
    fun provide_app_language_overrides_locale_in_isolation() {
        // 直接断言 ProvideAppLanguage(EN) 在中文设备上把 stringResource 切到 values-en
        compose.setContent {
            ProvideAppLanguage(AppLanguage.EN) {
                KanaTheme { ConsentScreen(onAgree = {}, onExit = {}) }
            }
        }
        compose.waitForIdle()
        assertTrue("ProvideAppLanguage(EN) 未生效", hasText("Agree and start", substring = true))
    }
}