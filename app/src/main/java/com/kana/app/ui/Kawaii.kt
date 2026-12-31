package com.kana.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow

/**
 * 「和かわ」设计令牌层（v3，日系卡通风，面向 6~10 岁儿童）。
 *
 * 与 v2（TDesign）的关系：v2 解决了「深色下黑底黑字」的可用性底线，但整套是通用企业组件的
 * 灰白蓝配色，没有任何日系卡通与儿童游戏语汇（用户反馈「整体设计都很烂，没有卡通元素寓教于乐」）。
 * v3 保留 v2 的对比度门禁（ContrastTest 全部保留并扩展），重画整张色板与组件语汇：
 *
 * - 浅色（昼・和纸）：奶油和纸底 #FFF6E9、白卡、樱花粉主色 #D2345F（原 TDesign 蓝 #0052D9 退场）、
 *   晴空蓝 / 山吹黄 / 抹茶绿作辅助色，文字统一用可可棕 #3B2A22，贴纸描边 2dp + 底部硬投影 4dp。
 * - 深色（夜・星空）：靛紫夜空 #221C3A，粉色提亮为 #FF8FB3，所有文字仍走成对令牌。
 * - 对比度阈值与 v2 完全一致：正文 ≥7:1，次要/占位/成对强调 ≥4.5:1，装饰星级 ≥3:1。
 */
data class KawaiiPalette(
    val page: Color,
    val container: Color,
    val containerAlt: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textPlaceholder: Color,
    /** 浅色细线（图表网格 / 列表分隔） */
    val border: Color,
    /** 卡通贴纸描边（粗线） */
    val ink: Color,
    val brand: Color,
    val brandPressed: Color,
    val onBrand: Color,
    val brandLight: Color,
    val brandText: Color,
    val sky: Color,
    val skyLight: Color,
    val skyText: Color,
    val sun: Color,
    val sunLight: Color,
    val sunText: Color,
    val success: Color,
    val successLight: Color,
    val successText: Color,
    val warning: Color,
    val warningLight: Color,
    val warningText: Color,
    val error: Color,
    val errorLight: Color,
    val errorText: Color,
    val shadow: Color,
    val isDark: Boolean,
)

object KawaiiPalettes {

    /** 昼・和纸（默认，孩子看到的主题） */
    val day = KawaiiPalette(
        page = Color(0xFFFFF6E9),
        container = Color(0xFFFFFFFF),
        containerAlt = Color(0xFFFFEFD9),
        textPrimary = Color(0xFF3B2A22),
        textSecondary = Color(0xFF6A5142),
        textPlaceholder = Color(0xFF7D6455),
        border = Color(0xFFEBD5BC),
        ink = Color(0xFF3B2A22),
        brand = Color(0xFFD8352B),
        brandPressed = Color(0xFFB0261E),
        onBrand = Color(0xFFFFFFFF),
        brandLight = Color(0xFFFFE3DC),
        brandText = Color(0xFFA82318),
        sky = Color(0xFF2E8FC0),
        skyLight = Color(0xFFE1F3FD),
        skyText = Color(0xFF0B6390),
        sun = Color(0xFFCC7800),
        sunLight = Color(0xFFFFF3D2),
        sunText = Color(0xFF8A5500),
        success = Color(0xFF2F9A67),
        successLight = Color(0xFFDFF5E8),
        successText = Color(0xFF17663F),
        warning = Color(0xFFCC7800),
        warningLight = Color(0xFFFFF0D2),
        warningText = Color(0xFF8A5500),
        error = Color(0xFFD94A45),
        errorLight = Color(0xFFFFE6E3),
        errorText = Color(0xFFA1241F),
        shadow = Color(0x333B2A22),
        isDark = false,
    )

    /** 夜・星空（深色模式，粉色提亮，仍满足全部对比度门禁） */
    val night = KawaiiPalette(
        page = Color(0xFF221C3A),
        container = Color(0xFF302952),
        containerAlt = Color(0xFF3B3364),
        textPrimary = Color(0xFFF7F1FF),
        textSecondary = Color(0xFFCFC2EC),
        textPlaceholder = Color(0xFFA99BCB),
        border = Color(0xFF51467F),
        ink = Color(0xFF15102B),
        brand = Color(0xFFFF8FB3),
        brandPressed = Color(0xFFFFA9C4),
        onBrand = Color(0xFF3A0F21),
        brandLight = Color(0xFF4A2E4A),
        brandText = Color(0xFFFFB6CD),
        sky = Color(0xFF6FC3F0),
        skyLight = Color(0xFF1D3648),
        skyText = Color(0xFF9AD8F8),
        sun = Color(0xFFFFD166),
        sunLight = Color(0xFF3E3420),
        sunText = Color(0xFFFFE0A0),
        success = Color(0xFF5BCB93),
        successLight = Color(0xFF1E3A32),
        successText = Color(0xFF8AE3B8),
        warning = Color(0xFFFFC15E),
        warningLight = Color(0xFF3E3222),
        warningText = Color(0xFFFFD79A),
        error = Color(0xFFFF8A80),
        errorLight = Color(0xFF432529),
        errorText = Color(0xFFFFB4AE),
        shadow = Color(0x66000000),
        isDark = true,
    )
}

val LocalKawaiiPalette = staticCompositionLocalOf { KawaiiPalettes.day }

/** 令牌访问入口：`val c = Wa.c` */
object Wa {
    val c: KawaiiPalette
        @Composable @ReadOnlyComposable get() = LocalKawaiiPalette.current
}

/** 间距 / 圆角 / 尺寸（卡通圆润：按钮 18dp、卡片 24dp、贴纸描边 2dp + 硬投影 4dp） */
object WaSize {
    val gapXs = 4.dp
    val gapSm = 8.dp
    val gapMd = 12.dp
    val gapLg = 16.dp
    val gapXl = 20.dp
    val gapXxl = 28.dp
    val pagePadding = 16.dp
    val radiusTag = 10.dp
    val radiusControl = 18.dp
    val radiusCard = 24.dp
    val radiusSheet = 28.dp
    val stroke = 2.dp
    val shadow = 4.dp

    /** 儿童可用性：触控 ≥48dp，主按钮 56dp */
    val controlHeight = 52.dp
    val primaryHeight = 56.dp
    val minTouch = 48.dp
}

/** 字号阶梯（圆润粗体为主，正文 16sp 起） */
object WaType {
    val display = TextStyle(fontSize = 34.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold)
    val h1 = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.ExtraBold)
    val h2 = TextStyle(fontSize = 21.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold)
    val title = TextStyle(fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
    val caption = TextStyle(fontSize = 14.sp, lineHeight = 22.sp)
    val small = TextStyle(fontSize = 12.sp, lineHeight = 18.sp)
    val button = TextStyle(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.ExtraBold)
    val number = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold)
}

/** WCAG 相对亮度与对比度（用于单元测试与设计校验，纯函数） */
object Contrast {
    fun luminance(c: Color): Double {
        fun ch(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }
}