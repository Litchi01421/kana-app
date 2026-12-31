package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.Anime2
import com.kana.app.core.Beat
import com.kana.app.core.Episode
import com.kana.app.core.Romaji
import com.kana.app.core.StageFx
import com.kana.app.data.Repo
import com.kana.app.data.Sfx
import com.kana.app.data.Voice
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** v4.1.0：按界面语言取例词释义（zh-CN / en / zh-TW / ja 四语，无中文回退）。 */
@Composable
private fun episodeWordGloss(ep: Episode): String = when (currentAppLanguage()) {
    AppLanguage.EN -> ep.wordEn
    AppLanguage.ZH_TW -> ep.wordTw
    AppLanguage.JA -> ep.wordJa
    AppLanguage.ZH, AppLanguage.SYSTEM -> ep.wordCn
}

/** v4.1.0：按界面语言取短语释义。 */
@Composable
private fun episodePhraseGloss(ep: Episode): String = when (currentAppLanguage()) {
    AppLanguage.EN -> ep.phraseEn
    AppLanguage.ZH_TW -> ep.phraseTw
    AppLanguage.JA -> ep.phraseJa
    AppLanguage.ZH, AppLanguage.SYSTEM -> ep.phraseCn
}

/** v4.1.0：按界面语言取单拍释义。 */
@Composable
private fun beatGloss(beat: Beat): String = when (currentAppLanguage()) {
    AppLanguage.EN -> beat.en
    AppLanguage.ZH_TW -> beat.tw
    AppLanguage.JA -> beat.ja
    AppLanguage.ZH, AppLanguage.SYSTEM -> beat.cn
}

/**
 * v1.0「蜡笔小新 · 假名小剧场」—— 整屏重写。
 *
 * 对应用户这一轮的差评，逐条修：
 *  1. **卡顿 / 人物割裂** → 不再用位图序列帧。角色改为 [KanaActor] 矢量骨架实时插值绘制：
 *     每一帧按相位重算手脚角度、弹跳和口型，整只角色一次画完，不存在拼贴缝，也不解码位图。
 *  2. **全日文看不懂** → 每句台词三行：**日文假名（大字）+ 罗马音 + 中文大字**；
 *     互动提示、按钮、结算全部中文优先（「下一句」「找出今天学的字」「和小新一起喊」）。
 *  3. **秃头小新 / 其他角色不见了** → 用 [Cast] 重画的 10 个角色：小新（黑短发包住整个头顶）、
 *     小白、风间、妮妮、正男、阿呆、美冴、广志、小葵、吉永老师；每集按 charId 让对应角色上台，
 *     小新和小白固定陪场。
 *  4. **收费功能** → 全部 46 集免费，无会员、无锁集、无内购；页脚标注「开源免费」。
 */
@Composable
fun TheaterScreen(
    repo: Repo,
    voice: Voice,
    speakEnabled: Boolean,
    onBack: () -> Unit,
) {
    val done = remember {
        mutableStateListOf<String>().apply { addAll(readDone(repo)) }
    }
    var openId by remember { mutableStateOf<String?>(null) }
    // v3.1：默认**手动**（用户抱怨"一进去就自动播放"）；速度档默认"标准"
    var auto by remember { mutableStateOf(repo.getSetting("theater_autoplay", "0") != "0") }
    var speak by remember { mutableStateOf(speakEnabled) }
    var speed by remember { mutableIntStateOf(repo.getSetting("theater_speed", "1").toIntOrNull()?.coerceIn(0, 2) ?: 1) }

    val current = openId?.let { Anime2.byId(it) }
    if (current == null) {
        TheaterHub(
            done = done,
            auto = auto,
            speak = speak,
            onAuto = {
                auto = it
                repo.setSetting("theater_autoplay", if (it) "1" else "0")
            },
            onSpeak = { speak = it },
            onBack = onBack,
            onPlay = { ep -> openId = ep.id },
        )
    } else {
        val idx = Anime2.episodes.indexOfFirst { it.id == current.id }
        TheaterPlayer(
            ep = current,
            auto = auto,
            voice = voice,
            speak = speak,
            speed = speed,
            onAutoToggle = {
                auto = it
                repo.setSetting("theater_autoplay", if (it) "1" else "0")
            },
            onSpeed = {
                speed = it
                repo.setSetting("theater_speed", it.toString())
            },
            onSpeakToggle = { speak = it },
            onFinished = {
                if (done.none { d -> d == current.id }) {
                    done.add(current.id)
                    repo.setSetting("theater_done", done.joinToString(","))
                    repo.appendEvent("THEATER", current.id, JSONObject().put("beats", current.beats.size))
                }
            },
            onNext = {
                val next = Anime2.episodes.getOrNull(idx + 1)
                openId = next?.id
            },
            onExit = { openId = null },
        )
    }
}

private fun readDone(repo: Repo): List<String> =
    repo.getSetting("theater_done", "").split(",").filter { it.isNotBlank() }

// ───────────────────────────────────────────────────────────── Hub

