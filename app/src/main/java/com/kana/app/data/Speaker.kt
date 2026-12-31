package com.kana.app.data

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.SoundPool
import android.speech.tts.TextToSpeech
import android.util.Log
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 发音播放器（ADR-006：内置发音资源优先，不依赖设备 TTS 引擎）。
 *
 * 两层内置资源，全部打在主 APK 里（**不做成单独语音包/独立 APK**，用户只需装一个包）：
 * - 第一层 `assets/tts/index.txt`：142 个假名 → `assets/tts/<unitId>.ogg`。
 * - 第二层 `assets/tts_extra/index.txt`：例词与剧场台词 → `assets/tts_extra/<key>.ogg`，
 *   key 由 `Vocab` / `Theater` 生成（`w:<字>` 例词、`l:<集>:<拍>` 台词），与假名索引同表加载。
 *
 * 播放优先级：内置 SoundPool（低延迟、跨设备音色一致）→ 系统 TTS（仅当内置缺失）→ 静默并记录 `none`。
 */
class Speaker(context: Context) {

    companion object {
        private const val TAG = "KanaSpeaker"
        const val MAX_STREAMS = 3

        /** 可选音色键：标准 / 可爱 / 小新（离线速率-音高近似，见 notes） */
        const val VOICE_STANDARD = "standard"
        const val VOICE_CUTE = "cute"
        const val VOICE_BOCHAN = "bochan"

        /** 各音色相对基准的速率/音高系数 */
        private val VOICE_FACTORS = mapOf(
            VOICE_STANDARD to 1.00f,
            VOICE_CUTE to 1.12f,
            VOICE_BOCHAN to 0.90f,
        )

        /** 慢速倍率 */
        private const val SLOW_FACTOR = 0.75f
        private const val RATE_MIN = 0.5f
        private const val RATE_MAX = 2.0f

        /** 音色合法取值集合（备份校验/单测复用） */
        val VALID_VOICES: Set<String> = VOICE_FACTORS.keys
    }

    private val app: Context = context.applicationContext
    private val assets = app.assets

    /** 假名 → 资源文件名（仅 tts/ 目录，用于 isBundled 与 bundledCount） */
    private val kanaIndex: Map<String, String> = loadKanaIndex()

    /** 扩展 key → assets 内完整路径（例词 / 台词） */
    private val extraIndex: Map<String, String> = loadExtraIndex()

    /** 合并后的完整索引：key → assets 路径 */
    private val pathIndex: Map<String, String> =
        kanaIndex.mapValues { "tts/${it.value}" } + extraIndex

    private var soundPool: SoundPool? = null
    private val soundIds = ConcurrentHashMap<String, Int>()
    private val idToKey = HashMap<Int, String>()
    private val loadedIds = HashSet<Int>()
    private val failedIds = HashSet<Int>()
    private val loadingKeys = HashSet<String>()

    /** 当前音色系数与慢速系数（离线；由设置层下发，持久化在 settings 表） */
    @Volatile
    private var voiceFactor = VOICE_FACTORS[VOICE_STANDARD] ?: 1.0f

    @Volatile
    private var slowFactor = 1.0f

    @Volatile
    private var pendingPlay: String? = null

    // 系统 TTS：仅当内置资源缺失时兜底
    private var tts: TextToSpeech? = null
    private var systemReady = false

    /** 当前 APK 内置假名发音条数（期望 142） */
    val bundledCount: Int get() = kanaIndex.size

    /** 当前 APK 内置例词/台词发音条数 */
    val extraCount: Int get() = extraIndex.size

    /** SoundPool 已完成解码的条数（含两层） */
    val loadedCount: Int get() = synchronized(loadedIds) { loadedIds.size }

    /** SoundPool 解码失败条数（>0 表示编码/容器不被设备支持，需要降级格式） */
    val loadFailureCount: Int get() = synchronized(failedIds) { failedIds.size }

    val usingBundled: Boolean get() = pathIndex.isNotEmpty()

    /**
     * 下发音色与慢速设置。`voice` 取 [VALID_VOICES]，非法值回退标准；`slow=true` 用慢速倍率。
     * 纯离线：SoundPool rate 同时伸缩速度与音高（无独立共振峰合成，局限见 v3.8.0 notes）。
     */
    fun setAudioConfig(voice: String, slow: Boolean) {
        voiceFactor = VOICE_FACTORS[voice] ?: VOICE_FACTORS[VOICE_STANDARD] ?: 1.0f
        slowFactor = if (slow) SLOW_FACTOR else 1.0f
    }

    /** 实际播放速率（clamp 到 [RATE_MIN, RATE_MAX]）；测试与诊断可读 */
    fun effectiveRate(): Float =
        (voiceFactor * slowFactor).coerceIn(RATE_MIN, RATE_MAX)

    /** 是否具备发音能力：内置资源存在，或系统 TTS 可用 */
    var available: Boolean = pathIndex.isNotEmpty()
        private set

    /** 最近一次 speak 实际命中的来源：`bundled` / `system` / `none`（日志与测试用） */
    var lastSource: String = "none"
        private set

    /** 最近一次 speak 请求的原始文本（假名）或扩展键 */
    var lastRequested: String? = null
        private set

    /** 最近一次 speak 是否命中内置资源（不含系统 TTS 兜底） */
    var lastBundled: Boolean = false
        private set

    /** SoundPool 加载完成后是否还有待播请求（诊断用） */
    val hasPendingPlay: Boolean get() = pendingPlay != null

    init {
        if (pathIndex.isNotEmpty()) {
            startSoundPool()
        } else {
            startSystemTts()
        }
    }

    private fun loadKanaIndex(): Map<String, String> = loadIndexFile("tts/index.txt")

