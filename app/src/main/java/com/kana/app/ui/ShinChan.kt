package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.sin

/**
 * 蜡笔小新 IP 设计系统（v0.9）。
 *
 * 目的：让 IP **不是"贴两个元素"**，而是成为整个 App 的视觉语法。
 * 五条规则（每一页都必须遵守，才叫"充满"）：
 *  1. **奶油纸底 + 蜡笔番茄红**：页面底色 #FFF7E8，主色 #E8483F，强调 #FFD75E；
 *  2. **手绘框**：卡片不再用 Material 圆角描边，而是 [CrayonFrame] ——
 *     沿圆角矩形路径采样后做法向正弦扰动，描两遍且错位，得到真实的蜡笔手绘双线；
 *  3. **角色在场**：每个功能页至少有一个小新 / 小白以帧动画出现，情绪跟着状态变；
 *  4. **台词口吻**：「オラ、しんのすけ！」「ぶりぶり〜」出现在按钮、空状态、加载态；
 *  5. **动感超人式奖励**：得星不是数字，是"动感超人饼干"贴纸。
 */
object Shin {
    val Paper = Color(0xFFFFF7E8)      // 奶油纸
    val PaperDeep = Color(0xFFFFEFD2)
    val Tomato = Color(0xFFE8483F)     // 小新上衣红
    val TomatoDark = Color(0xFFB7332C)
    val Butter = Color(0xFFFFD75E)     // 小新短裤黄
    val Sky = Color(0xFF7FC3E8)
    val SkyDeep = Color(0xFF3F7FA8)
    val Grass = Color(0xFF8FCB6A)
    val Blush = Color(0xFFFFB3A7)
    val Ink = Color(0xFF2C2320)        // 描边黑
    val Skin = Color(0xFFFFDCC2)

    /** 口头禅：鼓励 / 失误 / 待机 */
    val CHEERS_HAPPY = listOf("オラ、しんのすけ！", "ぶりぶり〜", "やったね！", "すごいぞ！")
    val CHEERS_TRY = listOf("おいおい…もう一度！", "だいじょうぶ！", "あとちょっと！")
    val CHEERS_IDLE = listOf("いっしょに やろう！", "きょうも がんばろう！")

    fun cheer(ok: Boolean) = if (ok) CHEERS_HAPPY.random() else CHEERS_TRY.random()
}

/**
 * 手绘（蜡笔）边框容器。
 *
 * 沿圆角矩形路径按 10px 采样，用 `sin(distance / 34)` 做法线方向扰动，
 * 再叠一条错位、更细、半透明的同形线 —— 得到"蜡笔描了两遍没对齐"的手绘质感。
 */
@Composable
fun CrayonFrame(
    modifier: Modifier = Modifier,
    fill: Color = Color.White,
    accent: Color = Shin.Butter,
    corner: Int = 20,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner.dp))
            .background(fill)
            .drawBehind {
                val inset = 4f
                val r = corner.toFloat()
                val base = Path().apply {
                    addRoundRect(
                        RoundRect(
                            Rect(Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2)),
                            CornerRadius(r, r),
                        )
                    )
                }
                val pm = PathMeasure().apply { setPath(base, false) }
                val total = pm.length
                if (total <= 1f) return@drawBehind
                val wobble = 1.9f
                fun hand(amp: Float, phase: Float): Path {
                    val p = Path()
                    var d = 0f
                    var first = true
                    while (d <= total) {
                        val pos = pm.getPosition(d)
                        val tan = pm.getTangent(d)
                        val nx = -tan.y
                        val ny = tan.x
                        val off = sin(d / 34f + phase) * amp + sin(d / 11f + phase * 2f) * amp * 0.32f
                        val px = pos.x + nx * off
                        val py = pos.y + ny * off
                        if (first) { p.moveTo(px, py); first = false } else p.lineTo(px, py)
                        d += 9f
                    }
                    return p
                }
                drawPath(hand(wobble, 0f), Shin.Ink, style = Stroke(3.4f, cap = StrokeCap.Round))
                drawPath(hand(wobble * 0.8f, 2.4f), accent.copy(alpha = 0.62f), style = Stroke(1.3f, cap = StrokeCap.Round))
            },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** 贴纸（章节 / 状态），像真的贴上去一样 */