@Composable
private fun TheaterHub(
    done: List<String>,
    auto: Boolean,
    speak: Boolean,
    onAuto: (Boolean) -> Unit,
    onSpeak: (Boolean) -> Unit,
    onBack: () -> Unit,
    onPlay: (Episode) -> Unit,
) {
    val c = Wa.c
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Shin.Paper, Shin.PaperDeep, Color(0xFFFBE3C8))))
            .padding(horizontal = 14.dp)
    ) {
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.common_back), tint = c.textPrimary)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.theater_hub_title), fontSize = 19.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                Text("しんちゃんの かな シアター", fontSize = 11.sp, color = Shin.TomatoDark)
            }
            KanaActor(Actor.SHIN, Act.WAVE, Modifier.size(46.dp, 60.dp))
        }

        // ── 顶部活体横幅：小新 + 小白 + 追更进度
        Box(
            Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Brush.horizontalGradient(listOf(Color(0xFF9FD8F3), Color(0xFFE7F5FC), Color(0xFFFFF1C9))))
        ) {
            Canvas(Modifier.fillMaxSize()) {
                // 草坡
                drawOval(Color(0xFF9ED27A), Offset(-size.width * 0.1f, size.height * 0.72f), androidx.compose.ui.geometry.Size(size.width * 1.3f, size.height * 0.8f))
            }
            Column(Modifier.padding(start = 14.dp, top = 10.dp).fillMaxWidth(0.56f)) {
                Text(
                    stringResource(R.string.theater_series_tag),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF2E5A72),
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(Color(0x66FFFFFF))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((done.size / 46f).coerceIn(0.02f, 1f))
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(Shin.Tomato)
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(pluralStringResource(R.plurals.theater_watched, done.size, done.size, Anime2.episodes.size), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Shin.Ink)
            }
            // 向日葵班的小伙伴 + 小白：小剧场不是只有小新一个人
            Row(
                Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                KanaActor(Actor.SHIRO, Act.IDLE, Modifier.size(34.dp, 32.dp))
                KanaActor(Actor.BO, Act.IDLE, Modifier.size(26.dp, 36.dp))
                KanaActor(Actor.MASAO, Act.IDLE, Modifier.size(26.dp, 36.dp))
                KanaActor(Actor.NENE, Act.IDLE, Modifier.size(28.dp, 38.dp))
                KanaActor(Actor.KAZAMA, Act.IDLE, Modifier.size(28.dp, 38.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            HubToggle(stringResource(R.string.theater_autoplay), auto, Shin.Grass) { onAuto(!auto) }
            HubToggle(stringResource(R.string.theater_voice), speak, Shin.Sky) { onSpeak(!speak) }
            Spacer(Modifier.weight(1f))
            Text(stringResource(R.string.theater_all_free), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F8A3A))
        }
        Spacer(Modifier.height(8.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f).testTag("theaterGrid"),
        ) {
            items(Anime2.episodes) { ep ->
                EpisodeCard(ep = ep, seen = done.any { it == ep.id }, onClick = { onPlay(ep) })
            }
        }
        Text(
            stringResource(R.string.theater_hub_intro),
            fontSize = 11.sp,
            color = c.textSecondary,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun HubToggle(label: String, on: Boolean, tint: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minHeight = 44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) tint.copy(alpha = 0.85f) else Color(0xFFE9D8BE))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (on) "● " else "○ ") + label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (on) Shin.Ink else Color(0xFF7A6552),
        )
    }
}

@Composable
private fun EpisodeCard(ep: Episode, seen: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .testTag("ep_${ep.id}")
            .aspectRatio(0.78f)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        if (!artScene2(ep.scene.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())) {
            Box(Modifier.fillMaxSize().background(Shin.Sky.copy(alpha = 0.35f)))
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0x22000000), Color(0x44000000), Color(0xB3000000))))
        )
        // v2.0：每集的主角立绘直接出现在格子上——风间 / 妮妮 / 正男 / 阿呆 / 美冴 / 广志 / 小葵 / 吉永老师 / 小白轮番登场
        KanaActor(
            Actor.of(ep.charId),
            Act.IDLE,
            Modifier.align(Alignment.BottomEnd).padding(end = 2.dp, bottom = 2.dp).size(46.dp, 56.dp),
            // 目录格子里的十几张小立绘不空转：每张一个无限动画在真机上就是十几路帧时钟，卡且耗电
            playing = false,
        )
        Column(
            Modifier.fillMaxSize().padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("%02d".format(ep.no), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.9f))
                Spacer(Modifier.weight(1f))
                if (seen) Icon(Icons.Filled.Star, stringResource(R.string.theater_a11y_seen), tint = Shin.Butter, modifier = Modifier.size(14.dp))
            }
            Column(Modifier.padding(end = 34.dp)) {
                Text(ep.kana, fontSize = 32.sp, fontWeight = FontWeight.Black, color = Color.White)
                Text("${ep.word} · ${episodeWordGloss(ep)}", fontSize = 11.sp, color = Color.White, maxLines = 1)
            }
        }
    }
}

// ────────────────────────────────────────────────────────── Player
//
// v3.1 播放器重写：用户这两条差评的正面回答
//  ·「一进去就自动播放，速度非常快且无法回退」→ 进集**默认不自动播**，停在「▶ 开演」；
//    「◀ 上一句」可回退、8 个进度点可点跳转、字幕牌可「再听这一句」、自动播放可随时关；
//    每拍之间有 preRoll（镜头到位）+ hold（留白），不再是语音一走完就硬切下一拍。
//  ·「动画效果还是太差了，粗制滥造」→ 交给 [StageView] 的导演层（每拍一镜 + 冲击帧 + 视差）。

