package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.core.StageScene
import com.kana.app.core.Theater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v0.8.0 商业版美术与音频资产门禁：
 * - 22 个场景全部有 3:4 位图背景（WebP，RIFF/WEBP 头，体积下限防止空图）；
 * - 10 位固定角色都有 happy 立绘，小新 5 种表情齐全（台词里的 mood 全部有对应立绘）；
 * - 首页横幅、原创 BGM、5 个音效全部打包在 APK 内；
 * - 全部资源路径都在 assets/art 与 assets/audio 下，离线可用、不依赖网络。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class ArtAssetsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun bytes(path: String): ByteArray = context.assets.open(path).use { it.readBytes() }

    private fun assertWebp(path: String, minBytes: Int) {
        val b = bytes(path)
        assertTrue("$path 太小（${b.size} B），疑似空图", b.size >= minBytes)
        assertEquals("$path 不是 WebP", "RIFF", String(b, 0, 4))
        assertEquals("$path 不是 WebP", "WEBP", String(b, 8, 4))
    }

    @Test
    fun every_stage_scene_has_illustrated_background() {
        val scenes = StageScene.values()
        assertTrue("场景种类应 ≥ 20", scenes.size >= 20)
        for (s in scenes) {
            assertWebp("art/scenes/${s.name.lowercase()}.webp", 40_000)
        }
        // 额外交付的 22 张不应少
        val listed = context.assets.list("art/scenes")?.filter { it.endsWith(".webp") } ?: emptyList()
        assertEquals(22, listed.size)
    }

    @Test
    fun cast_sprites_and_shin_moods_all_present() {
        assertEquals(10, Theater.characters.size)
        for (c in Theater.characters) {
            assertWebp("art/chars/${c.id}_happy.webp", 12_000)
        }
        assertWebp("art/chars/shin_cheer.webp", 12_000)
        assertWebp("art/chars/shin_surprise.webp", 12_000)
        // v3.0：按 hero 原画风重绘的五套小新姿势（站立/说话/挥手/欢呼/惊讶）
        assertWebp("art/chars/shin_happy.webp", 12_000)
        assertWebp("art/chars/shin_talk.webp", 12_000)
        assertWebp("art/chars/shin_wave.webp", 12_000)
        // 46 集 Anime2 台词用到的每一个 mood 都必须有小新立绘
        val moods = com.kana.app.core.Anime2.episodes.flatMap { it.beats }.map { it.mood }.toSet()
        for (m in moods) {
            val f = when (m) {
                "wave" -> "art/chars/shin_wave.webp"
                "cheer" -> "art/chars/shin_cheer.webp"
                "surprise" -> "art/chars/shin_surprise.webp"
                "talk" -> "art/chars/shin_talk.webp"
                else -> "art/chars/shin_happy.webp"
            }
            assertWebp(f, 12_000)
        }
        // v3.0 帧动画片段（anim2）：小新 6 段 + 小白奔跑 + 9 位角色挥手
        val clips = listOf("idle", "talk", "wave", "cheer", "run", "surprise", "shiro_run",
            "kazama_wave", "nene_wave", "masao_wave", "bochan_wave", "himawari_wave", "misae_wave", "hiroshi_wave", "yoshinaga_wave")
        for (c in clips) {
            val n = context.assets.list("art/anim2/$c")?.count { it.endsWith(".webp") } ?: 0
            assertTrue("帧动画片段 $c 至少有 4 帧（实际 $n）", n >= 4)
        }
        val files = context.assets.list("art/chars")?.filter { it.endsWith(".webp") } ?: emptyList()
        assertEquals(14, files.size)
    }

    @Test
    fun hero_banner_and_original_audio_are_bundled() {
        assertWebp("art/hero.webp", 50_000)
        for (n in listOf("correct", "wrong", "star", "tap", "unlock")) {
            val b = bytes("audio/sfx_$n.ogg")
            assertTrue("音效 sfx_$n 缺失或过小", b.size > 2_000)
            assertEquals("音效 sfx_$n 不是 Ogg", "OggS", String(b, 0, 4))
        }
        val bgm = bytes("audio/bgm_main.ogg")
        assertTrue("BGM 应 ≥ 150KB（约 35 秒循环）", bgm.size > 150_000)
        assertEquals("OggS", String(bgm, 0, 4))
    }
}