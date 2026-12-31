package com.kana.app.core

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * v4.5.0 小剧场剧本契约（纯 JVM，不改数据）：
 * - 46 集、no=1..46、每集 8 拍 idx=0..7；
 * - 四语释义（cn/en/tw/ja）与台词字段非空；interact / mood 取值合法；
 * - 角色片段（anim2 clip）与场景背景图（scenes 下 webp）在打包资源中存在，片段帧数不低于 clips.json 声明；
 * - 已登记的 TTS 音频文件真实存在（无映射允许静音降级）。
 *
 * 片段解析规则与 `ui/Cast.kt` 的 `clipOf` 保持一致；解析不出片段时回退到 `chars/<id>_happy.webp` 位图。
 */
class Anime2Test {

    private val assets = File("src/main/assets")
    private val episodes: List<Episode> = Anime2.episodes

    private val clips: Map<String, Int> by lazy {
        val arr = JSONArray(File(assets, "art/anim2/clips.json").readText())
        val m = HashMap<String, Int>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            o.getString("name")
            o.getInt("frames")
            o.getDouble("fps")
            o.getJSONArray("size")
            m[o.getString("name")] = o.getInt("frames")
        }
        m
    }

    private val ttsIndex: Map<String, String> by lazy {
        val m = HashMap<String, String>()
        File(assets, "tts_extra/index.txt").readLines().forEach { line ->
            val at = line.indexOf('|')
            if (at > 0 && line.startsWith("l:")) {
                m[line.substring(0, at)] = line.substring(at + 1)
            }
        }
        m
    }

    private val validInteract = setOf("NONE", "SHOUT", "FIND", "TAP")
    private val validMood = setOf("wave", "talk", "cheer", "think", "surprise", "run", "idle")

    private fun clipFor(charId: String, mood: String): String? = when (charId) {
        "shin" -> when (mood) {
            "talk" -> "talk"
            "wave" -> "wave"
            "cheer" -> "cheer"
            "run" -> "run"
            "surprise" -> "surprise"
            else -> "idle"
        }
        "shiro" -> when (mood) {
            "wave", "cheer", "run" -> "shiro_run"
            else -> null
        }
        else -> when (mood) {
            "wave", "cheer" -> "${charId}_wave"
            else -> null
        }
    }

    @Test
    fun episodes_count_ids_and_beat_indexes_are_valid() {
        assertEquals("剧场应共 46 集", 46, episodes.size)
        episodes.forEachIndexed { i, ep ->
            assertEquals("集号应为 ${i + 1}", i + 1, ep.no)
            val expectedId = "e${String.format(Locale.ROOT, "%02d", i + 1)}"
            assertEquals("集号应为 ${i + 1} 的 id", expectedId, ep.id)
            assertEquals("每集应为 8 拍", 8, ep.beats.size)
            ep.beats.forEachIndexed { j, beat ->
                assertEquals("拍所属集 id 不一致", ep.id, beat.epId)
                assertEquals("拍序号应为 $j", j, beat.idx)
            }
        }
    }

    @Test
    fun script_fields_and_locales_are_nonempty() {
        for (ep in episodes) {
            assertTrue("${ep.id} 本集音为空", ep.kana.isNotBlank())
            assertTrue("${ep.id} 例词为空", ep.word.isNotBlank())
            assertTrue("${ep.id} 例词中文为空", ep.wordCn.isNotBlank())
            assertTrue("${ep.id} 例词英文为空", ep.wordEn.isNotBlank())
            assertTrue("${ep.id} 例词繁中为空", ep.wordTw.isNotBlank())
            assertTrue("${ep.id} 例词日语为空", ep.wordJa.isNotBlank())
            assertTrue("${ep.id} 短语为空", ep.phrase.isNotBlank())
            assertTrue("${ep.id} 短语中文为空", ep.phraseCn.isNotBlank())
            assertTrue("${ep.id} 短语英文为空", ep.phraseEn.isNotBlank())
            assertTrue("${ep.id} 短语繁中为空", ep.phraseTw.isNotBlank())
            assertTrue("${ep.id} 短语日语为空", ep.phraseJa.isNotBlank())
            for (beat in ep.beats) {
                assertTrue("${ep.id}:${beat.idx} 大字幕为空", beat.showJp.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 台词为空", beat.jp.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 朗读假名为空", beat.kana.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 中文释义为空", beat.cn.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 英文释义为空", beat.en.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 繁中释义为空", beat.tw.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} 日语释义为空", beat.ja.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} TTS 文本为空", beat.tts.isNotBlank())
                assertTrue("${ep.id}:${beat.idx} interact 非法: ${beat.interact}", beat.interact in validInteract)
                assertTrue("${ep.id}:${beat.idx} mood 非法: ${beat.mood}", beat.mood in validMood)
            }
        }
    }

    @Test
    fun scene_backgrounds_exist() {
        for (ep in episodes) {
            val file = File(assets, "art/scenes/${ep.scene.name.lowercase()}.webp")
            assertTrue("场景背景缺失: ${file.path}", file.exists())
        }
    }

    @Test
    fun character_clips_or_bitmap_fallback_exist() {
        for (ep in episodes) {
            for (beat in ep.beats) {
                val clip = clipFor(ep.charId, beat.mood)
                if (clip != null) {
                    assertNotNull("clips.json 未登记片段 $clip", clips[clip])
                    val declared = clips.getValue(clip)
                    val frames = File(assets, "art/anim2/$clip")
                        .listFiles { it.isFile && it.name.endsWith(".webp") }
                        ?.size ?: 0
                    assertTrue("片段 $clip 帧数 $frames 不足声明 $declared", frames >= declared)
                } else {
                    val fallback = File(assets, "art/chars/${ep.charId}_happy.webp")
                    assertTrue("回退位图缺失: ${fallback.path}", fallback.exists())
                }
            }
        }
    }

    @Test
    fun registered_tts_files_exist() {
        for (ep in episodes) {
            for (beat in ep.beats) {
                val rel = ttsIndex["l:${ep.id}:${beat.idx}"] ?: continue
                val file = File(assets, rel)
                assertTrue("登记的 TTS 音频缺失: $rel", file.exists())
            }
        }
    }
}
