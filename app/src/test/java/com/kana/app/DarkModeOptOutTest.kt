package com.kana.app

import android.os.Build
import android.util.TypedValue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.5 真机回归门禁：儿童界面固定浅色「和かわ」主题，必须显式关闭系统强制深色（force dark）。
 *
 * 事故背景（Redmi Note 8 Pro / MIUI 12.5 / Android 11，系统深色模式开启，真机实测 + framework 反汇编）：
 * - 整屏被压暗约 25%：#2121C0 类偏差来自系统级对比度蒙层 MiuiPaperContrastOverlay（system 设置
 *   dark_mode_contrast_enable 控制），属系统显示设置，不是本 App 的 Force Dark。
 * - 真正的 App 侧缺陷：打地鼠答对进入下一题、翻牌翻开等「动态刷新」的文字被洗成 #F8E0D5 淡粉白。
 *   反汇编 android.view.ViewRootImpl#updateForceDarkMode（MIUI 12 Android 11）：
 *     useAutoDark = isLightTheme && Theme.forceDarkAllowed（缺省取 debug.hwui.force_dark）
 *     ThreadedRenderer.setForceDark(useAutoDark)   // 原生 hwui 级，作用于整窗
 *   旧版本 themes.xml 写 android:forceDarkAllowed=true（"反直觉免疫"的误判）反而打开了这个开关，
 *   新渲染的文字会在 hwui 里被做 LAB 亮度反转（#3B2A22 → #F8E0D5）。
 * - 正确修复：主题 android:forceDarkAllowed=false 让 useAutoDark=false；同时保留 ForceDarkGuard
 *   对视图树（含 Compose 惰性创建的 AndroidComposeView）逐个 setForceDarkAllowed(false)，
 *   兼容 AOSP/其他厂商的逐 View Force Dark。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class DarkModeOptOutTest {

    @Test
    fun theme_and_decorview_disallow_force_dark() {
        // 注意：不能用 .setup()/visible()——主页小新是无限帧动画，Robolectric 的 paused looper
        // 在 idle() 时会因 Choreographer 每帧重排而永不空闲（v0.9 全量单测卡死即此因）。
        // 本用例只检查主题属性与视图树 ForceDark 标记，create() 后窗口/装饰视图已就绪。
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val tv = TypedValue()
        val ok = activity.theme.resolveAttribute(android.R.attr.forceDarkAllowed, tv, true)
        assertTrue("Theme.Kana 未声明 android:forceDarkAllowed", ok)
        // MIUI ViewRootImpl.updateForceDarkMode 用它决定 ThreadedRenderer.setForceDark：必须为 false
        assertTrue("Theme.Kana 必须声明 android:forceDarkAllowed=false，实际 data=${tv.data}", tv.data == 0)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertFalse("decorView 仍允许系统强制深色", activity.window.decorView.isForceDarkAllowed)
        }
        // 逐 View 关闭：整棵视图树（含 ComposeView）都必须 disallow
        fun assertTreeDisabled(v: android.view.View, path: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                assertFalse("$path 仍允许强制深色", v.isForceDarkAllowed)
            }
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) assertTreeDisabled(v.getChildAt(i), "$path/$i")
            }
        }
        assertTreeDisabled(activity.window.decorView, "decorView")

        // 主题本身也不是 DayNight（避免系统夜间模式改窗口底色）
        val name = activity.resources.getResourceEntryName(activity.applicationInfo.theme)
        assertTrue("窗口主题异常：$name", name.contains("Kana"))
    }
}