private enum class Phase { READY, PLAYING, INTERACT, END }

/** 每拍开演前的镜头到位时间 + 播完后的留白（按速度档） */
private fun preRollMs(speed: Int): Int = when (speed) {
    0 -> 640
    1 -> 420
    else -> 240
}

private fun holdMs(speed: Int): Int = when (speed) {
    0 -> 2800
    1 -> 1600
    else -> 820
}

@Composable
private fun TheaterPlayer(
    ep: Episode,
    auto: Boolean,
    speak: Boolean,
    speed: Int,
    voice: Voice,
    onSpeakToggle: (Boolean) -> Unit,
    onAutoToggle: (Boolean) -> Unit,
    onSpeed: (Int) -> Unit,
    onFinished: () -> Unit,
    onNext: () -> Unit,
    onExit: () -> Unit,
) {
    val res = LocalContext.current.resources
    val beats = ep.beats
    val last = beats.lastIndex
    var step by remember(ep.id) { mutableIntStateOf(0) }
    var runId by remember(ep.id) { mutableIntStateOf(0) }
    var phase by remember(ep.id) { mutableStateOf(Phase.READY) }
    var stars by remember(ep.id) { mutableIntStateOf(0) }
    var showInteract by remember(ep.id) { mutableStateOf(false) }
    var finished by remember(ep.id) { mutableStateOf(false) }
    val answered = remember(ep.id) { mutableStateListOf<Int>() }
    val interactSignal = remember(ep.id) { Channel<Unit>(Channel.CONFLATED) }
    val shot = remember(ep.id) { Animatable(1f) }

    val beat = beats.getOrNull(step) ?: beats.last()
    val kind = Director.kindOf(beat.idx, beat.interact)
    val beatKey = "l:${ep.id}:$step"
    val beatDurMs = (preRollMs(speed) + voice.durationOf(beatKey, beat.tts) + 260L).toInt()

    // 协程里要读最新值：开关/速度中途改也要生效（不能捕获启动时的旧值）
    val autoS by rememberUpdatedState(auto)
    val speakS by rememberUpdatedState(speak)
    val holdS by rememberUpdatedState(holdMs(speed))
    val preS by rememberUpdatedState(preRollMs(speed))

    fun endOnce() {
        if (!finished) {
            finished = true
            phase = Phase.END
            onFinished()
        }
    }

    // 进集：只有"自动播放"开着才自己开演；默认手动，一进来不会自己跑
    LaunchedEffect(ep.id) { if (auto) runId = 1 }

    // 镜头时间轴：一拍一次 0→1，镜头参数由 Director 按 t 连续求值
    LaunchedEffect(ep.id, step, runId, beatDurMs) {
        if (runId == 0) {
            shot.snapTo(1f)
            return@LaunchedEffect
        }
        shot.snapTo(0f)
        shot.animateTo(1f, tween(beatDurMs.coerceAtLeast(360), easing = LinearEasing))
    }

    // 唯一演出协程：同一时刻只有它推进节拍，seek / 回退 / 重听都会取消并重启这一拍
    LaunchedEffect(ep.id, step, runId) {
        if (runId == 0) return@LaunchedEffect
        val b = beats[step]
        phase = Phase.PLAYING
        showInteract = false
        try {
            delay(preS.toLong())
            if (speakS) {
                voice.speakAndWait(beatKey, b.tts)
            } else {
                delay(voice.durationOf(beatKey, b.tts))
            }
            if (b.interact != "NONE" && answered.none { it == step }) {
                showInteract = true
                phase = Phase.INTERACT
                interactSignal.receive()
                showInteract = false
                if (answered.none { it == step }) {
                    answered.add(step)
                    stars += 1
                }
            }
            phase = Phase.READY
            if (autoS) {
                delay(holdS.toLong())
                // 留白期间用户可能点了「⚡自动 关」：必须再确认一次，否则会偷偷多走一拍
                if (autoS) {
                    if (step < last) {
                        step += 1
                        runId += 1
                    } else {
                        endOnce()
                    }
                }
            }
        } finally {
            voice.stop()
        }
    }

    fun startOrNext() {
        when (phase) {
            Phase.END -> onNext()
            Phase.INTERACT -> interactSignal.trySend(Unit)
            else -> {
                voice.stop()
                if (runId == 0) {
                    // 还没开演：点「下一句」直接进下一句（第 1 句留在原地可点「▶ 开演」听）
                    if (step < last) step += 1
                    runId = 1
                } else if (step < last) {
                    step += 1
                    runId += 1
                } else {
                    endOnce()
                }
            }
        }
    }

    fun prev() {
        if (step == 0 && runId == 0) return
        voice.stop()
        if (step > 0) step -= 1
        runId = 1
    }

    fun seek(i: Int) {
        if (i == step && runId > 0) return
        voice.stop()
        step = i.coerceIn(0, last)
        runId = 1
    }

    fun replay() {
        voice.stop()
        runId += 1
    }

    Column(Modifier.fillMaxSize().background(Shin.Paper)) {
        Row(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    voice.stop()
                    onExit()
                },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Filled.ArrowBack, stringResource(R.string.theater_exit), tint = Shin.Ink)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.theater_ep_title, ep.no, ep.kana), fontSize = 15.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                Text("${ep.word} · ${episodeWordGloss(ep)}", fontSize = 11.sp, color = Shin.TomatoDark)
            }
            IconButton(onClick = { onSpeakToggle(!speak) }, modifier = Modifier.size(44.dp)) {
                Icon(
                    if (speak) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                    stringResource(if (speak) R.string.theater_voice_off else R.string.theater_voice_on),
                    tint = if (speak) Shin.Tomato else Color(0xFF9C8875),
                )
            }
        }

        Box(Modifier.fillMaxWidth().weight(1f)) {
            StageView(
                ep = ep,
                beat = beat,
                kind = kind,
                t = shot.value,
                speaking = phase == Phase.PLAYING || phase == Phase.READY,
                // 只有真正在播时才驱动角色帧动画：静止态不空转，既省电，
                // 也让仪器化测试的 waitForIdle 能在「进集未开演」这一屏正常返回（否则永远等不到空闲）
                animating = phase == Phase.PLAYING,
                modifier = Modifier.fillMaxSize(),
            )
            // 进集未开演：画面压暗一层、中央一个"播放器式"开演键，清清楚楚"要点才播"
            if (runId == 0) {
                Box(Modifier.fillMaxSize().background(Color(0x1A23324A)))
                Column(
                    Modifier.align(Alignment.Center).padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .shadow(10.dp, RoundedCornerShape(50))
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xF7FFFFFF))
                            .semantics { contentDescription = res.getString(R.string.theater_start) }
                            .clickable { runId = 1 }
                            .padding(horizontal = 30.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(stringResource(R.string.theater_start_btn), fontSize = 23.sp, fontWeight = FontWeight.Black, color = Shin.TomatoDark)
                    }
                    Spacer(Modifier.height(9.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xD9FFFFFF))
                            .padding(horizontal = 11.dp, vertical = 4.dp)
                    ) {
                        Text(
                            stringResource(R.string.theater_start_hint),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Shin.Ink.copy(alpha = 0.72f),
                        )
                    }
                }
            }
        }

        BeatPanel(
            ep = ep,
            beat = beat,
            step = step,
            total = beats.size,
            phase = phase,
            stars = stars,
            progress = shot.value,
            showInteract = showInteract,
            onSeek = { seek(it) },
            onReplay = { replay() },
            onInteractDone = { interactSignal.trySend(Unit) },
        )

        if (phase == Phase.END) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CtrlButton(stringResource(R.string.theater_replay), Shin.Sky, Color.White, Modifier.weight(1f)) {
                    voice.stop()
                    stars = 0
                    answered.clear()
                    finished = false
                    step = 0
                    runId = 1
                }
                CtrlButton(stringResource(R.string.theater_next_ep), Shin.Tomato, Color.White, Modifier.weight(1f)) { onNext() }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CtrlButton(
                    label = stringResource(R.string.theater_prev_line),
                    fill = Color(0xFFEDE0CB),
                    ink = Shin.Ink,
                    enabled = !(step == 0 && runId == 0),
                ) { prev() }
                CtrlButton(
                    label = stringResource(R.string.theater_next_line),
                    fill = Shin.Butter,
                    ink = Shin.Ink,
                    big = true,
                    modifier = Modifier.weight(1f),
                ) { startOrNext() }
                CtrlButton(
                    label = stringResource(if (auto) R.string.theater_auto_on else R.string.theater_auto_off),
                    fill = if (auto) Shin.Grass else Color(0xFFEDE0CB),
                    ink = Shin.Ink,
                ) { onAutoToggle(!auto) }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.theater_step, step + 1, beats.size),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Shin.Ink.copy(alpha = 0.65f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "· " + shotHintText(LocalContext.current.resources, kind),
                    fontSize = 11.sp,
                    color = Shin.SkyDeep.copy(alpha = 0.85f),
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                SpeedChip(stringResource(R.string.theater_speed_slow), speed == 0) { onSpeed(0) }
                Spacer(Modifier.width(4.dp))
                SpeedChip(stringResource(R.string.theater_speed_normal), speed == 1) { onSpeed(1) }
                Spacer(Modifier.width(4.dp))
                SpeedChip(stringResource(R.string.theater_speed_fast), speed == 2) { onSpeed(2) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SpeedChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) Shin.Sky.copy(alpha = 0.9f) else Color(0xFFF0E5D2))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 11.sp,
            fontWeight = if (on) FontWeight.Black else FontWeight.Bold,
            color = if (on) Color.White else Color(0xFF7A6552),
        )
    }
}

