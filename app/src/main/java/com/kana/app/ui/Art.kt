package com.kana.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/**
 * 位图美术资源（v0.8.0 · 蜡笔小新 IP 重制版）。
 *
 * 资源全部打包在 APK 内（`assets/art/`）：
 * - `scenes/<scene>.webp` 22 张 3:4 场景背景（768×1024）
 * - `chars/<id>_<mood>.webp` 14 张透明底角色立绘（小新 5 种表情 + 9 位固定角色）
 * - `hero.webp` 首页横幅（1280×720）
 *
 * 解码走 LruCache（按字节计，上限 14MB），缩略图用 `sample` 降采样，避免 22 张全量驻留内存。
 * 资源缺失/解码失败返回 null，调用方回退到旧的 Canvas 手绘（测试环境或裁剪资源包时仍能运行）。
 */
object Art {

    const val HERO = "hero.webp"

    private val cache = object : LruCache<String, ImageBitmap>(14 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    fun scenePath(scene: String): String = "scenes/${scene.lowercase()}.webp"

    /** v0.9 赛璐璐化场景（与新版立绘同一画风） */
    fun scene2Path(scene: String): String = "scenes2/${scene.lowercase()}.webp"

    /**
     * v0.9 立绘：`chars2/` 全库共享同一缩放系数与 960×1200 画布，
     * 所以换表情 / 换姿势时脸的大小不会跳动（旧版最大的观感缺陷）。
     */
    fun char2Path(id: String, mood: String = "base"): String {
        val name = when (id) {
            "shin" -> if (mood in setOf("cheer", "think", "surprise", "shy", "talk", "wave", "run")) {
                "shin_$mood"
            } else "shin_base"
            "shiro" -> if (mood == "run") "shiro_run" else "shiro_base"
            else -> id
        }
        return "chars2/$name.webp"
    }

    /** 小新按情绪取表情立绘；其他固定角色统一用 happy 立绘 */
    fun charPath(id: String, mood: String): String {
        val m = if (id == "shin") when (mood) {
            "cheer", "surprise", "think", "shy" -> mood
            else -> "happy"
        } else {
            "happy"
        }
        return "chars/${id}_$m.webp"
    }

    fun load(context: Context, path: String, sample: Int = 1): ImageBitmap? {
        val s = sample.coerceAtLeast(1)
        val key = "$path#$s"
        cache.get(key)?.let { return it }
        val bmp = runCatching {
            context.applicationContext.assets.open("art/$path").use { input ->
                val opts = BitmapFactory.Options().apply { inSampleSize = s }
                BitmapFactory.decodeStream(input, null, opts)?.asImageBitmap()
            }
        }.getOrNull()
        if (bmp != null) cache.put(key, bmp)
        return bmp
    }
}

/** 记住（并缓存）一张美术资源；不存在时返回 null，由调用方决定回退画法 */
@Composable
fun rememberArt(path: String, sample: Int = 1): ImageBitmap? {
    val ctx = LocalContext.current
    return remember(path, sample) { Art.load(ctx, path, sample) }
}

/** v0.9 场景背景（先取赛璐璐版，缺失回退旧版）；返回 true 表示有图可画 */
@Composable
fun artScene2(
    scene: String,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier,
): Boolean {
    val bmp = rememberArt(Art.scene2Path(scene)) ?: rememberArt(Art.scenePath(scene)) ?: return false
    Image(bitmap = bmp, contentDescription = null, modifier = modifier, contentScale = contentScale)
    return true
}

/** 场景背景图（ContentScale.Crop 铺满，圆角由父容器裁剪）；返回 true 表示有图可画 */
@Composable
fun artSceneImage(
    scene: String,
    sample: Int = 1,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier,
): Boolean {
    val bmp = rememberArt(Art.scenePath(scene), sample) ?: return false
    Image(bitmap = bmp, contentDescription = null, modifier = modifier, contentScale = contentScale)
    return true
}

/** 角色立绘（透明底，ContentScale.Fit 保持全身比例）；返回 true 表示有图可画 */
@Composable
fun artCharImage(
    id: String,
    mood: String,
    contentScale: ContentScale = ContentScale.Fit,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
): Boolean {
    val bmp = rememberArt(Art.charPath(id, mood)) ?: return false
    Image(bitmap = bmp, contentDescription = contentDescription, modifier = modifier, contentScale = contentScale)
    return true
}