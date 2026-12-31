package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.Pt

/* ======================================================================
 * 「和かわ」插画与组件工具箱
 * 所有吉祥物 / 樱花 / 富士山都是 Compose Canvas 矢量绘制：不依赖位图资源，
 * 任何 dpi、浅深两套主题下都保持锐利；每个图形都限制在自身 bounds 内，不影响布局。
 * ====================================================================== */

/** 卡通贴纸描边的可可棕（不随主题变：吉祥物是插画，浅深背景下都要一致） */
private val Cocoa = Color(0xFF3B2A22)
private val FoxFur = Color(0xFFF2A35E)
private val FoxFurDark = Color(0xFFD9822B)
private val FoxMuzzle = Color(0xFFFFFBF4)
private val FoxBlush = Color(0xFFFF9DB5)
private val FoxEarInner = Color(0xFFFFC2CF)

enum class FoxMood { HAPPY, CHEER, THINK, WAVE, TALK }

/**
 * 伴学吉祥物（v0.8.0）：蜡笔小新（野原新之助）立绘。
 *
 * 历史：v0.4~v0.7 是 Canvas 手绘小狐「こんちゃん」；v0.8 起换成蜡笔小新 IP 立绘，
 * 函数名与 [FoxMood] 枚举保留不变以免 20+ 处调用点改动；资源缺失时回退到旧的 Canvas 小狐。
 */
@Composable
fun FoxMascot(modifier: Modifier = Modifier, mood: FoxMood = FoxMood.HAPPY) {
    // v1.0：吉祥物位统一改为矢量小新 [KanaActor]——整只实时重绘，不拼贴、不解码位图。
    // 它出现在首页、学习、游戏、书写、设置、告知页等 20+ 处 —— 一处改动，IP 渗透全应用。
    val act = when (mood) {
        FoxMood.CHEER -> Act.CHEER
        FoxMood.THINK -> Act.TALK
        FoxMood.WAVE -> Act.WAVE
        FoxMood.TALK -> Act.TALK
        FoxMood.HAPPY -> Act.IDLE
    }
    KanaActor(Actor.SHIN, act, modifier)
}

