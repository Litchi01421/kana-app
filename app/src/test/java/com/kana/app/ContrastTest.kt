package com.kana.app

import androidx.compose.ui.graphics.Color
import com.kana.app.ui.Contrast
import com.kana.app.ui.KawaiiPalette
import com.kana.app.ui.KawaiiPalettes
import org.junit.Test

/**
 * 颜色对比度门禁（WCAG 2.1 AA）。
 *
 * 背景：v1 在深色模式下出现「暗底暗字」（强调色直接当文字色，对比度跌到 1.8~2.3:1）。
 * v2 起对每个令牌配对做硬约束，v3（「和かわ」日系卡通风）保留全部既有阈值，并新增三对
 * 辅助色令牌（sky/sun 的浅底+深字）与「昼・和纸」新色板的校验——改色必须先过硬指标。
 *
 * 阈值：
 * - 正文/次要/占位文字对背景 ≥ 4.5:1
 * - 主文字对容器 ≥ 7:1（AAA 级，儿童阅读更稳）
 * - 品牌实心按钮文字 ≥ 4.5:1
 * - 星级等装饰性大字形 ≥ 3.0:1
 */
class ContrastTest {

    private fun check(p: KawaiiPalette, name: String, fg: Color, bg: Color, min: Double) {
        val r = Contrast.ratio(fg, bg)
        assert(r >= min) { "$name 对比度 ${"%.2f".format(r)}:1 < 要求 ${min}:1" }
    }

    private fun audit(p: KawaiiPalette) {
        val mode = if (p.isDark) "night" else "day"
        check(p, "$mode textPrimary/container", p.textPrimary, p.container, 7.0)
        check(p, "$mode textPrimary/page", p.textPrimary, p.page, 7.0)
        check(p, "$mode textPrimary/containerAlt", p.textPrimary, p.containerAlt, 7.0)
        check(p, "$mode textSecondary/container", p.textSecondary, p.container, 4.5)
        check(p, "$mode textSecondary/page", p.textSecondary, p.page, 4.5)
        check(p, "$mode textPlaceholder/container", p.textPlaceholder, p.container, 4.5)
        check(p, "$mode brandText/brandLight", p.brandText, p.brandLight, 4.5)
        check(p, "$mode successText/successLight", p.successText, p.successLight, 4.5)
        check(p, "$mode warningText/warningLight", p.warningText, p.warningLight, 4.5)
        check(p, "$mode errorText/errorLight", p.errorText, p.errorLight, 4.5)
        check(p, "$mode onBrand/brand", p.onBrand, p.brand, 4.5)
        check(p, "$mode border/container (分隔可见)", p.border, p.container, 1.15)
        // 装饰性：星级字形 ≥ 3:1（大字号/图形允许 3:1）
        check(p, "$mode warning star/container", p.warning, p.container, 3.0)
        // v3 新增的晴空 / 山吹成对令牌（标签、次按钮、统计卡）
        check(p, "$mode skyText/skyLight", p.skyText, p.skyLight, 4.5)
        check(p, "$mode sunText/sunLight", p.sunText, p.sunLight, 4.5)
        // 自定义按钮按下态与「粉→黄」渐变贴纸卡上的主文字
        check(p, "$mode onBrand/brandPressed", p.onBrand, p.brandPressed, 4.5)
        check(p, "$mode textPrimary/brandLight", p.textPrimary, p.brandLight, 7.0)
        check(p, "$mode textPrimary/sunLight", p.textPrimary, p.sunLight, 7.0)
    }

    @Test
    fun day_palette_meets_wcag_aa() = audit(KawaiiPalettes.day)

    @Test
    fun night_palette_meets_wcag_aa() = audit(KawaiiPalettes.night)

    @Test
    fun contrast_formula_matches_wcag_reference() {
        // WCAG 参考值：黑/白 = 21:1，#767676/白 ≈ 4.54:1
        val blackWhite = Contrast.ratio(Color.Black, Color.White)
        assert(kotlin.math.abs(blackWhite - 21.0) < 0.2) { "黑白对比度应为 21:1，实为 $blackWhite" }
        val gray = Contrast.ratio(Color(0xFF767676), Color.White)
        assert(gray >= 4.5) { "标准灰 #767676 对白应 ≥4.5:1，实为 $gray" }
    }

    @Test
    fun dark_is_not_black_on_black_regression() {
        // 复现 v1 事故：深色卡面 #272B34 上写 #3F7B33 / #3B87B5
        val oldCard = Color(0xFF272B34)
        val v1Green = Color(0xFF3F7B33)
        val v1Blue = Color(0xFF3B87B5)
        val v1GreenRatio = Contrast.ratio(v1Green, oldCard)
        val v1BlueRatio = Contrast.ratio(v1Blue, oldCard)
        assert(v1GreenRatio < 3.0) { "v1 绿字在深色卡上应低于 3:1，实为 $v1GreenRatio" }
        assert(v1BlueRatio < 4.5) { "v1 蓝字在深色卡上应不达 AA，实为 $v1BlueRatio" }
        // v3 同位置：successText / brandText 必须 ≥ 4.5:1，且比 v1 至少提升 2 倍
        val newGreen = Contrast.ratio(KawaiiPalettes.night.successText, KawaiiPalettes.night.container)
        val newBlue = Contrast.ratio(KawaiiPalettes.night.brandText, KawaiiPalettes.night.container)
        assert(newGreen >= 4.5) { "v3 成功色文字对比度 $newGreen 不足 4.5:1" }
        assert(newBlue >= 4.5) { "v3 品牌色文字对比度 $newBlue 不足 4.5:1" }
        assert(newGreen >= v1GreenRatio * 2) { "v3 绿字应至少比 v1 提升一倍" }
        assert(newBlue >= v1BlueRatio * 2) { "v3 蓝字应至少比 v1 提升一倍" }
    }

    @Test
    fun kawaii_palette_is_warm_and_not_tdesign_business_blue() {
        // 日系卡通「昼・和纸」的定型约束：奶油底、樱花粉主色，不能退回 TDesign 品牌蓝
        val day = KawaiiPalettes.day
        assert(day.page == Color(0xFFFFF6E9)) { "昼主题底色应为奶油和纸 #FFF6E9" }
        // v1.0：主色固定为小新红 #D8352B（蜡笔小新红 T 恤），且白字对比度必须达 AA
        assert(day.brand == Color(0xFFD8352B)) { "主色应为小新红 #D8352B" }
        assert(day.container != Color(0xFF0052D9)) { "不得残留 TDesign 蓝作为卡面" }
        val brandWithWhite = Contrast.ratio(day.brand, day.onBrand)
        assert(brandWithWhite >= 4.5) { "小新红按钮上的白字对比度 $brandWithWhite 不足 4.5:1" }
        assert(!day.isDark && KawaiiPalettes.night.isDark) { "day/night 标记异常" }
    }
}