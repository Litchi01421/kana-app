package com.kana.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale

/**
 * v2.0 角色系统（Cast）—— **与 App 图标同源的日系动画原画风立绘**（`assets/art/chars/` 下的 webp 立绘），
 * 配合 Compose 逐帧实时变换（呼吸 / 弹跳 / 摇摆 / 挥手 / 惊讶 / 害羞）。
 *
 * 为什么回到位图立绘（v1.0 矢量简笔小人的教训）：
 *  - 用户明确指出：「蜡笔小新应该是软件包图标那种风格」——图标与 v0.8 `tools/art_gen` 出品的
 *    `chars/ 下的 webp 立绘` 是同一套原画风（大头、粗眉、红 T 黄短裤、五短身材；其他角色各有辨识度：
 *    风间蓝衬衫、妮妮粉裙花饰、正男绿衣、阿呆黄卫衣、美冴绿围裙、广志蓝西装、小葵粉连体衣、吉永老师黄裙）。
 *  - 矢量 Canvas 画的简笔小人再"能动"，也不像蜡笔小新；而原画立绘是镜像资源里最好看的一版。
 *  - 动画不再用「切头切手序列帧」（会割裂、掉帧），而是整张立绘做实时变换：
 *    整只角色只有一个图层，没有接缝，没有逐帧解码（立绘常驻 LruCache）。
 *
 * 角色 → 资源映射：
 *  - 小新：`shin_wave`（挥手）、`shin_talk`（说话）、`shin_cheer`（欢呼/奔跑）、`shin_surprise`（惊讶）、
 *    IDLE / SHY 走 `shin_happy`；
 *  - 小白：`shiro_happy`；其余 8 位：`<id>_happy`（统一 happy 立绘，动作差异靠变换表现）。
 */
enum class Actor(val id: String) {
    SHIN("shin"), SHIRO("shiro"), KAZAMA("kazama"), NENE("nene"), MASAO("masao"),
    BO("bochan"), MISAE("misae"), HIROSHI("hiroshi"), HIMAWARI("himawari"), YOSHINAGA("yoshinaga");

    companion object {
        fun of(id: String): Actor = entries.firstOrNull { it.id == id } ?: SHIN
    }
}

enum class Act { IDLE, TALK, WAVE, CHEER, RUN, SURPRISE, SHY }

/**
 * 全局动效开关（v3.2.0 起有两种关闭途径，统一读 [enabled]）：
 * - [animated]：测试钩子。角色是无限帧动画，ComposeTestRule 能控帧；但传统 Robolectric View.draw 截图
 *   （ScreenshotTest）直接 idleMainLooper 会永不空闲。静态走查时置 false → 角色停在固定相位。
 * - [reduceMotion]：家长设置「减少动画」偏好（Compose 状态，切换后立即重组生效，默认 false = 开启动效）。
 *
 * 凡是「无限动画 / 镜头推拉 / 抖动 / 白闪 / 集中线」的入口都读 [enabled] 或 [calm]，
 * 不要直接读 [animated]，否则「减少动画」会对那一处失效。
 */
object KanaMotion {
    @Volatile var animated: Boolean = true

    var reduceMotion: Boolean by mutableStateOf(false)

    /** 是否允许播放无限动画（角色呼吸、逐帧动画、集中线呼吸……） */
    val enabled: Boolean get() = animated && !reduceMotion

    /** 是否处于「减少动效」模式：小剧场镜头退化为静止全景，无抖动、白闪、集中线与拟声弹跳 */
    val calm: Boolean get() = !enabled
}

/** 角色 + 动作 → 立绘资源名（`assets/art/chars/<file>.webp`） */
internal fun spriteFile(actor: Actor, act: Act): String {
    if (actor != Actor.SHIN) return "${actor.id}_happy"
    return when (act) {
        Act.WAVE -> "shin_wave"
        Act.CHEER, Act.RUN -> "shin_cheer"
        Act.SURPRISE -> "shin_surprise"
        Act.TALK -> "shin_talk"
        Act.SHY, Act.IDLE -> "shin_happy"
    }
}

/** 动作 → 周期（ms）：欢快动作快、静止动作慢 */
private fun periodOf(act: Act): Int = when (act) {
    Act.IDLE -> 2600
    Act.TALK -> 950
    Act.WAVE -> 720
    Act.CHEER -> 640
    Act.RUN -> 440
    Act.SURPRISE -> 1100
    Act.SHY -> 2200
}

/**
 * 在任意尺寸的盒子里画一只有生命感的角色立绘。
 * 每一帧按相位 t 计算：上下浮动、左右摇摆、挤压拉伸；变换原点固定在脚底中心，脚不会"飘"。
 */