// ─────────────────────────────────────────────────────────── Stage
//
// 导演层：一拍一镜。背景按 Shot.zoom 全量位移，角色层只吃 45% 形成视差；
// 冲击帧（白闪）+ 集中线 + 脚下阴影 + 角色起伏，让每一拍看起来"是一集动画的其中一镜"。

@Composable
private fun StageView(
    ep: Episode,
    beat: Beat,
    kind: BeatKind,
    t: Float,
    speaking: Boolean,
    animating: Boolean,
    modifier: Modifier,
) {
    val density = LocalDensity.current.density
    // v3.2.0「减少动画」：家长在设置里关掉动效后，镜头退回静止全景（无推拉/抖动/白闪/集中线/拟声弹跳），
    // 只保留逐拍切换的静态画面与字幕；导演层的分镜逻辑本身不变。
    val calm = KanaMotion.calm
    val shot = Director.shot(kind, t).let { if (calm) Director.calm(it) else it }
    // 集中线呼吸：用**有限**动画（两次起伏后停在 0.36）——
    // 无限动画会每帧请求重组，真机 Compose 的 waitForIdle 会一直等不到空闲，仪器化测试直接挂死。
    val lineAmt = remember { Animatable(0f) }
    LaunchedEffect(kind, beat.interact, calm) {
        val held = kind == BeatKind.SHOUT || beat.interact == "TAP"
        if (calm || !held) {
            lineAmt.snapTo(0f)
            return@LaunchedEffect
        }
        lineAmt.snapTo(0.30f)
        lineAmt.animateTo(0.52f, tween(760, easing = LinearEasing))
        lineAmt.animateTo(0.30f, tween(760, easing = LinearEasing))
        lineAmt.animateTo(0.42f, tween(700, easing = LinearEasing))
    }
    val act = actOf(beat.mood)
    val intense = act == Act.CHEER || act == Act.SURPRISE || kind == BeatKind.SHOUT
    val partnerAct = when (act) {
        Act.CHEER -> Act.CHEER
        Act.WAVE -> Act.WAVE
        Act.TALK -> Act.TALK
        Act.RUN -> Act.RUN
        Act.SURPRISE -> Act.SURPRISE
        else -> Act.IDLE
    }
    // 震动：两个不同频率叠加，避免机械感
    val shakeX = sin(t * 149f) * shot.shake
    val shakeY = sin(t * 191f + 1.3f) * shot.shake * 0.6f

    Box(modifier.clipToBounds()) {
        // ① 背景（全量镜头）
        artScene2(
            ep.scene.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = shot.zoom
                    scaleY = shot.zoom
                    translationX = (shot.panX + shakeX) * density
                    translationY = (shot.panY + shakeY) * density
                },
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0x4D000000),
                    0.18f to Color(0x00000000),
                    0.78f to Color(0x00000000),
                    1f to Color(0x59000000),
                )
            )
        )
        FxLayer(ep.fx, if (calm) 0f else t)
        ActorShadow()

        // ② 角色（45% 镜头 → 视差；起伏 bob 让"人在画面里"而不是贴在上面）
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val az = shot.actorZoom
                scaleX = az
                scaleY = az
                translationX = (shot.panX * 0.45f + shakeX * 0.5f) * density
                translationY = (-shot.bob + shot.panY * 0.45f) * density
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
        ) {
            val dim = if (intense) 0.9f else 1f
            if (actorOf(ep.charId) == Actor.SHIRO) {
                Box(Modifier.graphicsLayer { alpha = dim }) {
                    KanaStageActor(
                        Actor.SHIRO, partnerAct,
                        Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 22.dp).size(156.dp, 140.dp),
                        playing = animating,
                    )
                }
                KanaStageActor(
                    Actor.SHIN, act,
                    Modifier.align(Alignment.BottomEnd).padding(end = 10.dp, bottom = 0.dp).size(196.dp, 222.dp),
                    playing = animating,
                )
            } else if (ep.charId != "shin") {
                KanaStageActor(
                    actorOf(ep.charId), partnerAct,
                    Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp).size(152.dp, 172.dp),
                    playing = animating,
                    flip = true,
                )
                KanaStageActor(
                    Actor.SHIN, act,
                    Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 0.dp).size(196.dp, 222.dp),
                    playing = animating,
                )
                KanaStageActor(
                    Actor.SHIRO, Act.IDLE,
                    Modifier.align(Alignment.BottomStart).padding(start = 142.dp, bottom = 8.dp).size(76.dp, 68.dp),
                    playing = animating,
                )
            } else {
                KanaStageActor(
                    Actor.SHIRO, if (intense) Act.RUN else Act.IDLE,
                    Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp).size(100.dp, 90.dp),
                    playing = animating,
                )
                KanaStageActor(
                    Actor.SHIN, act,
                    Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 0.dp).size(196.dp, 222.dp),
                    playing = animating,
                )
            }
        }

        // ③ 集中线：大喊与点亮拍在整个"等你喊/等你点"的过程中持续呼吸，不是闪一下就没了
        val held = kind == BeatKind.SHOUT || beat.interact == "TAP"
        val pulse = lineAmt.value
        val linePower = max(shot.lines, pulse)
        if (linePower > 0.02f) SpeedLines(linePower, t)

        // ④ 冲击帧：白闪 1~2 帧
        if (shot.flash > 0.01f) {
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = shot.flash.coerceIn(0f, 0.52f))))
        }

        // ⑤ 本集新字牌
        Row(
            Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xE6FFFFFF))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.theater_this_ep), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Shin.TomatoDark)
            Spacer(Modifier.width(5.dp))
            Box(
                Modifier.clip(CircleShape).background(Shin.Butter).padding(horizontal = 6.dp, vertical = 1.dp)
            ) {
                Text(ep.kana, fontSize = 20.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
            }
            Spacer(Modifier.width(5.dp))
            Text(Romaji.of(ep.kana), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Shin.SkyDeep)
        }

        // ⑥ 拟声词：只在情绪拍出现，带一点旋转和弹性
        val sfx = when (kind) {
            BeatKind.OPEN -> "やあ！"
            BeatKind.SHOUT -> "わーい！"
            BeatKind.FIND -> "えっ！"
            BeatKind.BYE -> "またね！"
            else -> null
        }
        if (sfx != null) {
            val pop = if (calm) 1f else (0.5f + 0.5f * (t * 3f).coerceIn(0f, 1f))
            Text(
                sfx,
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
                color = Color(0xFFFFE14D),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 58.dp, end = 12.dp)
                    .graphicsLayer {
                        scaleX = pop
                        scaleY = pop
                        rotationZ = -9f
                        alpha = if (calm) 1f else (t * 4f).coerceIn(0f, 1f)
                        translationX = if (calm) 0f else sin(t * 9f) * 3f * density
                    },
            )
        }

        // ⑦ 说话时的唇形节拍环（在小新嘴边闪一下，替代"静帧立绘"的死板感）
        if (speaking && act == Act.TALK) {
            val pulse = if (calm) 0.5f else (sin(t * 26f) * 0.5f + 0.5f)
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 44.dp, bottom = 150.dp)
                    .size(10.dp)
                    .graphicsLayer {
                        alpha = 0.35f + 0.4f * pulse
                        scaleX = 1f + 0.5f * pulse
                        scaleY = 1f + 0.5f * pulse
                    }
                    .clip(CircleShape)
                    .background(Color(0xFFFFF3B0))
            )
        }
    }
}

