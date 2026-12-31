package com.kana.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import org.json.JSONArray
import kotlin.math.floor

/**
 * 逐帧动画（真正的帧动画，不是单图位移）。
 *
 * 素材由 image_gen 生成 3×2 精灵图、再经 `tools/art_v3/slice_frames.py` 切帧对齐成
 * 统一 480×520 画布（`assets/art/anim2/<clip>/f00.webp …`），这里按 fps 循环切帧。
 * v3.0 起全部帧都是「同一角色同一画风」的独立姿势（真·逐帧动画），不是对单图的拉伸平移。
 * 每一帧都是不同的像素（腿在摆、口型在开合），因此在 60Hz 屏幕上看到的是连续动作，
 * 而不是旧版那种"一张图整体平移"的定格感。
 *
 * 内存：480×600 RGBA 每帧约 1.1MB，LruCache 按字节上限 22MB，
 * 并且 `prefetch` 在分镜切换前先热身下一个 clip，避免切场面时掉帧。
 */
object Frames {

    data class Clip(val name: String, val frames: Int, val fps: Float)

    private val cache = object : LruCache<String, ImageBitmap>(22 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    private var manifest: Map<String, Clip>? = null

    fun clips(context: Context): Map<String, Clip> {
        manifest?.let { return it }
        val m = runCatching {
            context.applicationContext.assets.open("art/anim2/clips.json")
                .bufferedReader().use { it.readText() }
                .let { txt ->
                    val arr = JSONArray(txt)
                    (0 until arr.length()).map { i ->
                        val o = arr.getJSONObject(i)
                        o.getString("name") to Clip(
                            o.getString("name"),
                            o.getInt("frames"),
                            o.getDouble("fps").toFloat(),
                        )
                    }.toMap()
                }
        }.getOrDefault(emptyMap())
        manifest = m
        return m
    }

    fun frame(context: Context, clip: String, i: Int): ImageBitmap? {
        val key = "$clip#$i"
        cache.get(key)?.let { return it }
        val bmp = runCatching {
            context.applicationContext.assets.open("art/anim2/$clip/f%02d.webp".format(i))
                .use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
        }.getOrNull()
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }

    /** 预取一整个 clip（换场前调用，消除首帧白屏） */
    fun prefetch(context: Context, clip: String) {
        val c = clips(context)[clip] ?: return
        for (i in 0 until c.frames) frame(context, clip, i)
    }
}

/**
 * 播放一组序列帧；`playing=false` 时定格首帧。
 *
 * v3.1 加了**帧间混合**（[blend]）：6 帧 5~12fps 的素材如果直接硬切，眼睛看到的是"跳"，
 * 这就是用户说的"跟定格动画似的"。这里把下一帧以 alpha=帧内进度×blend 叠在当前帧上，
 * 相当于给低帧率素材补了一层动态模糊 —— 同一批素材，观感从"翻页"变成"在动"。
 */
@Composable
fun FrameActor(
    clip: String,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    speed: Float = 1f,
    contentScale: ContentScale = ContentScale.Fit,
    colorFilter: ColorFilter? = null,
    contentDescription: String? = null,
    alignment: Alignment = Alignment.BottomCenter,
    flip: Boolean = false,
    blend: Float = 0.30f,
) {
    val ctx = LocalContext.current
    val meta = remember(clip) { Frames.clips(ctx)[clip] }
    if (meta == null) return
    // 用 InfiniteTransition 驱动的时钟切帧（而不是 while(true){ delay() }）：
    //  - 60Hz 刷新下按真实时间推进，帧点精确；
    //  - ComposeTestRule / Robolectric 的 idle 判定认识"无限动画"，不会因为循环 delay 永远不空闲
    //    （v3.0 第一次接入舞台时用 delay 循环，导致整个单测挂死在 waitForIdle）。
    val run = playing && KanaMotion.enabled
    val phase: Float = if (run) {
        val inf = rememberInfiniteTransition(label = "frames_$clip")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = ((meta.frames * 1000f) / (meta.fps * speed.coerceAtLeast(0.1f))).toInt().coerceAtLeast(60),
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "framePhase",
        )
        v
    } else {
        0f
    }
    val raw = phase * meta.frames
    val idx = floor(raw).toInt().coerceIn(0, meta.frames - 1)
    val next = (idx + 1) % meta.frames
    val frac = if (run) (raw - floor(raw)).coerceIn(0f, 1f) else 0f
    val bmp = remember(clip, idx) { Frames.frame(ctx, clip, idx) } ?: return
    // 无条件取下一帧（LruCache 命中，不额外解码），再决定这一帧要不要混
    val bmpNext = remember(clip, next) { Frames.frame(ctx, clip, next) }
    val mixed = if (blend > 0f && frac > 0.02f) bmpNext else null
    val outer = if (flip) {
        modifier.graphicsLayer { scaleX = -1f; transformOrigin = TransformOrigin(0.5f, 0.5f) }
    } else modifier
    if (mixed == null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            modifier = outer,
            contentScale = contentScale,
            colorFilter = colorFilter,
            alignment = alignment,
        )
    } else {
        Box(outer) {
            Image(
                bitmap = bmp,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
                colorFilter = colorFilter,
                alignment = alignment,
            )
            Image(
                bitmap = mixed,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = (frac * blend).coerceIn(0f, 0.6f) },
                contentScale = contentScale,
                colorFilter = colorFilter,
                alignment = alignment,
            )
        }
    }
}
