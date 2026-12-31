package com.kana.app.data

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.util.Log
import java.lang.ref.WeakReference

/**
 * 原创合成 BGM / 音效（v0.8.0 商业版）。
 *
 * 音频素材全部由 `tools/audio_gen.py` 用纯数学合成生成（不引用任何第三方音乐/音效库），
 * 打包在 `assets/audio/`，不联网、无版权授权问题：
 * - `bgm_main.ogg`：35 秒 C 大调循环背景音乐
 * - `sfx_correct / sfx_wrong / sfx_star / sfx_tap / sfx_unlock`
 *
 * 所有系统音频调用均做异常兜底（静默失败）：在单元测试 / 静音设备上不影响业务流程。
 */
object Sfx {

    private const val TAG = "KanaSfx"
    private val SFX_NAMES = listOf("correct", "wrong", "star", "tap", "unlock")

    // 弱引用持有 ApplicationContext，避免静态字段强引用 Context 造成泄漏（StaticFieldLeak）
    private var appRef: WeakReference<Context>? = null
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val holders = ArrayList<AssetFileDescriptor>()
    private var bgm: MediaPlayer? = null

    /** 家长设置：背景音乐 / 音效开关（默认都开） */
    var bgmWanted: Boolean = true
        private set
    var sfxWanted: Boolean = true
        private set

    /** 前台状态：退到后台时暂停 BGM，回到前台恢复 */
    private var foreground = true

    val ready: Boolean get() = pool != null

    fun init(context: Context) {
        if (pool != null) return
        val ctx = context.applicationContext
        appRef = WeakReference(ctx)
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val p = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
            for (n in SFX_NAMES) {
                val afd = ctx.assets.openFd("audio/sfx_$n.ogg")
                holders += afd
                ids[n] = p.load(afd, 1)
            }
            pool = p
        }.onFailure { Log.w(TAG, "sfx init failed: $it") }
    }

    /** 读取家长设置并应用（bgm / sfx 开关） */
    fun configure(bgmOn: Boolean, sfxOn: Boolean) {
        bgmWanted = bgmOn
        sfxWanted = sfxOn
        syncBgm()
    }

    fun setForeground(active: Boolean) {
        foreground = active
        syncBgm()
    }

    fun play(name: String) {
        if (!sfxWanted) return
        val p = pool ?: return
        val id = ids[name] ?: return
        runCatching { p.play(id, 0.9f, 0.9f, 1, 0, 1f) }
    }

    private fun syncBgm() {
        val ctx = appRef?.get() ?: return
        runCatching {
            if (bgmWanted && foreground) {
                if (bgm == null) {
                    val mp = MediaPlayer()
                    ctx.assets.openFd("audio/bgm_main.ogg").use { afd ->
                        mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                    mp.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    mp.isLooping = true
                    mp.setVolume(0.30f, 0.30f)
                    mp.prepare()
                    bgm = mp
                }
                val mp = bgm
                if (mp != null && !mp.isPlaying) mp.start()
            } else {
                bgm?.let { if (it.isPlaying) it.pause() }
            }
        }.onFailure { Log.w(TAG, "bgm failed: $it") }
    }

    fun release() {
        runCatching { bgm?.release() }
        bgm = null
        runCatching { pool?.release() }
        pool = null
        ids.clear()
        for (h in holders) runCatching { h.close() }
        holders.clear()
    }
}