/** 旧版 Canvas 手绘小狐（仅作美术资源缺失时的兜底，不直接调用） */
@Composable
private fun LegacyFoxMascot(modifier: Modifier = Modifier, mood: FoxMood = FoxMood.HAPPY) {
    Canvas(modifier) {
        val u = size.minDimension / 100f
        val ox = (size.width - 100f * u) / 2f
        val oy = (size.height - 100f * u) / 2f
        fun o(x: Float, y: Float) = Offset(ox + x * u, oy + y * u)
        val line = Stroke(width = 4.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)

        // 耳朵（先画，压在头后面）
        for (mirror in listOf(false, true)) {
            fun mx(x: Float) = if (mirror) 100f - x else x
            val ear = Path().apply {
                moveTo(ox + mx(25f) * u, oy + 38f * u)
                lineTo(ox + mx(12f) * u, oy + 6f * u)
                lineTo(ox + mx(47f) * u, oy + 19f * u)
                close()
            }
            drawPath(ear, FoxFur)
            drawPath(ear, Cocoa, style = line)
            val inner = Path().apply {
                moveTo(ox + mx(25.5f) * u, oy + 31f * u)
                lineTo(ox + mx(18f) * u, oy + 14f * u)
                lineTo(ox + mx(37f) * u, oy + 22f * u)
                close()
            }
            drawPath(inner, FoxEarInner)
        }

        // 头
        drawCircle(FoxFur, radius = 35f * u, center = o(50f, 57f))
        drawCircle(Cocoa, radius = 35f * u, center = o(50f, 57f), style = line)
        // 头顶呆毛
        val tuft = Path().apply {
            moveTo(ox + 44f * u, oy + 24f * u)
            quadraticBezierTo(ox + 48f * u, oy + 12f * u, ox + 53f * u, oy + 21f * u)
            quadraticBezierTo(ox + 57f * u, oy + 15f * u, ox + 58f * u, oy + 24f * u)
        }
        drawPath(tuft, Cocoa, style = Stroke(width = 3.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // 白色口鼻区
        drawOval(
            FoxMuzzle,
            topLeft = o(24f, 51f),
            size = Size(52f * u, 31f * u),
        )

        // 腮红
        drawCircle(FoxBlush.copy(alpha = 0.55f), radius = 5.6f * u, center = o(26f, 65f))
        drawCircle(FoxBlush.copy(alpha = 0.55f), radius = 5.6f * u, center = o(74f, 65f))

        // 眼睛
        when (mood) {
            FoxMood.HAPPY, FoxMood.CHEER, FoxMood.WAVE -> {
                for (cx in listOf(36f, 64f)) {
                    drawArc(
                        color = Cocoa,
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = o(cx - 7f, 46f),
                        size = Size(14f * u, 14f * u),
                        style = Stroke(width = 4.2f * u, cap = StrokeCap.Round),
                    )
                }
            }
            FoxMood.THINK, FoxMood.TALK -> {
                for (cx in listOf(36f, 64f)) {
                    drawCircle(Cocoa, radius = 4.6f * u, center = o(cx, 54f))
                    drawCircle(Color.White, radius = 1.5f * u, center = o(cx - 1.4f, 52.4f))
                }
            }
        }

        // 鼻子
        val nose = Path().apply {
            moveTo(ox + 46.2f * u, oy + 59.5f * u)
            lineTo(ox + 53.8f * u, oy + 59.5f * u)
            lineTo(ox + 50f * u, oy + 64f * u)
            close()
        }
        drawPath(nose, Cocoa)

        // 嘴
        when (mood) {
            FoxMood.CHEER, FoxMood.TALK, FoxMood.WAVE -> {
                drawOval(Color(0xFF8A3B3B), topLeft = o(43f, 65f), size = Size(14f * u, 11f * u))
                drawOval(FoxBlush, topLeft = o(46f, 71f), size = Size(8f * u, 4.5f * u))
            }
            FoxMood.THINK -> {
                drawCircle(Cocoa, radius = 2.6f * u, center = o(50f, 71f), style = Stroke(width = 2.4f * u))
            }
            FoxMood.HAPPY -> {
                val mouth = Path().apply {
                    moveTo(ox + 42f * u, oy + 67.5f * u)
                    quadraticBezierTo(ox + 46f * u, oy + 73.5f * u, ox + 50f * u, oy + 67.5f * u)
                    quadraticBezierTo(ox + 54f * u, oy + 73.5f * u, ox + 58f * u, oy + 67.5f * u)
                }
                drawPath(mouth, Cocoa, style = Stroke(width = 3.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** 达摩不倒翁（目标 / 坚持的象征），用于学习报告与设置页装饰 */
@Composable
fun DarumaDoll(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val u = size.minDimension / 100f
        val ox = (size.width - 100f * u) / 2f
        val oy = (size.height - 100f * u) / 2f
        val line = Stroke(width = 4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        // 身体
        drawCircle(Color(0xFFE0484F), radius = 40f * u, center = Offset(ox + 50f * u, oy + 55f * u))
        drawCircle(Cocoa, radius = 40f * u, center = Offset(ox + 50f * u, oy + 55f * u), style = line)
        // 脸
        drawOval(Color(0xFFFFF6E9), topLeft = Offset(ox + 27f * u, oy + 32f * u), size = Size(46f * u, 36f * u))
        // 眉眼
        for (cx in listOf(39f, 61f)) {
            drawArc(
                Cocoa, 200f, 140f, false,
                topLeft = Offset(ox + (cx - 6f) * u, oy + 40f * u),
                size = Size(12f * u, 10f * u),
                style = Stroke(width = 2.6f * u, cap = StrokeCap.Round),
            )
            drawCircle(Cocoa, radius = 4.2f * u, center = Offset(ox + cx * u, oy + 54f * u))
        }
        drawCircle(Color.White, radius = 1.6f * u, center = Offset(ox + 37.5f * u, oy + 52.5f * u))
        drawCircle(Color.White, radius = 1.6f * u, center = Offset(ox + 59.5f * u, oy + 52.5f * u))
        // 胡须
        val stache = Path().apply {
            moveTo(ox + 42f * u, oy + 60f * u)
            quadraticBezierTo(ox + 50f * u, oy + 66f * u, ox + 58f * u, oy + 60f * u)
        }
        drawPath(stache, Cocoa, style = Stroke(width = 2.6f * u, cap = StrokeCap.Round))
        // 金肚兜
        drawRoundRect(
            Color(0xFFF6C453),
            topLeft = Offset(ox + 30f * u, oy + 70f * u),
            size = Size(40f * u, 20f * u),
            cornerRadius = CornerRadius(7f * u, 7f * u),
        )
        drawRoundRect(
            Cocoa,
            topLeft = Offset(ox + 30f * u, oy + 70f * u),
            size = Size(40f * u, 20f * u),
            cornerRadius = CornerRadius(7f * u, 7f * u),
            style = Stroke(width = 2.4f * u),
        )
        for (i in 0..2) {
            drawCircle(Cocoa, radius = 2f * u, center = Offset(ox + (40f + i * 10f) * u, oy + 80f * u))
        }
    }
}

/** 单朵樱花（filled=false 时只画花脉轮廓，用于未点亮的星级） */
fun DrawScope.sakuraFlower(center: Offset, radius: Float, color: Color, filled: Boolean = true, strokeWidth: Float = radius * 0.16f) {
    for (i in 0 until 5) {
        rotate(degrees = i * 72f, pivot = center) {
            val p = Path().apply {
                moveTo(center.x, center.y)
                cubicTo(
                    center.x - radius * 0.46f, center.y - radius * 0.42f,
                    center.x - radius * 0.34f, center.y - radius * 1.02f,
                    center.x, center.y - radius * 0.94f,
                )
                cubicTo(
                    center.x + radius * 0.34f, center.y - radius * 1.02f,
                    center.x + radius * 0.46f, center.y - radius * 0.42f,
                    center.x, center.y,
                )
                close()
            }
            if (filled) drawPath(p, color) else drawPath(p, color, style = Stroke(width = strokeWidth, join = StrokeJoin.Round))
        }
    }
    if (filled) drawCircle(Color(0xFFFFE08A), radius = radius * 0.24f, center = center)
}

/** 一片飘落的花瓣 */
fun DrawScope.sakuraPetal(center: Offset, radius: Float, color: Color, angleDeg: Float) {
    rotate(degrees = angleDeg, pivot = center) {
        val p = Path().apply {
            moveTo(center.x, center.y - radius)
            cubicTo(
                center.x + radius * 0.85f, center.y - radius * 0.55f,
                center.x + radius * 0.62f, center.y + radius * 0.45f,
                center.x, center.y + radius * 0.62f,
            )
            cubicTo(
                center.x - radius * 0.62f, center.y + radius * 0.45f,
                center.x - radius * 0.85f, center.y - radius * 0.55f,
                center.x, center.y - radius,
            )
            close()
        }
        drawPath(p, color)
    }
}

/** 页面背景：奶油和纸底 + 柔色圆斑 + 散落樱瓣（不拦截触摸、不参与布局） */
@Composable
fun KawaiiBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = Wa.c
    Box(modifier.fillMaxSize().background(c.page)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height.coerceAtLeast(1f)
            drawCircle(c.brandLight.copy(alpha = if (c.isDark) 0.55f else 0.75f), radius = w * 0.42f, center = Offset(w * 0.98f, h * 0.03f))
            drawCircle(c.skyLight.copy(alpha = if (c.isDark) 0.5f else 0.8f), radius = w * 0.5f, center = Offset(w * 0.0f, h * 0.9f))
            drawCircle(c.sunLight.copy(alpha = if (c.isDark) 0.4f else 0.8f), radius = w * 0.3f, center = Offset(w * 0.86f, h * 0.55f))
            val spots = listOf(
                Triple(0.06f, 0.10f, 16f), Triple(0.93f, 0.16f, -24f), Triple(0.10f, 0.42f, 40f),
                Triple(0.90f, 0.46f, -12f), Triple(0.14f, 0.72f, -30f), Triple(0.84f, 0.78f, 22f),
                Triple(0.05f, 0.94f, 8f), Triple(0.94f, 0.95f, -38f),
            )
            spots.forEach { (fx, fy, ang) ->
                sakuraPetal(
                    center = Offset(w * fx, h * fy),
                    radius = w * 0.028f,
                    color = c.brand.copy(alpha = if (c.isDark) 0.30f else 0.20f),
                    angleDeg = ang,
                )
            }
        }
        content()
    }
}

/** 富士山 + 鸟居 + 太阳的小风景（首页 hero / 完成页）。showTorii=false 时只画山景（窄 hero 里避免被气泡压住） */
@Composable
fun FujiScene(modifier: Modifier = Modifier, showTorii: Boolean = true) {
    val c = Wa.c
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // 太阳
        drawCircle(c.sunLight, radius = h * 0.30f, center = Offset(w * 0.80f, h * 0.30f))
        drawCircle(c.sun.copy(alpha = 0.55f), radius = h * 0.17f, center = Offset(w * 0.80f, h * 0.30f))
        // 云
        fun cloud(cx: Float, cy: Float, s: Float) {
            val col = if (c.isDark) c.containerAlt else Color.White
            drawOval(col.copy(alpha = 0.95f), topLeft = Offset(cx - 2.0f * s, cy - 0.55f * s), size = Size(4.0f * s, 1.1f * s))
            drawCircle(col.copy(alpha = 0.95f), radius = 0.75f * s, center = Offset(cx - 0.7f * s, cy - 0.55f * s))
            drawCircle(col.copy(alpha = 0.95f), radius = 0.95f * s, center = Offset(cx + 0.2f * s, cy - 0.85f * s))
            drawCircle(col.copy(alpha = 0.95f), radius = 0.65f * s, center = Offset(cx + 1.0f * s, cy - 0.45f * s))
        }
        cloud(w * 0.30f, h * 0.26f, h * 0.16f)
        cloud(w * 0.70f, h * 0.14f, h * 0.12f)

        // 富士山
        val mountain = Path().apply {
            moveTo(w * 0.34f, h)
            lineTo(w * 0.58f, h * 0.30f)
            lineTo(w * 0.64f, h * 0.40f)
            lineTo(w * 0.68f, h * 0.33f)
            lineTo(w * 0.98f, h)
            close()
        }
        drawPath(mountain, c.sky.copy(alpha = if (c.isDark) 0.55f else 0.45f))
        val snow = Path().apply {
            moveTo(w * 0.505f, h * 0.52f)
            lineTo(w * 0.58f, h * 0.30f)
            lineTo(w * 0.64f, h * 0.40f)
            lineTo(w * 0.68f, h * 0.33f)
            lineTo(w * 0.765f, h * 0.52f)
            lineTo(w * 0.705f, h * 0.46f)
            lineTo(w * 0.665f, h * 0.55f)
            lineTo(w * 0.625f, h * 0.47f)
            close()
        }
        drawPath(snow, Color.White.copy(alpha = 0.95f))

        // 粉色鸟居
        if (showTorii) {
            val torii = c.brand
            drawRoundRect(torii, Offset(w * 0.07f, h * 0.50f), Size(w * 0.035f, h * 0.46f), CornerRadius(4f, 4f))
            drawRoundRect(torii, Offset(w * 0.185f, h * 0.50f), Size(w * 0.035f, h * 0.46f), CornerRadius(4f, 4f))
            drawRoundRect(torii, Offset(w * 0.03f, h * 0.44f), Size(w * 0.25f, h * 0.075f), CornerRadius(8f, 8f))
            drawRoundRect(torii.copy(alpha = 0.85f), Offset(w * 0.06f, h * 0.56f), Size(w * 0.19f, h * 0.05f), CornerRadius(6f, 6f))
        }

        // 草坡
        drawOval(c.successLight, topLeft = Offset(-w * 0.15f, h * 0.86f), size = Size(w * 1.3f, h * 0.6f))
    }
}

/** 贴纸卡片：24dp 圆角 + 2dp 可可棕描边 + 4dp 硬投影 */
@Composable
fun KawaiiCard(
    modifier: Modifier = Modifier,
    fill: Color = Wa.c.container,
    brush: Brush? = null,
    padding: PaddingValues = PaddingValues(WaSize.gapLg),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(WaSize.radiusCard)
    val core = modifier
        .fillMaxWidth()
        .drawBehind {
            val d = WaSize.shadow.toPx()
            drawRoundRect(
                color = c.shadow,
                topLeft = Offset(d, d),
                size = size,
                cornerRadius = CornerRadius(WaSize.radiusCard.toPx()),
            )
        }
        .then(if (brush != null) Modifier.background(brush, shape) else Modifier.background(fill, shape))
        .border(WaSize.stroke, c.ink, shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(padding)
    Column(modifier = core) { content() }
}

enum class WaButtonVariant { Primary, Secondary, Soft, Sky, Danger, Ghost }

/** 卡通按钮：圆角 18dp、2dp 描边、底部 3dp 硬投影；禁用态变灰但仍有描边 */
@Composable
fun KawaiiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: WaButtonVariant = WaButtonVariant.Primary,
    height: Dp = WaSize.primaryHeight,
    enabled: Boolean = true,
    fillWidth: Boolean = false,
) {
    val c = Wa.c
    val bg = when {
        !enabled -> c.containerAlt
        variant == WaButtonVariant.Primary -> c.brand
        variant == WaButtonVariant.Secondary -> c.container
        variant == WaButtonVariant.Soft -> c.brandLight
        variant == WaButtonVariant.Sky -> c.skyLight
        variant == WaButtonVariant.Danger -> c.errorLight
        else -> Color.Transparent
    }
    val fg = when {
        !enabled -> c.textPlaceholder
        variant == WaButtonVariant.Primary -> c.onBrand
        variant == WaButtonVariant.Soft -> c.brandText
        variant == WaButtonVariant.Sky -> c.skyText
        variant == WaButtonVariant.Danger -> c.errorText
        variant == WaButtonVariant.Ghost -> c.brandText
        else -> c.textPrimary
    }
    val shape = RoundedCornerShape(WaSize.radiusControl)
    val shadowed = Modifier.dropIf(enabled && variant != WaButtonVariant.Ghost)
    Box(
        modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .height(height)
            .then(shadowed)
            .background(bg, shape)
            .then(if (variant == WaButtonVariant.Ghost) Modifier else Modifier.border(WaSize.stroke, if (enabled) c.ink else c.border, shape))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = WaSize.gapLg),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = WaType.button,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 3dp 硬投影（卡通贴纸语汇）；Modifier 工厂以扩展函数形式给出，便于链式调用 */
@Composable
private fun Modifier.dropIf(enabled: Boolean): Modifier {
    val c = Wa.c
    return if (!enabled) this else this.drawBehind {
        val d = 3.dp.toPx()
        drawRoundRect(
            color = c.shadow,
            topLeft = Offset(d, d),
            size = size,
            cornerRadius = CornerRadius(WaSize.radiusControl.toPx()),
        )
    }
}

enum class WaTone { Brand, Sky, Sun, Success, Error, Neutral }

@Composable
fun toneBg(tone: WaTone): Color = when (tone) {
    WaTone.Brand -> Wa.c.brandLight
    WaTone.Sky -> Wa.c.skyLight
    WaTone.Sun -> Wa.c.sunLight
    WaTone.Success -> Wa.c.successLight
    WaTone.Error -> Wa.c.errorLight
    WaTone.Neutral -> Wa.c.containerAlt
}

@Composable
fun toneFg(tone: WaTone): Color = when (tone) {
    WaTone.Brand -> Wa.c.brandText
    WaTone.Sky -> Wa.c.skyText
    WaTone.Sun -> Wa.c.sunText
    WaTone.Success -> Wa.c.successText
    WaTone.Error -> Wa.c.errorText
    WaTone.Neutral -> Wa.c.textSecondary
}

/** 圆角标签：浅底 + 同族深字，12sp 半粗 */
@Composable
fun KawaiiTag(text: String, modifier: Modifier = Modifier, tone: WaTone = WaTone.Brand) {
    Box(
        modifier
            .background(toneBg(tone), RoundedCornerShape(WaSize.radiusTag))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(text, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = toneFg(tone), maxLines = 1)
    }
}

/** 樱花进度条：圆角胶囊轨道 + 品牌填充 + 顶部高光 */
@Composable
fun KawaiiProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 14.dp,
    color: Color = Wa.c.brand,
    track: Color = Wa.c.containerAlt,
) {
    val p = progress.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(height / 2)
    Box(modifier.fillMaxWidth().height(height).background(track, shape)) {
        if (p > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(p)
                    .height(height)
                    .background(color, shape),
            ) {
                Box(
                    Modifier
                        .padding(top = height * 0.18f, start = height * 0.35f, end = height * 0.35f)
                        .fillMaxWidth()
                        .height(height * 0.18f)
                        .background(Color.White.copy(alpha = 0.35f), RoundedCornerShape(height / 4)),
                )
            }
        }
    }
}

/** 樱花星级：点亮的画实心樱花，未点亮画轮廓 */
@Composable
fun KawaiiStars(stars: Int, modifier: Modifier = Modifier, total: Int = 3, size: Int = 20) {
    val c = Wa.c
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            Canvas(Modifier.size(size.dp)) {
                val r = this.size.minDimension * 0.48f
                val center = Offset(this.size.width / 2f, this.size.height / 2f)
                if (i < stars) sakuraFlower(center, r, c.warning)
                else sakuraFlower(center, r, c.border, filled = false, strokeWidth = r * 0.22f)
            }
        }
    }
}

/** 顶部导航条：圆形返回贴纸 + 标题 + 右侧插槽（高度 56dp） */
@Composable
fun KawaiiNavBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Wa.c
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            KawaiiIconButton(
                icon = Icons.Rounded.ArrowBackIosNew,
                contentDescription = stringResource(R.string.common_back),
                onClick = onBack,
                tint = c.textPrimary,
            )
        } else {
            Spacer(Modifier.width(WaSize.gapSm))
        }
        Spacer(Modifier.width(6.dp))
        Text(title, style = WaType.h2, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
        Spacer(Modifier.width(WaSize.gapSm))
    }
}

