package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 端上资产 E2E：验证「装进 APK 的东西」在真 Android 运行时可用——
 * 内容包完整性（笔顺/坐标/许可证）、五档图标资源、adaptive-icon、字符串资源。
 * 这一层专门拦「本地文件对了但没打进包」「密度目录缺档」这类只在设备上才暴露的问题。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xxhdpi")
class E2eAssetsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** 读 PNG 头 IHDR 的宽高（Android 单测 classpath 没有 javax.imageio） */
    private fun pngSize(f: java.io.File): Pair<Int, Int> {
        val head = ByteArray(24)
        f.inputStream().use { it.read(head) }
        assert(head[1].toInt() == 'P'.code && head[2].toInt() == 'N'.code && head[3].toInt() == 'G'.code) {
            "不是 PNG：${f.path}"
        }
        fun i32(at: Int) = ((head[at].toInt() and 0xFF) shl 24) or ((head[at + 1].toInt() and 0xFF) shl 16) or
            ((head[at + 2].toInt() and 0xFF) shl 8) or (head[at + 3].toInt() and 0xFF)
        return i32(16) to i32(20)
    }

    @Test
    fun e2e_content_pack_integrity_on_device() {
        val raw = context.assets.open(ContentRepository.ASSET).bufferedReader().use { it.readText() }
        val units = ContentRepository.parse(raw)

        assert(units.size == 142) { "单元数 ${units.size} != 142" }
        assert(units.map { it.id }.toSet().size == units.size) { "存在重复 id" }
        assert(units.all { it.ch.isNotEmpty() && it.romaji.isNotEmpty() }) { "存在空字符/空读音单元" }
        assert(units.all { it.strokes.isNotEmpty() }) { "存在无轨迹单元" }
        assert(units.all { u -> u.strokes.all { it.size >= 2 } }) { "存在少于 2 点的笔画" }
        assert(units.flatMap { it.strokes }.flatten().all { it.x in 0f..255f && it.y in 0f..255f }) {
            "存在越界坐标（应在 0..255 归一化空间）"
        }
        assert(units.flatMap { it.strokes }.sumOf { it.size } == 3818) { "轨迹点数变了，需同步文档" }
        assert(units.sumOf { it.strokes.size } == 419) { "笔画总数变了，需同步文档" }

        // 许可证与出处必须随包发布（CC BY-SA 3.0 要求署名）
        assert(raw.contains("KanjiVG") && raw.contains("CC BY-SA")) { "内容包缺少 KanjiVG 署名/许可证" }
        assert(raw.contains("kana-demo-2026.12.21")) { "pack_id 缺失" }
    }

    @Test
    fun e2e_launcher_icon_five_densities_present() {
        val pkg = context.packageName
        val id = context.resources.getIdentifier("ic_launcher", "mipmap", pkg)
        assert(id != 0) { "ic_launcher 资源缺失" }
        val roundId = context.resources.getIdentifier("ic_launcher_round", "mipmap", pkg)
        assert(roundId != 0) { "ic_launcher_round 缺失（android:roundIcon 会取不到图）" }

        // minSdk 26：启动图标走 adaptive-icon（anydpi XML），五档只保留前景层 + 单色层 PNG。
        // 直接读源目录下的 PNG，避免 Robolectric 密度换算干扰。
        val expected = mapOf("mdpi" to 48, "hdpi" to 72, "xhdpi" to 96, "xxhdpi" to 144, "xxxhdpi" to 192)
        expected.forEach { (bucket, px) ->
            val fgPx = px * 108 / 48
            val fg = java.io.File("src/main/res/mipmap-$bucket/ic_launcher_foreground.png")
            assert(fg.exists()) { "缺文件 mipmap-$bucket/ic_launcher_foreground.png" }
            val (fw, fh) = pngSize(fg)
            assert(fw == fgPx && fh == fgPx) { "mipmap-$bucket 前景层 ${fw}x$fh != ${fgPx}x${fgPx}" }
            val mono = java.io.File("src/main/res/mipmap-$bucket/ic_launcher_monochrome.png")
            assert(mono.exists()) { "缺文件 mipmap-$bucket/ic_launcher_monochrome.png" }
            val (mw, mh) = pngSize(mono)
            assert(mw == fgPx && mh == fgPx) { "mipmap-$bucket 单色层 ${mw}x$mh != ${fgPx}x${fgPx}" }
        }

        val fgId = context.resources.getIdentifier("ic_launcher_foreground", "mipmap", pkg)
        assert(fgId != 0) { "adaptive 前景层缺失" }
        val bgId = context.resources.getIdentifier("ic_launcher_background", "color", pkg)
        assert(bgId != 0) { "adaptive 背景色缺失" }
        assert(context.resources.getColor(bgId, null) == 0xFFFFD75E.toInt()) {
            "adaptive 背景色不是小新主题暖黄 #FFD75E"
        }
    }

    @Test
    fun e2e_app_label_and_pack_meta_are_user_facing() {
        val pkg = context.packageName
        val appName = context.getString(context.resources.getIdentifier("app_name", "string", pkg))
        assert(appName.isNotBlank()) { "app_name 为空" }
        val packId = ContentRepository.packId(
            context.assets.open(ContentRepository.ASSET).bufferedReader().use { it.readText() },
        )
        assert(packId == "kana-demo-2026.12.21") { "pack_id=$packId" }
    }
}