/** 脚下软阴影：两块椭圆，让角色"站"在地面上，而不是浮在贴图上 */
@Composable
private fun ActorShadow() {
    val density = LocalDensity.current.density
    Canvas(Modifier.fillMaxSize()) {
        val baseY = size.height * 0.9f
        drawOval(
            color = Color(0x38000000),
            topLeft = Offset(size.width * 0.55f, baseY - 9f),
            size = Size(148f * density / 2f + 60f, 22f * density),
        )
        drawOval(
            color = Color(0x22000000),
            topLeft = Offset(size.width * 0.04f, baseY - 6f),
            size = Size(118f * density, 18f * density),
        )
    }
}

/** 集中线：从主体向画面外发散；t 让它"还在往外冲"，而不是一张静止的线稿 */
@Composable
private fun SpeedLines(power: Float, t: Float) {
    val density = LocalDensity.current.density
    Canvas(Modifier.fillMaxSize()) {
        val cx = size.width * 0.68f
        val cy = size.height * 0.6f
        val n = 34
        repeat(n) { i ->
            val a = i / n.toFloat() * 6.2831855f + t * 1.5f
            val r0 = size.minDimension * (0.32f + 0.11f * ((i * 7) % 4) / 3f) * (1f + 0.07f * sin(t * 7.5f + i))
            val r1 = size.maxDimension * 1.12f
            val ink = i % 3 == 1   // 三分之一的线画成"墨线"，和白色线交错，才有漫画集中线的层次
            drawLine(
                color = if (ink) Color(0xFF2C2320).copy(alpha = (0.34f * power).coerceIn(0f, 0.40f))
                else Color.White.copy(alpha = (0.80f * power).coerceIn(0f, 0.85f)),
                start = Offset(cx + cos(a) * r0, cy + sin(a) * r0 * 0.92f),
                end = Offset(cx + cos(a) * r1, cy + sin(a) * r1),
                strokeWidth = (if (ink) 5.4f else 2.6f + (i % 4) * 1.4f) * density,
            )
        }
    }
}

