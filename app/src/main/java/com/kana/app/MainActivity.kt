package com.kana.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.kana.app.data.ContentRepository
import com.kana.app.data.KanaDb
import com.kana.app.data.Repo
import com.kana.app.data.Sfx
import com.kana.app.data.Speaker
import com.kana.app.data.Voice
import com.kana.app.ui.BackupHooks
import com.kana.app.ui.KanaGate
import com.kana.app.ui.KanaTheme

class MainActivity : ComponentActivity() {

    private lateinit var speaker: Speaker
    private lateinit var voice: Voice
    private lateinit var repo: Repo

    /** 仅供真机 instrumentation 测试：绕过系统文件选择器，直接走与 SAF 回调相同的进度备份代码路径 */
    internal val backupHooks = BackupHooks()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 固定浅色卡通主题：显式禁止系统「强制深色」把奶油底色压暗、把动态文字洗白（MIUI 12 实测缺陷）
        ForceDarkGuard.install(window.decorView)
        val units = ContentRepository.load(this)
        repo = Repo(KanaDb(applicationContext))
        // v3.1 迁移：旧版本默认"进小剧场自动播放"，用户实测"一进去就自己快放、退不回来"。
        // 从这一版起默认手动开演；只在第一次升级时把残留的显式开关归位，之后尊重用户自己的选择。
        if (repo.getSetting("mig_autoplay_v31", "") != "done") {
            repo.setSetting("theater_autoplay", "0")
            repo.setSetting("mig_autoplay_v31", "done")
        }
        speaker = Speaker(this)
        voice = Voice(this)
        // v0.8.0：原创合成 BGM / 音效（按家长设置开关；首次启动先过儿童隐私告知闸门）
        Sfx.init(this)
        Sfx.configure(repo.getSetting("bgm", "1") != "0", repo.getSetting("sfx", "1") != "0")

        setContent {
            KanaTheme {
                KanaGate(units, repo, speaker, voice, onExit = { finish() }, backupHooks = backupHooks)
            }
        }
    }

    /** 仅供测试读取：自动发音是否真的触发（lastRequested / lastSource / isBundled） */
    internal val audioForTest: Speaker get() = speaker

    override fun onResume() {
        super.onResume()
        Sfx.setForeground(true)
        // AndroidComposeView 是惰性创建的：onResume / 重新回到前台时整棵树已就绪，再兜底刷一遍
        ForceDarkGuard.disableTree(window.decorView)
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) ForceDarkGuard.disableTree(window.decorView)
    }

    override fun onPause() {
        super.onPause()
        Sfx.setForeground(false)
    }

    override fun onDestroy() {
        speaker.shutdown()
        voice.release()
        Sfx.release()
        super.onDestroy()
    }
}
