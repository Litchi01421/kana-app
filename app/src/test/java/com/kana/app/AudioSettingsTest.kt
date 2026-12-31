package com.kana.app

import com.kana.app.core.Backup
import com.kana.app.data.Speaker
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * v3.8.0 音色 / 慢速设置验收（纯 JVM）：
 * - `voice` / `slow` 在备份导出白名单内；
 * - 合法取值可随备份 round-trip；非法音色 / 慢速取值被拒绝；
 * - Speaker 合法音色集合与备份允许取值一致。
 */
class AudioSettingsTest {

    private fun snap(settings: Map<String, String>) = Backup.Snapshot(
        exportedAt = 1_800_000_123_456L,
        appVersion = "3.8.0-oss",
        cards = emptyList(),
        reviews = emptyList(),
        settings = settings,
    )

    @Test
    fun voice_and_slow_are_exportable() {
        assertTrue("voice 应在备份白名单", "voice" in Backup.EXPORTABLE_SETTINGS)
        assertTrue("slow 应在备份白名单", "slow" in Backup.EXPORTABLE_SETTINGS)
    }

    @Test
    fun legal_values_roundtrip() {
        Speaker.VALID_VOICES.forEach { voice ->
            val snap = snap(mapOf("voice" to voice, "slow" to "1"))
            val back = Backup.decode(Backup.encode(snap))
            assertEquals(voice, back.settings["voice"])
            assertEquals("1", back.settings["slow"])
        }
        val slowOff = snap(mapOf("voice" to Speaker.VOICE_STANDARD, "slow" to "0"))
        assertEquals("0", Backup.decode(Backup.encode(slowOff)).settings["slow"])
    }

    /** 直接构造含指定设置项的备份 JSON（绕过编码端的静默过滤），用于严格校验解码拒绝路径。 */
    private fun rawSettings(vararg pairs: Pair<String, String>): String {
        val root = JSONObject(Backup.encode(snap(emptyMap())))
        val arr = root.getJSONObject("data").getJSONArray("settings")
        pairs.forEach { (k, v) -> arr.put(JSONArray().put(k).put(v)) }
        return root.toString()
    }

    @Test
    fun illegal_voice_is_rejected() {
        try {
            Backup.decode(rawSettings("voice" to "angry"))
            fail("非法音色应被拒绝")
        } catch (e: Backup.BackupException) {
            assertTrue(e.message?.contains("voice") == true)
        }
    }

    @Test
    fun illegal_slow_is_rejected() {
        try {
            Backup.decode(rawSettings("slow" to "2"))
            fail("非法慢速取值应被拒绝")
        } catch (e: Backup.BackupException) {
            assertTrue(e.message?.contains("slow") == true)
        }
    }
}
