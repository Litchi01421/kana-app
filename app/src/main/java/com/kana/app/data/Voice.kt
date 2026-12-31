package com.kana.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * 剧场配音播放器（v0.9）—— **顺序播放 + 真实时长驱动**。
 *
 * 旧版把台词交给 SoundPool，多拍并发时同一时刻会有 2~3 条语音叠在一起（用户听到的"抢拍"），
 * 而且分镜推进用的是写死的 delay，和语音长度无关，所以画面永远比配音快或慢。
 *
 * 这里的做法：
 * 1. **单声道闸门**：Mutex 保证同一时刻只有一条在播，新的一条一定先 stop 掉旧的；
 * 2. **时长即节拍**：`durations.txt` 是构建期用 ffprobe 量出来的真实毫秒数，
 *    `speakAndWait()` 挂起到播放结束才返回，动画推进完全跟着声音走；
 * 3. 被打断（用户点"下一拍"）时立刻 resume，不会留下正在发声的尾巴。
 *
 * 资源缺失或解码失败时退化为"按字数估算时长 + 静音等待"，保证 CI / 无音频环境仍能跑通。
 */
class Voice(context: Context) {

    companion object {
        private const val TAG = "KanaVoice"
        private const val DIR = "tts_extra2"
        private const val MIN_GAP = 90L      // 句间留白，避免两句黏在一起
    }

    private val app = context.applicationContext
    private val index: Map<String, String> = runCatching {
        app.assets.open("$DIR/index.txt").bufferedReader().useLines { seq ->
            seq.filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val p = line.split("|")
                    if (p.size == 2) p[0] to "$DIR/${p[1]}" else null
                }.toMap()
        }
    }.getOrDefault(emptyMap())

    private val durations: Map<String, Long> = runCatching {
        app.assets.open("$DIR/durations.txt").bufferedReader().useLines { seq ->
            seq.filter { it.isNotBlank() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val p = line.split("|")
                    p.getOrNull(0)?.let { k -> k to (p.getOrNull(1)?.toLongOrNull() ?: 0L) }
                }.toMap()
        }
    }.getOrDefault(emptyMap())

    private val mutex = Mutex()
    private var player: MediaPlayer? = null
    private var waiter: CancellableContinuation<Long>? = null
    private val active = ConcurrentHashMap<String, Boolean>()

    val ready: Boolean get() = index.isNotEmpty()

    /** 该 key 是否内置了配音 */
    fun has(key: String): Boolean = index.containsKey(key)

    /** 该句的真实时长（毫秒）；缺失时按字数估算 */
    fun durationOf(key: String, fallbackText: String = ""): Long =
        durations[key]?.takeIf { it > 0 } ?: estimate(fallbackText)

    fun estimate(text: String): Long {
        val kanaish = text.count { it in '\u3040'..'\u30FF' || it == 'ー' || it == '、' || it == '。' }
        return (kanaish * 190L + 420L).coerceIn(600L, 6000L)
    }

    /**
     * 播放一句并**挂起直到播放结束**。返回实际占用时长（毫秒）。
     * 调用方据此推进分镜，画面与配音因此严格同步。
     */
    suspend fun speakAndWait(key: String, text: String = ""): Long = mutex.withLock {
        val ms = durationOf(key, text)
        val path = index[key]
        if (path == null) {
            delay(ms)                      // 无配音时也保持同样的节奏
            return@withLock ms
        }
        val p = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                app.assets.openFd(path).use { afd ->
                    setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
                prepare()
            }
        }.getOrElse {
            Log.w(TAG, "prepare failed: $path ${it.message}")
            delay(ms)
            return@withLock ms
        }
        player = p
        active[key] = true
        val waited = suspendCancellableCoroutine { cont ->
            waiter = cont
            p.setOnCompletionListener { if (cont.isActive) cont.resume(ms) }
            p.setOnErrorListener { _, _, _ ->
                if (cont.isActive) cont.resume(ms)
                true
            }
            runCatching { p.start() }
        }
        // 安全网：某些设备 completion 回调丢失时不让整集卡死
        if (waited == ms && p.isPlaying) {
            delay(ms + 120)
        }
        stopInternal()
        ms + MIN_GAP
    }

    /** 立即停声（用户点"下一拍" / 退出剧场 / onStop） */
    fun stop() {
        val w = waiter
        waiter = null
        if (w != null && w.isActive) runCatching { w.resume(0L) }
        stopInternal()
    }

    private fun stopInternal() {
        val p = player
        player = null
        if (p != null) runCatching {
            if (p.isPlaying) p.stop()
            p.release()
        }
        active.clear()
    }

    fun release() = stop()
}