private fun actorOf(id: String): Actor = Actor.of(id)

@Composable
private fun FxLayer(fx: StageFx, t: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val n = 24
        val seed = fx.ordinal.toFloat()
        when (fx) {
            StageFx.PETALS, StageFx.SNOWFX -> repeat(n) { i ->
                val tt = (t * 0.55f + i / n.toFloat()) % 1f
                val x = ((sin(i * 2.3f + seed) * 0.5f + 0.5f) + tt * 0.18f) % 1f * size.width
                val r = if (fx == StageFx.PETALS) 5f + (i % 3) * 2f else 3f + (i % 3)
                drawCircle(
                    if (fx == StageFx.PETALS) Color(0xFFFFB6C8) else Color(0xE6FFFFFF),
                    radius = r,
                    center = Offset(x, tt * size.height),
                )
            }
            StageFx.RAIN -> repeat(n) { i ->
                val tt = (t * 0.9f + i / n.toFloat()) % 1f
                val x = (i / n.toFloat()) * size.width
                val y = tt * size.height
                drawLine(Color(0x55FFFFFF), Offset(x, y), Offset(x - 7f, y + 28f), strokeWidth = 2.2f)
            }
            StageFx.FIREFLY, StageFx.SPARKS, StageFx.MAGIC -> repeat(n) { i ->
                val x = (sin(i * 2.1f + seed) * 0.5f + 0.5f) * size.width
                val y = (0.18f + abs(sin(t * 3.14f + i * 0.7f)) * 0.62f) * size.height
                drawCircle(Color(0xE6FFE58A), radius = 2.4f + (i % 4), center = Offset(x, y))
            }
            StageFx.BUBBLE -> repeat(n) { i ->
                val tt = (t * 0.8f + i / n.toFloat()) % 1f
                val x = ((sin(i * 3.1f) * 0.5f + 0.5f) + tt * 0.08f) % 1f * size.width
                drawCircle(Color(0x44FFFFFF), radius = 5f + (i % 5) * 3f, center = Offset(x, (1f - tt) * size.height))
            }
            StageFx.FIREWORKS -> repeat(4) { k ->
                val cx = size.width * (0.18f + 0.22f * k)
                val cy = size.height * (0.16f + (k % 2) * 0.13f)
                repeat(12) { j ->
                    val a = j / 12f * 6.28f + t * 3f
                    val rr = 20f + abs(sin(t * 3.14f + k)) * 26f
                    drawCircle(Color(0xCCFF8FA3), radius = 3.2f, center = Offset(cx + cos(a) * rr, cy + sin(a) * rr))
                }
            }
            StageFx.STEAM, StageFx.WIND -> repeat(n) { i ->
                val tt = (t * 0.8f + i / n.toFloat()) % 1f
                drawCircle(Color(0x2EFFFFFF), radius = 14f + (i % 4) * 9f, center = Offset((i / n.toFloat()) * size.width, (1f - tt) * size.height))
            }
        }
    }
}