@Composable
fun KanaActor(
    actor: Actor,
    act: Act,
    modifier: Modifier = Modifier,
    flip: Boolean = false,
    playing: Boolean = true,
) {
    val t: Float = if (KanaMotion.enabled && playing) {
        val inf = rememberInfiniteTransition(label = "actor_${actor.id}_$act")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(periodOf(act), easing = LinearEasing), RepeatMode.Restart),
            label = "t",
        )
        v
    } else {
        0.3f
    }
    val file = spriteFile(actor, act)
    val bmp = rememberArt("chars/$file.webp") ?: return
    val ph = t * 6.2831855f
    val s = kotlin.math.sin(ph)
    val hop = kotlin.math.abs(s)                 // 0..1，脚离地（0 在两端）

    Image(
        bitmap = bmp,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val sx0: Float
                val sy0: Float
                val bobDp: Float
                val rotDeg: Float
                when (act) {
                    Act.IDLE -> {
                        bobDp = s * 1.6f
                        rotDeg = s * 1.1f
                        sx0 = 1f + s * 0.008f
                        sy0 = 1f - s * 0.010f
                    }
                    Act.TALK -> {
                        bobDp = -hop * 3f
                        rotDeg = s * 2.2f
                        sx0 = 1f + hop * 0.012f
                        sy0 = 1f + hop * 0.016f
                    }
                    Act.WAVE -> {
                        bobDp = -hop * 4f
                        rotDeg = s * 5.5f
                        sx0 = 1f
                        sy0 = 1f + s * 0.015f
                    }
                    Act.CHEER -> {
                        bobDp = -hop * 14f
                        rotDeg = s * 4.5f
                        // 起跳顶点拉长、落地压扁（挤压拉伸）
                        sx0 = 1f - hop * 0.03f
                        sy0 = 1f + hop * 0.05f
                    }
                    Act.RUN -> {
                        bobDp = -hop * 8f
                        rotDeg = s * 6f
                        sx0 = 1f + s * 0.015f
                        sy0 = 1f - s * 0.015f
                    }
                    Act.SURPRISE -> {
                        bobDp = -hop * 10f
                        rotDeg = s * 1.5f
                        sx0 = 1f + hop * 0.035f
                        sy0 = 1f + hop * 0.035f
                    }
                    Act.SHY -> {
                        bobDp = s * 1.2f
                        rotDeg = s * 3f
                        sx0 = 1f
                        sy0 = 1f - s * 0.006f
                    }
                }
                scaleX = if (flip) -sx0 else sx0
                scaleY = sy0
                translationY = bobDp * density
                rotationZ = if (flip) -rotDeg else rotDeg
                transformOrigin = TransformOrigin(0.5f, 1f)
            },
    )
}

/** 剧场的 beat.mood 字符串 → 动作 */
fun actOf(mood: String): Act = when (mood) {
    "wave" -> Act.WAVE
    "cheer" -> Act.CHEER
    "surprise" -> Act.SURPRISE
    "think" -> Act.SHY
    "run" -> Act.RUN
    "talk" -> Act.TALK
    else -> Act.IDLE
}

/**
 * v3.0 帧动画片段选择：角色 + 动作 → `assets/art/anim2/<clip>/` 片段名（没有片段返回 null，回退 [KanaActor]）。
 *
 *  - 小新：完整 6 段（idle / talk / wave / cheer / run / surprise）
 *  - 小白：奔跑 6 帧（shiro_run）
 *  - 其余 8 位角色：挥手 6 帧（`<id>_wave`），其余动作回退位图微动
 */
fun clipOf(actor: Actor, act: Act): String? = when (actor) {
    Actor.SHIN -> when (act) {
        Act.IDLE, Act.SHY -> "idle"
        Act.TALK -> "talk"
        Act.WAVE -> "wave"
        Act.CHEER -> "cheer"
        Act.RUN -> "run"
        Act.SURPRISE -> "surprise"
    }
    Actor.SHIRO -> if (act == Act.RUN || act == Act.CHEER || act == Act.WAVE) "shiro_run" else null
    else -> if (act == Act.WAVE || act == Act.CHEER) "${actor.id}_wave" else null
}

/** 舞台角色：优先逐帧动画（anim2），缺失该片段时回退原位图微动 */
@Composable
fun KanaStageActor(
    actor: Actor,
    act: Act,
    modifier: Modifier = Modifier,
    flip: Boolean = false,
    playing: Boolean = true,
) {
    val clip = clipOf(actor, act)
    if (clip != null && Frames.clips(androidx.compose.ui.platform.LocalContext.current)?.containsKey(clip) == true) {
        FrameActor(
            clip = clip,
            modifier = modifier,
            playing = playing,
            contentDescription = null,
            alignment = Alignment.BottomCenter,
            flip = flip,
        )
    } else {
        KanaActor(actor, act, modifier, flip, playing)
    }
}