/** 圆形贴纸图标按钮（返回 / 设置 / 发音），默认 48dp（儿童手指触达下限，真机 device_06 守护） */
@Composable
fun KawaiiIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color = Wa.c.container,
    tint: Color = Wa.c.textPrimary,
    size: Dp = 48.dp,
    borderColor: Color = Wa.c.ink,
) {
    val shape = CircleShape
    Box(
        modifier
            .size(size)
            .background(bg, shape)
            .border(1.8.dp, borderColor, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(size * 0.46f))
    }
}

/** 区块标题：小樱花 + 粗体标题 + 可选说明 */
@Composable
fun KawaiiSectionTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    val c = Wa.c
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) {
            sakuraFlower(Offset(size.width / 2f, size.height / 2f), size.minDimension * 0.48f, c.brand)
        }
        Spacer(Modifier.width(6.dp))
        Text(title, style = WaType.title, color = c.textPrimary)
        if (subtitle != null) {
            Spacer(Modifier.width(WaSize.gapSm))
            Text(subtitle, style = WaType.small, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** 列表项：彩色圆角图标块 + 标题/说明 + 小圆箭头 */
@Composable
fun KawaiiCell(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector,
    tone: WaTone = WaTone.Brand,
    onClick: (() -> Unit)? = null,
) {
    val c = Wa.c
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .background(toneBg(tone), RoundedCornerShape(12.dp))
                .border(1.5.dp, c.ink.copy(alpha = 0.85f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = toneFg(tone), modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(WaSize.gapMd))
        Column(Modifier.weight(1f)) {
            Text(title, style = WaType.title.copy(fontSize = 16.sp, lineHeight = 22.sp), color = c.textPrimary, maxLines = 1)
            if (subtitle != null) {
                Text(subtitle, style = WaType.small, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onClick != null) {
            Box(
                Modifier.size(26.dp).background(c.containerAlt, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun KawaiiDivider(modifier: Modifier = Modifier, inset: Dp = 14.dp) {
    Box(modifier.fillMaxWidth().padding(start = inset, end = inset).height(1.dp).background(Wa.c.border))
}

/** 对话气泡（左下角带尖角，指向左边的小狐） */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier, bg: Color = Wa.c.container) {
    val c = Wa.c
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp)
    Box(
        modifier
            .background(bg, shape)
            .border(1.8.dp, c.ink, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(text, style = WaType.small.copy(fontWeight = FontWeight.Bold), color = c.textPrimary)
    }
}

/** 以 0..255 坐标绘制字形轨迹；reveal<1 时只画前 reveal 比例，用于笔顺示范 */
@Composable
fun KanaTrace(
    strokes: List<List<Pt>>,
    modifier: Modifier = Modifier,
    color: Color = Wa.c.textSecondary,
    strokeWidth: Dp = 6.dp,
    showStartDots: Boolean = false,
    reveal: Float = 1f,
    dotColor: Color = Wa.c.brand,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 255f
        val ox = (size.width - 255f * s) / 2f
        val oy = (size.height - 255f * s) / 2f
        val shown = strokes.size * reveal.coerceIn(0f, 1f)
        strokes.forEachIndexed { index, stroke ->
            if (index >= shown) return@forEachIndexed
            val frac = (shown - index).coerceIn(0f, 1f)
            val n = (((stroke.size - 1) * frac).toInt() + 1).coerceIn(1, stroke.size)
            val path = Path()
            for (i in 0 until n) {
                val p = stroke[i]
                val x = ox + p.x * s
                val y = oy + p.y * s
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = color, style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round))
            if (showStartDots) {
                val p0 = stroke.first()
                val center = Offset(ox + p0.x * s, oy + p0.y * s)
                drawCircle(dotColor, radius = 8.dp.toPx(), center = center)
                drawContext.canvas.nativeCanvas.drawText(
                    "${index + 1}",
                    center.x,
                    center.y + 4.dp.toPx(),
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = android.graphics.Color.WHITE
                        textSize = 11.dp.toPx()
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.DEFAULT_BOLD
                    },
                )
            }
        }
    }
}

/** 把 Canvas 路径按 0..255 坐标映射到当前画布（书写画布 / 预览共用） */
fun DrawScope.kanaToPx(p: Pt, s: Float, ox: Float, oy: Float): Offset = Offset(ox + p.x * s, oy + p.y * s)
