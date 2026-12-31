package com.kana.app

import com.kana.app.core.Anime2
import com.kana.app.ui.BeatKind
import com.kana.app.ui.Director
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * v3.1 导演层单测：镜头是被"算"出来的，不是手调的一堆 if。
 *
 * 覆盖三件事：
 *  1. 46 集每集的 8 拍都映射到正确镜头类型（第 3 拍跟互动类型走：大喊 vs 找字）；
 *  2. 冲击镜（SHOUT）在 t=0 必须有白闪 + 满集中线，告别镜（BYE）在 t=1 必须拉回全景；
 *  3. 所有镜头的参数在整个 t∈[0,1] 上有限且落在合理范围 —— 防止 NaN / 无限缩放把画面炸掉。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class TheaterDirectorTest {

    @Test
    fun every_episode_maps_eight_beats_to_the_same_shot_structure() {
        for (ep in Anime2.episodes) {
            assertEquals("${ep.id} 拍数", 8, ep.beats.size)
            val kinds = ep.beats.map { Director.kindOf(it.idx, it.interact) }
            assertEquals("开场", BeatKind.OPEN, kinds[0])
            assertEquals("词汇", BeatKind.WORD, kinds[1])
            assertEquals("拆音节", BeatKind.SPELL, kinds[3])
            assertEquals("短语", BeatKind.PHRASE, kinds[4])
            assertEquals("跟读", BeatKind.REPEAT, kinds[6])
            assertEquals("告别", BeatKind.BYE, kinds[7])
            // 第 3 拍看互动类型：大喊集是冲击镜，找字/点亮集是特写
            val expected = if (ep.beats[2].interact == "SHOUT") BeatKind.SHOUT else BeatKind.FIND
            assertEquals("${ep.id} 第 3 拍", expected, kinds[2])
        }
    }

    @Test
    fun shout_shot_opens_with_impact_frame_and_speed_lines() {
        val t0 = Director.shot(BeatKind.SHOUT, 0f)
        assertTrue("冲击镜开场必须有白闪", t0.flash > 0.25f)
        assertTrue("冲击镜开场必须有集中线", t0.lines > 0.9f)
        assertTrue("冲击镜开场要拉近", t0.zoom > 1.28f)
        assertTrue("冲击镜开场要有震动", t0.shake > 8f)
        val t1 = Director.shot(BeatKind.SHOUT, 1f)
        assertTrue("冲击镜收尾要回落到常规景别", t1.zoom < 1.1f)
        assertTrue("收尾不该还在闪", t1.flash < 0.02f)
    }

    @Test
    fun opening_pushes_in_and_ending_pulls_out() {
        assertTrue("开场从远处推进", Director.shot(BeatKind.OPEN, 0f).zoom > 1.2f)
        assertTrue("开场落位接近全景", Director.shot(BeatKind.OPEN, 1f).zoom < 1.06f)
        assertTrue("告别从近景开始", Director.shot(BeatKind.BYE, 0f).zoom > 1.14f)
        assertTrue("告别最后退回全景", Director.shot(BeatKind.BYE, 1f).zoom <= 1.01f)
    }

    @Test
    fun spell_beat_steps_the_camera_three_times() {
        val a = Director.shot(BeatKind.SPELL, 0.05f).panX
        val b = Director.shot(BeatKind.SPELL, 0.5f).panX
        val c = Director.shot(BeatKind.SPELL, 0.9f).panX
        assertTrue("第一个音在最左", a < b)
        assertTrue("第三个音往右挪", b < c)
        assertTrue("三次摇镜的位移要有区分度", c - a > 20f)
    }

    @Test
    fun every_shot_stays_finite_and_sane_across_the_whole_beat() {
        var t = 0f
        while (t <= 1f) {
            for (kind in BeatKind.entries) {
                val s = Director.shot(kind, t)
                assertTrue("$kind@$t zoom 非有限", s.zoom.isFinite())
                assertTrue("$kind@$t zoom 越界：${s.zoom}", s.zoom in 0.9f..1.5f)
                assertTrue("$kind@$t panX 越界", s.panX in -25f..25f)
                assertTrue("$kind@$t panY 越界", s.panY in -12f..16f)
                assertTrue("$kind@$t flash 越界", s.flash in 0f..0.6f)
                assertTrue("$kind@$t lines 越界", s.lines in 0f..1.05f)
                assertTrue("$kind@$t actorZoom 越界", s.actorZoom in 0.9f..1.1f)
            }
            t += 0.02f
        }
    }

    @Test
    fun every_kind_has_a_chinese_lens_hint() {
        for (kind in BeatKind.entries) {
            val hint = Director.hintOf(kind)
            assertTrue("$kind 缺少镜头提示", hint.isNotBlank())
            assertTrue("$kind 提示应是中文：$hint", hint.any { it in '\u4e00'..'\u9fa5' })
        }
    }

    @Test
    fun shot_is_monotonic_enough_to_never_jump_a_frame() {
        // 除拆音节（有意切镜）以外，相邻 1% 时间的缩放变化不应超过 4%（60fps 下看不出来）
        for (kind in BeatKind.entries.filter { it != BeatKind.SPELL }) {
            var prev = Director.shot(kind, 0f)
            var t = 0.01f
            while (t <= 1f) {
                val cur = Director.shot(kind, t)
                val dz = kotlin.math.abs(cur.zoom - prev.zoom)
                assertTrue("$kind 在 t=$t 跳镜：$dz", dz < 0.04f)
                prev = cur
                t += 0.01f
            }
        }
    }
}
