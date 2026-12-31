package com.kana.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kana.app.data.ContentRepository
import com.kana.app.core.Theater
import com.kana.app.core.Vocab
import com.kana.app.data.Speaker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.Normalizer

/**
 * 内置日语发音资源（ADR-006）验收：
 * 1) 142 个字全部有登记且资源文件真实存在（OggS 魔数、非空）；
 * 2) Speaker 无需系统 TTS 即可用（available=true、usingBundled=true）；
 * 3) speak 对 142 字全部命中 bundled 路径（不依赖设备语音包）；
 * 4) 组合浊音经 NFC 归一后可命中（か + U+3099 → が）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "zh-rCN-w411dp-h891dp-xhdpi")
class BundledTtsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun every_unit_has_bundled_ogg_with_ogg_magic() {
        val units = ContentRepository.load(context)
        assertEquals(142, units.size)
        val index = HashMap<String, String>()
        context.assets.open("tts/index.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { raw ->
                val ln = raw.trim()
                if (ln.isEmpty() || ln.startsWith("#")) return@forEach
                val p = ln.split('|')
                index[p[0]] = p[1]
            }
        }
        assertEquals("index 登记条数", 142, index.size)
        val bytes = context.assets.open("tts/index.txt").readBytes().size
        assertTrue(bytes > 1000)
        var totalBytes = 0L
        for (u in units) {
            val file = index[u.ch] ?: error("缺登记：${u.ch}")
            assertEquals("${u.id}.ogg", file)
            val data = context.assets.open("tts/$file").use { it.readBytes() }
            assertTrue("${u.ch} 资源过小：${data.size}", data.size > 500)
            assertEquals("OggS", String(data, 0, 4, Charsets.US_ASCII))
            totalBytes += data.size
        }
        println("BUNDLED_TTS files=142 totalBytes=$totalBytes")
        assertTrue("发音包应控制在 400KB 内（实际 $totalBytes）", totalBytes in 100_000..400_000)
    }

    @Test
    fun speaker_is_available_without_system_tts_and_hits_bundled_for_all_142() {
        val speaker = Speaker(context)
        assertTrue("内置资源存在时 available 必须为 true", speaker.available)
        assertTrue(speaker.usingBundled)
        assertEquals(142, speaker.bundledCount)
        val units = ContentRepository.load(context)
        for (u in units) {
            assertTrue("未命中内置：${u.ch}", speaker.isBundled(u.ch))
        }
        // 全部 142 字逐个 speak：不崩。注：Robolectric 的 SoundPool 影子不真正解码（load 返回 0），
        // 因此这里只断言「不崩 + 请求被记录 + 无加载失败」；真实解码与播放由真机 device_05 断言。
        for (u in units) speaker.speak(u.ch)
        assertEquals(units.last().ch, speaker.lastRequested)
        assertEquals(0, speaker.loadFailureCount)
        assertTrue(speaker.lastSource == "bundled" || speaker.lastSource == "none")
        println("BUNDLED_TTS loads loaded=${speaker.loadedCount} failed=${speaker.loadFailureCount} lastSource=${speaker.lastSource}")
        speaker.shutdown()
    }

    @Test
    fun decomposed_dakuten_is_normalized_to_nfc_and_hits_bundled() {
        val speaker = Speaker(context)
        val decomposed = Normalizer.normalize("が", Normalizer.Form.NFD)
        assertTrue("NFD 分解后的 が 应有两个码点", decomposed.length == 2)
        assertTrue(speaker.isBundled(decomposed))
        speaker.speak(decomposed)
        assertEquals(decomposed, speaker.lastRequested)
        assertTrue(speaker.lastSource == "bundled" || speaker.lastSource == "none")
        assertEquals("が", speaker.normalize(decomposed))
        speaker.shutdown()
    }

    @Test
    fun unknown_text_does_not_crash_when_no_system_tts() {
        val speaker = Speaker(context)
        speaker.speak("こんにちは")
        // Robolectric 无系统 TTS 引擎：未知文本走兜底分支，不能崩，也不冒充内置
        assertTrue(speaker.lastSource == "system" || speaker.lastSource == "none")
        speaker.shutdown()
        Unit
    }

    @Test
    fun every_vocab_word_and_theater_line_has_bundled_ogg_in_same_apk() {
        // v0.7：135 个例词 + 46 集 × 5 拍 = 230 条台词，全部在**同一个 APK** 的 assets 里（不另装语音包）
        val index = HashMap<String, String>()
        context.assets.open("tts_extra/index.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.forEach { raw ->
                val ln = raw.trim()
                if (ln.isEmpty() || ln.startsWith("#")) return@forEach
                val p = ln.split('|')
                index[p[0]] = p[1]
            }
        }
        val expectedWord = Vocab.all.map { "w:${it.id}" }.toSet()
        val expectedLine = Theater.episodes.flatMap { ep -> ep.lines.indices.map { "l:${ep.id}:$it" } }.toSet()
        val expected = expectedWord + expectedLine
        assertEquals("登记条数应覆盖全部例词与台词", expected.size, index.size)
        assertEquals("不应有重复 key", index.size, index.keys.size)
        var total = 0L
        for (key in expected) {
            val path = index[key] ?: error("缺登记：$key")
            assertTrue("$key 未指向 tts_extra/：$path", path.startsWith("tts_extra/"))
            val data = context.assets.open(path).use { it.readBytes() }
            assertTrue("$key 资源过小：${data.size}", data.size > 500)
            assertEquals("OggS", String(data, 0, 4, Charsets.US_ASCII))
            total += data.size
        }
        println("EXTRA_TTS files=${expected.size} totalBytes=$total")
        assertTrue("例词+台词语音应控制在 4MB 内（实际 $total）", total in 1_000_000..4_000_000)
    }

    @Test
    fun speaker_resolves_extra_keys_and_reports_counts() {
        val speaker = Speaker(context)
        assertEquals(142, speaker.bundledCount)
        assertTrue("扩展发音条数应 ≥350（例词 135 + 台词 230）", speaker.extraCount >= 350)
        val word = Vocab.all.first()
        assertTrue("例词发音缺失：${word.id}", speaker.hasKey(Theater.wordKey(word)))
        val ep = Theater.episodes.first()
        assertTrue(speaker.hasKey(Theater.lineKey(ep, 0)))
        speaker.speakWord(word.id)
        assertEquals(Theater.wordKey(word), speaker.lastRequested)
        speaker.speakLine(ep.id, 2)
        assertEquals(Theater.lineKey(ep, 2), speaker.lastRequested)
        assertTrue(speaker.lastSource == "bundled" || speaker.lastSource == "none")
        speaker.shutdown()
    }
}