// ────────────────────────────────────────────────────────── Caption

@Composable
private fun BeatPanel(
    ep: Episode,
    beat: Beat,
    step: Int,
    total: Int,
    phase: Phase,
    stars: Int,
    progress: Float,
    showInteract: Boolean,
    onSeek: (Int) -> Unit,
    onReplay: () -> Unit,
    onInteractDone: () -> Unit,
) {
    val res = LocalContext.current.resources
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        // 进度点：可点跳转（回退能力之一，不用一句一句点回去）
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(total) { i ->
                val active = i == step
                // 视觉仍是小圆点，但点击热区撑到 44dp（儿童手指够得着，也过得了 44dp 触达自检）
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clickable { onSeek(i) }
                        .semantics { contentDescription = res.getString(R.string.theater_line_n, i + 1) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(if (active) 11.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    i < step -> Shin.Grass
                                    active -> if (phase == Phase.INTERACT) Shin.Tomato else Shin.Tomato.copy(alpha = 0.75f)
                                    else -> Color(0xFFE0CDB0)
                                }
                            )
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
            repeat(3) { i ->
                Icon(
                    Icons.Filled.Star,
                    null,
                    tint = if (i < stars) Shin.Butter else Color(0xFFE0CDB0),
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))

        CrayonFrame(
            modifier = Modifier.fillMaxWidth(),
            fill = Color.White,
            accent = if (phase == Phase.END) Shin.Grass else Shin.Butter,
            corner = 18,
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                // 拍内进度细条（跟着镜头走，孩子能看出"这一句还没说完"）
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color(0xFFF0E5D2))) {
                    Box(
                        Modifier
                            .fillMaxWidth(Director.progress(progress).coerceIn(0.01f, 1f))
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (phase == Phase.INTERACT) Shin.Tomato else Shin.SkyDeep)
                    )
                }
                Spacer(Modifier.height(5.dp))

                if (phase == Phase.END) {
                    Text(stringResource(R.string.theater_done_title, ep.kana), fontSize = 19.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                    Spacer(Modifier.height(2.dp))
                if (isChineseUi()) {
                    Text(
                        "字　${ep.kana}（${Romaji.of(ep.kana)}）　词　${ep.word}（${episodeWordGloss(ep)}）",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Shin.TomatoDark,
                    )
                    Text(
                        "短语　${ep.phrase}（${episodePhraseGloss(ep)}）",
                        fontSize = 13.sp,
                        color = Color(0xFF6B5544),
                    )
                } else {
                    Text(
                        "Kana ${ep.kana} (${Romaji.of(ep.kana)}) · Word ${ep.word} (${episodeWordGloss(ep)})",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Shin.TomatoDark,
                    )
                    Text(
                        "Phrase ${ep.phrase} (${episodePhraseGloss(ep)})",
                        fontSize = 13.sp,
                        color = Color(0xFF6B5544),
                    )
                }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // 台词跟着语音逐字显出来（不是一次性砸一整句）
                        TypedText(
                            text = beat.showJp,
                            progress = if (phase == Phase.PLAYING) progress * 1.9f else 1f,
                            size = 27,
                            color = Shin.Ink,
                        )
                        Spacer(Modifier.width(6.dp))
                        Box(
                            Modifier.clip(CircleShape).background(Shin.Butter).padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(ep.kana, fontSize = 18.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                        }
                        Spacer(Modifier.weight(1f))
                        // 再听这一句（重听 / 发音纠正）
                        Box(
                            Modifier
                                // 儿童手指触达下限：44dp（真机 a11y 守护会把 38dp 判为不合格）
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Shin.Sky.copy(alpha = 0.22f))
                                .semantics { contentDescription = res.getString(R.string.theater_replay_line) }
                                .clickable { onReplay() },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("🔊", fontSize = 18.sp)
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.theater_romaji, Romaji.of(beat.kana)),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Shin.SkyDeep,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            beatGloss(beat),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Black,
                            color = Shin.TomatoDark,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (showInteract) {
            Spacer(Modifier.height(6.dp))
            InteractPanel(ep, beat, onDone = onInteractDone)
        }
    }
}

