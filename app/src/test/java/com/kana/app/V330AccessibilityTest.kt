package com.kana.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.AppRoot
import com.kana.app.ui.KanaTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * v3.3.0 可及性 / 多形态适配（G12）：同一套「走查」在四种形态下跑主要页面
 * （首页 → 学习 → 书写 → 五十音图 → 小剧场 → 游戏 → 设置 → 家长报告），每个页面：
 * 1) 关键按钮 / 标题「可见」（isDisplayed，不是仅存在于树里）；
 * 2) 所有可点击节点高度与宽度 ≥ 44dp（儿童手指 / TalkBack 触达下限；Material 最小 48dp，留 4dp 容差）；
 * 3) 除纯文本可点节点外，图标按钮与开关必须有 contentDescription（读屏可读）。
 * 四种形态：基线 411×891dp、sw600dp 平板 800×1280dp、横屏 891×411dp（land）、字号 200%（fontScale=2.0）。
 * 截图输出到 app/build/screenshots/v330-a11y/<形态>-<页面>.png。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class V330AccessibilityTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val units by lazy { ContentRepository.load(context) }
    private var currentTag: String = "base"
    private val report = StringBuilder()

    // ------------------------------------------------------------ helpers

    private fun saveShot(screen: String) {
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        val v: View = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        v.draw(Canvas(bmp))
        val dir = File("build/screenshots/v330-a11y").apply { mkdirs() }
        FileOutputStream(File(dir, "${currentTag}-$screen.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun anyExists(text: String, substring: Boolean = true): Boolean =
        compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()

    private fun anyDesc(desc: String): Boolean =
        compose.onAllNodesWithContentDescription(desc, substring = true).fetchSemanticsNodes().isNotEmpty()

    /** 关键文案必须真实可见（isDisplayed：在视口内、未被裁成 0 高） */
    private fun expectVisible(text: String, substring: Boolean = true) {
        val nodes = compose.onAllNodesWithText(text, substring = substring).fetchSemanticsNodes()
        assertTrue("[$currentTag] 找不到关键文案「$text」", nodes.isNotEmpty())
        val node = compose.onAllNodesWithText(text, substring = substring).onFirst()
        // 首屏之外的关键入口：先滚动到视口内再断言「真实可见」（能滚达 ≠ 可以直接 assume 在视口里）
        val shown = runCatching { node.assertIsDisplayed() }
        if (shown.isFailure) {
            node.performScrollTo()
            node.assertIsDisplayed()
        }
    }

    private fun expectDescVisible(desc: String) {
        val nodes = compose.onAllNodesWithContentDescription(desc, substring = true).fetchSemanticsNodes()
        assertTrue("[$currentTag] 找不到内容描述「$desc」", nodes.isNotEmpty())
        val node = compose.onAllNodesWithContentDescription(desc, substring = true).onFirst()
        val shown = runCatching { node.assertIsDisplayed() }
        if (shown.isFailure) {
            node.performScrollTo()
            node.assertIsDisplayed()
        }
    }

    /** 收集当前屏全部可点击节点 */
    private fun clickableNodes() = compose.onAllNodes(
        SemanticsMatcher("clickable") { it.config.contains(SemanticsActions.OnClick) },
    ).fetchSemanticsNodes()

    /** 硬断言：可点击节点 ≥ 44dp（高、宽），且不存在既无文本又无 contentDescription 的「哑」节点 */
    private fun checkScreen(screen: String) {
        compose.waitForIdle()
        val dm = compose.activity.resources.displayMetrics
        val d = dm.density
        val nodes = clickableNodes()
        assertTrue("[$currentTag/$screen] 没有可点击节点", nodes.isNotEmpty())
        val small = nodes.filter { it.size.height / d < 44f || it.size.width / d < 44f }
            .map { "${it.size.width / d}x${it.size.height / d}dp text=<${it.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text }.orEmpty()}>" }
        assertTrue("[$currentTag/$screen] 存在 < 44dp 的可点击节点：$small", small.isEmpty())
        val mute = nodes.filter {
            it.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty() &&
                it.config.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty()
        }
        assertTrue("[$currentTag/$screen] 有 ${mute.size} 个可点击节点既无文本也无 contentDescription（读屏不可读）", mute.isEmpty())
        val minH = nodes.minOf { it.size.height / d }
        val minW = nodes.minOf { it.size.width / d }
        report.append("[$currentTag/$screen] clickables=${nodes.size} minH=%.1fdp minW=%.1fdp".format(minH, minW)).append('\n')
    }

    /** 进入一个 v3.7+ N5 内容屏：入口可点、标题可见、返回钮可读、触控 ≥44dp，再返回首页。 */
    private fun visitN5Screen(entryTag: String, title: String, screen: String) {
        compose.onNodeWithTag(entryTag).performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible(title, substring = true)
        expectDescVisible("返回")
        checkScreen(screen)
        saveShot("n5-$screen")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
    }

    private fun boot(repo: Repo) {
        repo.setSetting("consent_v1", "1")
        compose.setContent { KanaTheme { AppRoot(units, repo, Speaker(context), Voice(context)) } }
        compose.waitForIdle()
    }

    private fun answerGate() {
        val q = compose.onNodeWithTag("parentQuestion").fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: ""
        val m = Regex("(\\d+)\\s*×\\s*(\\d+)").find(q) ?: error("[$currentTag] 家长验证题面解析失败：$q")
        compose.onNodeWithTag("parentAnswer").performTextInput((m.groupValues[1].toInt() * m.groupValues[2].toInt()).toString())
        compose.onNodeWithTag("parentConfirm").performClick()
        compose.waitForIdle()
    }

    // ------------------------------------------------------------ 核心走查

    private fun runTour(tag: String) {
        currentTag = tag
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        boot(repo)
        val dm = compose.activity.resources.displayMetrics
        val d = dm.density
        report.append("== $tag: ${dm.widthPixels / d}×${dm.heightPixels / d}dp density=${d} fontScale=${compose.activity.resources.configuration.fontScale}\n")

        // 1) 首页：主 CTA 可见 + 入口齐全 + 触达自检
        expectVisible("开始学习", substring = false)
        expectVisible("五十音图", substring = false)
        expectVisible("书写练习", substring = false)
        expectVisible("小游戏乐园", substring = false)
        expectVisible("蜡笔小新小剧场", substring = false)
        expectVisible("家长设置", substring = false)
        expectDescVisible("设置")
        checkScreen("home")
        saveShot("1-home")

        // 2) 学习（认读卡）
        compose.onNodeWithText("开始学习").performScrollTo().performClick()
        compose.waitForIdle()
        expectDescVisible("返回")
        assertTrue("[$tag] 学习页缺题干「它读什么？」", anyExists("它读什么？"))
        assertTrue("[$tag] 学习页缺发音按钮（读屏内容描述「发音」）", anyDesc("发音"))
        checkScreen("session")
        saveShot("2-session")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        expectVisible("开始学习", substring = false)

        // 3) 书写练习
        compose.onNodeWithText("书写练习").performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible("完成", substring = false)
        expectVisible("重写", substring = false)
        expectDescVisible("返回")
        checkScreen("write")
        saveShot("3-write")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 4) 五十音图
        compose.onNodeWithText("五十音图").performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible("平假名")
        expectDescVisible("返回")
        checkScreen("chart")
        saveShot("4-chart")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 5) 小剧场目录
        compose.onNodeWithText("蜡笔小新小剧场").performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible("自动播放")
        expectDescVisible("返回")
        checkScreen("theater")
        saveShot("5-theater")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 6) 小游戏乐园
        compose.onNodeWithText("小游戏乐园").performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible("小新打地鼠", substring = false)
        expectDescVisible("返回")
        checkScreen("games")
        saveShot("6-games")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()

        // 6b) v3.7+ N5 内容屏：单词卡 / 听写假名 / 短句卡 / 汉字笔顺（四形态同走查）
        visitN5Screen("entry_words", "N5 单词", "words")
        visitN5Screen("entry_dictate", "听写假名", "dictate")
        visitN5Screen("entry_sentence", "N5 短句", "sentence")
        visitN5Screen("entry_kanji", "N5 汉字", "kanji")

        // 7) 家长设置（语言芯片 / 开关 / 备份 / 清空）
        compose.onNodeWithText("家长设置").performScrollTo().performClick()
        compose.waitForIdle()
        expectVisible("跟随系统", substring = false)
        expectVisible("繁體中文", substring = false)
        expectVisible("日本語", substring = false)
        expectDescVisible("返回")
        checkScreen("settings")
        saveShot("7-settings")

        // 8) 家长报告（先过家长验证闸门）
        compose.onNodeWithTag("settingsParentReport").performScrollTo().performClick()
        compose.waitForIdle()
        answerGate()
        expectVisible("学习总览", substring = false)
        expectVisible("给家长的建议", substring = false)
        expectDescVisible("返回")
        checkScreen("report")
        saveShot("8-report")
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        // 回到家长设置
        expectVisible("跟随系统", substring = false)
    }

    // ------------------------------------------------------------ 四种形态

    @Test
    fun baseline_phone() {
        runTour("base")
        println(report.toString())
    }

    /** TalkBack 主路径：首页 → 学习 → 返回首页，全程只靠「读屏能读到的标签」定位 */
    @Test
    fun talkback_main_path_home_learn_back() {
        val repo = Repo(KanaDb(context)).also { it.resetAll() }
        boot(repo)
        currentTag = "talkback"
        // 首页：主 CTA 是可点击节点且带可读文本
        val cta = compose.onNodeWithText("开始学习")
        cta.assertIsDisplayed()
        val ctaNode = cta.fetchSemanticsNode()
        assertTrue("首页「开始学习」不是可点击节点", ctaNode.config.contains(SemanticsActions.OnClick))
        // 进入学习
        cta.performClick()
        compose.waitForIdle()
        // 学习页：返回按钮只靠 contentDescription「返回」被读屏找到并可点
        val backNodes = compose.onAllNodesWithContentDescription("返回").fetchSemanticsNodes()
        assertTrue("学习页返回按钮缺 contentDescription「返回」", backNodes.isNotEmpty())
        assertTrue("学习页返回按钮不是可点击节点", backNodes.first().config.contains(SemanticsActions.OnClick))
        compose.onNodeWithContentDescription("返回").performClick()
        compose.waitForIdle()
        // 回到首页
        compose.onNodeWithText("开始学习").assertIsDisplayed()
        println("V330-TALKBACK path ok: 首页(开始学习) → 学习(返回) → 首页")
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-sw600dp-w800dp-h1280dp-xhdpi")
    fun tablet_sw600dp() {
        runTour("sw600dp")
        println(report.toString())
    }

    @Test
    @Config(sdk = [33], qualifiers = "zh-rCN-w891dp-h411dp-land-xhdpi")
    fun landscape_phone() {
        runTour("land")
        println(report.toString())
    }

    @Test
    fun font_scale_200_percent() {
        RuntimeEnvironment.setFontScale(2.0f)
        runTour("font200")
        println(report.toString())
    }
}