@Composable
fun ShinSticker(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Shin.Butter,
    textColor: Color = Shin.Ink,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .border(BorderStroke(2.dp, Shin.Ink), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

/** 对话气泡（日式漫画风：黑边 + 三角尾巴 + 纸底） */
@Composable
fun ShinBubble(
    modifier: Modifier = Modifier,
    tailLeft: Boolean = true,
    fill: Color = Color.White,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(fill)
            .border(BorderStroke(2.5.dp, Shin.Ink), RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .drawBehind {
                val p = Path()
                if (tailLeft) {
                    p.moveTo(12f, size.height - 1f)
                    p.lineTo(2f, size.height + 13f)
                    p.lineTo(28f, size.height - 1f)
                } else {
                    p.moveTo(size.width - 28f, size.height - 1f)
                    p.lineTo(size.width - 2f, size.height + 13f)
                    p.lineTo(size.width - 12f, size.height - 1f)
                }
                drawPath(p, Shin.Ink)
            },
    ) { content() }
}

/** 吉祥物：v1.0 起统一走矢量角色 [KanaActor]（按 clip 名映射动作），不再解码位图帧 */
@Composable
fun Mascot(
    modifier: Modifier = Modifier,
    clip: String = "idle",
    playing: Boolean = true,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val act = actFromClip(clip)
    KanaActor(Actor.SHIN, if (playing) act else Act.IDLE, modifier)
}

private fun actFromClip(clip: String): Act = when (clip) {
    "cheer" -> Act.CHEER
    "wave" -> Act.WAVE
    "talk" -> Act.TALK
    "run" -> Act.RUN
    "surprise" -> Act.SURPRISE
    else -> Act.IDLE
}

/** 空状态：小新待机 + 一句口头禅 */
@Composable
fun ShinEmptyState(title: String, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Mascot(Modifier.size(56.dp, 80.dp), clip = "idle")
        Text(
            "$title\n$hint",
            color = Shin.Ink,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** 加载态：小新欢呼循环 + 「ちょっと まってね」 */
@Composable
fun ShinLoading(modifier: Modifier = Modifier, text: String = "ちょっと まってね…") {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Mascot(Modifier.size(40.dp, 56.dp), clip = "cheer")
        Box(Modifier.width(8.dp))
        Text(text, color = MaterialTheme.colorScheme.onBackground, fontSize = 13.sp)
    }
}

/**
 * 首页 hero（v2.0）：**与 App 图标同源的日系动画原画风主视觉**（`tools/art_gen/raw/hero.png` → `assets/art/hero.webp`）。
 * 富士山下的春日部街道 + 奔跑的小新与小白，和启动图标是同一套画风；气泡台词贴左下角。
 * 资源缺失时兜底用立绘小新 + 小白，不再程序化手绘街景。
 */
@Composable
fun HomeHero(modifier: Modifier = Modifier, bubble: String? = null) {
    val bubbleText = bubble ?: stringResource(R.string.home_hero_bubble)
    val bmp = rememberArt(Art.HERO)
    Box(modifier.clip(RoundedCornerShape(22.dp)).background(Shin.Sky)) {
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.Center,
            )
        } else {
            KanaActor(Actor.SHIN, Act.WAVE, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 4.dp).size(84.dp, 108.dp))
            KanaActor(Actor.SHIRO, Act.IDLE, Modifier.align(Alignment.BottomStart).padding(start = 96.dp, bottom = 10.dp).size(56.dp, 50.dp))
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.55f to Color(0x00000000), 1f to Color(0x33000000))
            )
        )
        Box(Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 6.dp).fillMaxWidth(0.38f)) {
            ShinBubble(tailLeft = true, fill = Color.White) {
                Text(
                    bubbleText,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Shin.Ink,
                )
            }
        }
    }
}
