package com.kana.app.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import android.view.View
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/**
 * 主题入口：「和かわ」令牌 + Material3 承载。
 *
 * 演进：v1 像素风（固定 Color 常量，深色下暗底暗字）→ v2 TDesign 蓝（可用但像企业后台）→
 * v3 日系卡通风（本文件）。颜色只能来自 [KawaiiPalette]，深浅两套都满足对比度门禁（ContrastTest）。
 *
 * 默认 [dark] = false：面向儿童的 App 固定展示奶油和纸的「昼」主题，不跟随手机系统深色模式
 * （用户手机长期处于深色模式，跟随系统会让孩子只看到夜空配色；深色色板仍完整保留并通过门禁，
 * 供预览/截图与后续「夜间模式」开关使用）。
 */
private fun schemeFrom(p: KawaiiPalette) = if (p.isDark) darkColorScheme(
    primary = p.brand,
    onPrimary = p.onBrand,
    primaryContainer = p.brandLight,
    onPrimaryContainer = p.brandText,
    secondary = p.success,
    onSecondary = p.onBrand,
    secondaryContainer = p.successLight,
    onSecondaryContainer = p.successText,
    tertiary = p.sun,
    onTertiary = p.sunText,
    error = p.error,
    onError = p.onBrand,
    background = p.page,
    onBackground = p.textPrimary,
    surface = p.container,
    onSurface = p.textPrimary,
    surfaceVariant = p.containerAlt,
    onSurfaceVariant = p.textSecondary,
    outline = p.border,
) else lightColorScheme(
    primary = p.brand,
    onPrimary = p.onBrand,
    primaryContainer = p.brandLight,
    onPrimaryContainer = p.brandText,
    secondary = p.success,
    onSecondary = p.onBrand,
    secondaryContainer = p.successLight,
    onSecondaryContainer = p.successText,
    tertiary = p.sun,
    onTertiary = p.sunText,
    error = p.error,
    onError = p.onBrand,
    background = p.page,
    onBackground = p.textPrimary,
    surface = p.container,
    onSurface = p.textPrimary,
    surfaceVariant = p.containerAlt,
    onSurfaceVariant = p.textSecondary,
    outline = p.border,
)

private val WaTypography = Typography(
    displayLarge = WaType.display.copy(fontSize = 56.sp, lineHeight = 64.sp),
    headlineLarge = WaType.h1,
    headlineMedium = WaType.h2,
    titleLarge = WaType.title,
    titleMedium = WaType.title,
    bodyLarge = WaType.body,
    bodyMedium = WaType.body,
    labelLarge = WaType.button,
    labelMedium = WaType.caption,
    labelSmall = WaType.small.copy(fontWeight = FontWeight.Medium),
)

private val WaShapes = Shapes(
    extraSmall = RoundedCornerShape(WaSize.radiusTag),
    small = RoundedCornerShape(WaSize.radiusControl),
    medium = RoundedCornerShape(WaSize.radiusCard),
    large = RoundedCornerShape(WaSize.radiusSheet),
)

@Composable
fun KanaTheme(dark: Boolean = false, content: @Composable () -> Unit) {
    val palette = if (dark) KawaiiPalettes.night else KawaiiPalettes.day
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            // 1) 先做 Force Dark 防护（不依赖 window/Activity 是否可解析，失败也不能阻挡后面的系统栏设置）
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // 主题 android:forceDarkAllowed=false 已关掉 MIUI ViewRootImpl 的 ThreadedRenderer 级开关；
                // 这里再对真正绘制内容的 AndroidComposeView（LocalView）及父链逐个 setForceDarkAllowed(false)，
                // 兜底 AOSP / 其他厂商的逐 View Force Dark。Compose 的 AndroidComposeView 是惰性创建的，
                // 首次组合在这里、后续新挂载的 View 由 ForceDarkGuard 的 OnPreDrawListener 兜底。
                runCatching {
                    var v: View? = view
                    while (v != null) {
                        v.setForceDarkAllowed(false)
                        v = v.parent as? View
                    }
                }
            }
            // 2) 状态栏/导航栏与奶油底同色
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            window.statusBarColor = palette.page.toArgb()
            window.navigationBarColor = palette.page.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !dark
        }
    }
    CompositionLocalProvider(LocalKawaiiPalette provides palette) {
        MaterialTheme(colorScheme = schemeFrom(palette), typography = WaTypography, shapes = WaShapes, content = content)
    }
}