/** 逐字显字：progress 0..1 决定露出多少字 */
@Composable
private fun TypedText(text: String, progress: Float, size: Int, color: Color) {
    val n = (text.length * progress.coerceIn(0f, 1f)).toInt().coerceIn(0, text.length)
    Text(
        text = if (n >= text.length) text else text.take(n.coerceAtLeast(1)),
        fontSize = size.sp,
        fontWeight = FontWeight.Black,
        color = color,
        maxLines = 2,
    )
}

@Composable
private fun CtrlButton(
    label: String,
    fill: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    big: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .defaultMinSize(minHeight = 46.dp)
            .clip(RoundedCornerShape(50))
            .background(if (enabled) fill else fill.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = if (big) 18.dp else 12.dp, vertical = if (big) 12.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = if (big) 16.sp else 13.sp,
            fontWeight = FontWeight.Black,
            color = if (enabled) ink else ink.copy(alpha = 0.5f),
            maxLines = 1,
        )
    }
}

@Composable
private fun InteractPanel(ep: Episode, beat: Beat, onDone: () -> Unit) {
    val res = LocalContext.current.resources
    when (beat.interact) {
        "FIND" -> {
            val options = remember(ep.id) { findOptions(ep.kana) }
            CrayonFrame(
                modifier = Modifier.fillMaxWidth(),
                fill = Shin.Sky.copy(alpha = 0.3f),
                accent = Shin.SkyDeep,
                corner = 16,
            ) {
                Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.theater_find_kana, ep.kana), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                    Text(stringResource(R.string.theater_find_hint), fontSize = 11.sp, color = Shin.SkyDeep)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        options.forEach { k ->
                            Box(
                                Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .semantics { contentDescription = res.getString(R.string.theater_pick_sound, k) }
                                    .clickable {
                                        if (k == ep.kana) {
                                            Sfx.play("correct")
                                            onDone()
                                        } else {
                                            Sfx.play("tap")
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(k, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                            }
                        }
                    }
                }
            }
        }
        "SHOUT" -> CrayonFrame(
            modifier = Modifier.fillMaxWidth(),
            fill = Shin.Butter.copy(alpha = 0.5f),
            accent = Shin.Tomato,
            corner = 16,
        ) {
            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.theater_shout_title, ep.kana), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                Text(stringResource(R.string.theater_shout_hint), fontSize = 11.sp, color = Shin.TomatoDark)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (i == 1) Shin.Tomato else Shin.Tomato.copy(alpha = 0.72f))
                                .semantics { contentDescription = res.getString(R.string.theater_shout_btn, i) }
                                .clickable {
                                    Sfx.play("correct")
                                    onDone()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(ep.kana, fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.White)
                        }
                    }
                }
            }
        }
        else -> CrayonFrame(
            modifier = Modifier.fillMaxWidth(),
            fill = Shin.Grass.copy(alpha = 0.26f),
            accent = Shin.Grass,
            corner = 16,
        ) {
            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.theater_star_title), fontSize = 16.sp, fontWeight = FontWeight.Black, color = Shin.Ink)
                Text(stringResource(R.string.theater_star_hint), fontSize = 11.sp, color = Color(0xFF4F6B3A))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(if (i == 1) Shin.Butter else Color(0xFFE7E2D6))
                                .semantics { contentDescription = res.getString(R.string.theater_star_btn, i) }
                                .clickable {
                                    Sfx.play("correct")
                                    onDone()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                if (i == 1) "★" else "○",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = if (i == 1) Shin.Ink else Color(0xFFA79C8B),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 干扰项取同一行五音：字形相近，考的是"认出这个音" */
private fun findOptions(kana: String): List<String> {
    val row = when (kana) {
        in "あいうえお" -> listOf("あ", "い", "う", "え", "お")
        in "かきくけこ" -> listOf("か", "き", "く", "け", "こ")
        in "さしすせそ" -> listOf("さ", "し", "す", "せ", "そ")
        in "たちつてと" -> listOf("た", "ち", "つ", "て", "と")
        in "なにぬねの" -> listOf("な", "に", "ぬ", "ね", "の")
        in "はひふへほ" -> listOf("は", "ひ", "ふ", "へ", "ほ")
        in "まみむめも" -> listOf("ま", "み", "む", "め", "も")
        in "やゆよ" -> listOf("や", "ゆ", "よ")
        in "らりるれろ" -> listOf("ら", "り", "る", "れ", "ろ")
        else -> listOf("わ", "を", "ん")
    }
    val distract = row.filter { it != kana }.shuffled().take(2)
    return (distract + kana).shuffled()
}

@Composable
private fun PlayButton(label: String, color: Color, ink: Color, big: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(50))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = if (big) 22.dp else 18.dp, vertical = if (big) 13.dp else 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = if (big) 16.sp else 14.sp, fontWeight = FontWeight.Black, color = ink)
    }
}