    private fun loadExtraIndex(): Map<String, String> {
        val raw = loadIndexFile("tts_extra/index.txt")
        // 扩展索引登记的是相对 assets 的完整路径（tts_extra/xxx.ogg），直接透传
        return raw.mapValues { (_, path) -> if (path.startsWith("tts")) path else "tts_extra/$path" }
    }

    private fun loadIndexFile(path: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        try {
            assets.open(path).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { raw ->
                    val ln = raw.trim()
                    if (ln.isEmpty() || ln.startsWith("#")) return@forEach
                    val sep = ln.indexOf('|')
                    if (sep > 0) out[ln.substring(0, sep)] = ln.substring(sep + 1)
                }
            }
        } catch (e: Exception) {
            if (path == "tts/index.txt") Log.w(TAG, "tts index missing, fallback to system TTS: $e")
        }
        return out
    }

    private fun startSoundPool() {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val pool = SoundPool.Builder()
            .setMaxStreams(MAX_STREAMS)
            .setAudioAttributes(attrs)
            .build()
        pool.setOnLoadCompleteListener { _, sampleId, status ->
            val key = idToKey[sampleId]
            if (status == 0) {
                synchronized(loadedIds) { loadedIds.add(sampleId) }
                if (key != null && pendingPlay == key) {
                    pendingPlay = null
                    runCatching { pool.play(sampleId, 1f, 1f, 1, 0, effectiveRate()) }
                }
            } else {
                synchronized(failedIds) { failedIds.add(sampleId) }
                Log.w(TAG, "sound load failed id=$sampleId key=$key status=$status")
            }
        }
        soundPool = pool
        for ((key, file) in kanaIndex) {
            try {
                val afd: AssetFileDescriptor = assets.openFd("tts/$file")
                val id = pool.load(afd, 1)
                afd.close()
                if (id != 0) {
                    soundIds[key] = id
                    idToKey[id] = key
                } else {
                    Log.w(TAG, "soundPool.load returned 0 for tts/$file")
                }
            } catch (e: Exception) {
                Log.w(TAG, "open tts asset failed tts/$file: $e")
            }
        }
    }

    /** 懒加载一条扩展发音（例词 / 台词）；重复请求会去重，解码完成后自动补播 */
    private fun ensureLoaded(key: String) {
        val pool = soundPool ?: return
        val path = pathIndex[key] ?: return
        synchronized(loadingKeys) {
            if (soundIds.containsKey(key) || !loadingKeys.add(key)) return
        }
        try {
            val afd: AssetFileDescriptor = assets.openFd(path)
            val id = pool.load(afd, 1)
            afd.close()
            if (id != 0) {
                soundIds[key] = id
                idToKey[id] = key
            } else {
                Log.w(TAG, "soundPool.load returned 0 for $path")
            }
        } catch (e: Exception) {
            Log.w(TAG, "open extra tts asset failed $path: $e")
        }
    }

    private fun startSystemTts() {
        tts = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val r = tts?.setLanguage(Locale.JAPANESE)
                systemReady = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                available = systemReady
                if (systemReady) tts?.setSpeechRate(0.85f)
            }
        }
    }

    /** 规范化文本：NFC 合并组合浊音、去首尾空白 */
    internal fun normalize(text: String): String =
        Normalizer.normalize(text.trim(), Normalizer.Form.NFC)

    /** 该文本是否有内置假名发音 */
    fun isBundled(text: String): Boolean = kanaIndex.containsKey(normalize(text))

    /** 该扩展键（例词/台词）是否有内置发音 */
    fun hasKey(key: String): Boolean = extraIndex.containsKey(normalize(key))

    /** 播放单个假名（或任意日文文本：有内置资源走内置，否则走兜底系统 TTS） */
    fun speak(text: String) = playResolved(normalize(text), text)

    /** 播放例词：`w:<字>` */
    fun speakWord(wordId: String) = speakKey("w:$wordId")

    /** 播放剧场台词：`l:<集>:<拍>` */
    fun speakLine(episodeId: String, beat: Int) = speakKey("l:$episodeId:$beat")

    /**
     * 按扩展键播放（例词 / 台词）。内置缺失时只记录 `none`，不读 key 本身。
     */
    fun speakKey(key: String) {
        val k = normalize(key)
        lastRequested = k
        if (pathIndex.containsKey(k)) ensureLoaded(k)
        val id = soundIds[k]
        val pool = soundPool
        if (pool != null && id != null) {
            lastBundled = true
            lastSource = "bundled"
            val loaded = synchronized(loadedIds) { loadedIds.contains(id) }
            if (loaded) {
                runCatching { pool.play(id, 1f, 1f, 1, 0, effectiveRate()) }
            } else {
                pendingPlay = k
            }
            return
        }
        lastBundled = false
        lastSource = "none"
    }

    private fun playResolved(key: String, spokenText: String) {
        if (pathIndex.containsKey(key)) ensureLoaded(key)
        val id = soundIds[key]
        val pool = soundPool
        lastRequested = spokenText
        if (pool != null && id != null) {
            lastBundled = true
            lastSource = "bundled"
            val loaded = synchronized(loadedIds) { loadedIds.contains(id) }
            if (loaded) {
                runCatching { pool.play(id, 1f, 1f, 1, 0, effectiveRate()) }
            } else {
                pendingPlay = key
            }
            return
        }
        lastBundled = false
        if (systemReady) {
            lastSource = "system"
            tts?.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, "kana-${spokenText.hashCode()}")
        } else {
            lastSource = "none"
        }
    }

    fun shutdown() {
        pendingPlay = null
        runCatching { soundPool?.release() }
        soundPool = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        systemReady = false
    }
}
