package com.kana.app.ui

import com.kana.app.R

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kana.app.core.CardState
import com.kana.app.core.GameKind
import com.kana.app.core.GamePools
import com.kana.app.core.KanaUnit
import com.kana.app.core.MatchGame
import com.kana.app.core.MemoryGame
import com.kana.app.core.MoleGame
import com.kana.app.data.Repo
import com.kana.app.data.Speaker
import org.json.JSONObject
import java.util.Random

/**
 * 小游戏乐园（v0.5）：打地鼠 / 记忆翻牌 / 假名消消乐。
 *
 * 三个游戏都只做「轻练习」：不写 review_log、不改变 FSRS 调度与今日正确率，
 * 只把最高星级写入 settings（`game_best_<id>`）并追加一条 `game_play` 事件到出站队列。
 */
@Composable
fun GamesScreen(
    units: List<KanaUnit>,
    states: Map<String, CardState>,
    repo: Repo,
    speaker: Speaker,
    speakEnabled: Boolean,
    onBack: () -> Unit,
) {
    val c = Wa.c
    var playing by remember { mutableStateOf<GameKind?>(null) }
    var nonce by remember { mutableIntStateOf(0) }

    val pool = remember(units, states) {
        val learned = states.keys.map { it.substringBefore(':') }.toSet()
        GamePools.pool(units, learned)
    }

    BackHandler(enabled = playing != null) {
        playing = null
        nonce++
    }

    fun recordBest(kind: GameKind, stars: Int) {
        val key = "game_best_${kind.id}"
        val prev = repo.getSetting(key, "0").toIntOrNull() ?: 0
        if (stars > prev) repo.setSetting(key, stars.toString())
        repo.appendEvent("game_play", null, JSONObject().put("game", kind.id).put("stars", stars))
        nonce++
    }

    val kind = playing
    if (kind == null) {
        GamesHub(
            units = units,
            pool = pool,
            bestStars = { k ->
                // nonce 变化触发重组，读取最新最高星级
                @Suppress("UNUSED_EXPRESSION") nonce
                repo.getSetting("game_best_${k.id}", "0").toIntOrNull() ?: 0
            },
            onStart = { playing = it },
            onBack = onBack,
        )
    } else {
        when (kind) {
            GameKind.MOLE -> MoleGameScreen(
                units = units,
                pool = pool,
                speaker = speaker,
                speakEnabled = speakEnabled,
                onExit = { playing = null; nonce++ },
                onFinish = { stars -> recordBest(kind, stars) },
            )
            GameKind.MEMORY -> MemoryGameScreen(
                pool = pool,
                onExit = { playing = null; nonce++ },
                onFinish = { stars -> recordBest(kind, stars) },
            )
            GameKind.MATCH -> MatchGameScreen(
                units = units,
                pool = pool,
                onExit = { playing = null; nonce++ },
                onFinish = { stars -> recordBest(kind, stars) },
            )
        }
    }
}

// ---------------------------------------------------------------- Hub

@Composable
private fun GamesHub(
    units: List<KanaUnit>,
    pool: List<KanaUnit>,
    bestStars: (GameKind) -> Int,
    onStart: (GameKind) -> Unit,
    onBack: () -> Unit,
) {
    val c = Wa.c
    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(
                title = stringResource(R.string.entry_games_title),
                onBack = onBack,
                trailing = { KawaiiTag(stringResource(R.string.games_tag), tone = WaTone.Sun) },
            )
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FoxMascot(Modifier.size(64.dp), mood = FoxMood.HAPPY)
                    Spacer(Modifier.width(6.dp))
                    SpeechBubble(
                        stringResource(R.string.games_intro),
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))

                GameCard(
                    kind = GameKind.MOLE,
                    tone = WaTone.Brand,
                    best = bestStars(GameKind.MOLE),
                    badge = { FoxMascot(Modifier.size(56.dp), mood = FoxMood.HAPPY) },
                    onClick = { onStart(GameKind.MOLE) },
                )
                Spacer(Modifier.height(10.dp))
                GameCard(
                    kind = GameKind.MEMORY,
                    tone = WaTone.Sky,
                    best = bestStars(GameKind.MEMORY),
                    badge = {
                        Icon(
                            Icons.Rounded.Style,
                            contentDescription = null,
                            tint = Wa.c.skyText,
                            modifier = Modifier.size(30.dp),
                        )
                    },
                    onClick = { onStart(GameKind.MEMORY) },
                )
                Spacer(Modifier.height(10.dp))
                GameCard(
                    kind = GameKind.MATCH,
                    tone = WaTone.Sun,
                    best = bestStars(GameKind.MATCH),
                    badge = {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Wa.c.sunText,
                            modifier = Modifier.size(30.dp),
                        )
                    },
                    onClick = { onStart(GameKind.MATCH) },
                )

                Spacer(Modifier.height(12.dp))
                Text(
                    pluralStringResource(R.plurals.games_pool_prefix, pool.size, pool.size) + " " +
                        stringResource(if (pool.size <= GamePools.FALLBACK_SIZE) R.string.games_pool_early else R.string.games_pool_ready),
                    style = WaType.small,
                    color = c.textSecondary,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun GameCard(
    kind: GameKind,
    tone: WaTone,
    best: Int,
    badge: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val c = Wa.c
    KawaiiCard(padding = PaddingValues(14.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(64.dp)
                    .background(toneBg(tone), RoundedCornerShape(20.dp))
                    .border(1.5.dp, c.ink.copy(alpha = 0.85f), RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center,
            ) { badge() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(gameKindTitle(LocalContext.current.resources, kind), style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.width(6.dp))
                    if (best > 0) KawaiiStars(best, total = 3, size = 14) else KawaiiTag(stringResource(R.string.games_tag_new), tone = WaTone.Brand)
                }
                Spacer(Modifier.height(2.dp))
                Text(gameKindTagline(LocalContext.current.resources, kind), style = WaType.small, color = c.textSecondary, maxLines = 1)
                Spacer(Modifier.height(2.dp))
                Text(
                    if (best > 0) stringResource(R.string.games_best, best) else stringResource(R.string.games_not_played),
                    style = WaType.small.copy(fontWeight = FontWeight.SemiBold),
                    color = toneFg(tone),
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier.size(30.dp).background(c.containerAlt, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- 公共小部件

/** 游戏里的方形贴纸格：不依赖 KawaiiCard（后者强制 fillMaxWidth），尺寸完全由外层 Modifier 决定 */
@Composable
private fun GameTile(
    text: String,
    bg: Color,
    fg: Color,
    modifier: Modifier,
    fontSize: TextUnit = 34.sp,
    borderColor: Color = Wa.c.ink,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val c = Wa.c
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .drawBehind {
                if (enabled && onClick != null) {
                    val d = 3.dp.toPx()
                    drawRoundRect(c.shadow, Offset(d, d), size, CornerRadius(18.dp.toPx()))
                }
            }
            .background(bg, shape)
            .border(2.dp, borderColor, shape)
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = fontSize, lineHeight = (fontSize.value * 1.15f).sp, fontWeight = FontWeight.ExtraBold, color = fg)
    }
}

/** 游戏中顶部进度条（细条） */
@Composable
private fun GameProgressBar(progress: Float) {
    val c = Wa.c
    KawaiiProgress(progress = progress.coerceIn(0f, 1f), height = 10.dp, color = c.brand, modifier = Modifier.fillMaxWidth())
}

/** 通关结算（三个游戏共用） */
@Composable
private fun GameResultScreen(
    title: String,
    stars: Int,
    statLine: String,
    encourage: String,
    onAgain: () -> Unit,
    onExit: () -> Unit,
) {
    val c = Wa.c
    KawaiiBackground {
        Column(
            Modifier.fillMaxSize().padding(WaSize.pagePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.7f))
            Box(contentAlignment = Alignment.BottomCenter) {
                FujiScene(Modifier.fillMaxWidth().height(96.dp).padding(horizontal = 20.dp))
                FoxMascot(Modifier.size(96.dp).padding(bottom = 2.dp), mood = FoxMood.CHEER)
            }
            Spacer(Modifier.height(6.dp))
            KawaiiCard(padding = PaddingValues(horizontal = 18.dp, vertical = 18.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(title, style = WaType.h1, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    KawaiiStars(stars, total = 3, size = 40)
                    Spacer(Modifier.height(12.dp))
                    Text(statLine, style = WaType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(encourage, style = WaType.body, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.games_no_curve_note), style = WaType.small, color = c.textPlaceholder)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                KawaiiButton(
                    stringResource(R.string.common_again),
                    onAgain,
                    modifier = Modifier.weight(1f),
                    variant = WaButtonVariant.Secondary,
                    height = WaSize.primaryHeight,
                )
                KawaiiButton(
                    stringResource(R.string.games_return_park),
                    onExit,
                    modifier = Modifier.weight(1f),
                    variant = WaButtonVariant.Primary,
                    height = WaSize.primaryHeight,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------------------------------------------------------------- 1. 小新打地鼠

@Composable
private fun MoleGameScreen(
    units: List<KanaUnit>,
    pool: List<KanaUnit>,
    speaker: Speaker,
    speakEnabled: Boolean,
    onExit: () -> Unit,
    onFinish: (stars: Int) -> Unit,
) {
    val c = Wa.c
    var seed by remember { mutableIntStateOf(0) }
    val questions = remember(seed, pool) { MoleGame.build(pool, units, Random(seed * 31L + 7)) }
    var round by remember(seed) { mutableIntStateOf(0) }
    var mistakes by remember(seed) { mutableIntStateOf(0) }
    var combo by remember(seed) { mutableIntStateOf(0) }
    var bestCombo by remember(seed) { mutableIntStateOf(0) }
    var wrongOption by remember(seed) { mutableStateOf<String?>(null) }
    var finished by remember(seed) { mutableStateOf(false) }
    var stars by remember(seed) { mutableIntStateOf(0) }

    fun speakAnswer() {
        if (!speakEnabled) return
        if (!finished && round < questions.size) runCatching { speaker.speak(questions[round].answer.ch) }
    }

    LaunchedEffect(round, finished) { if (!finished) speakAnswer() }

    if (finished) {
        GameResultScreen(
            title = if (stars == 3) stringResource(R.string.games_all_correct) else stringResource(R.string.games_passed),
            stars = stars,
            statLine = pluralStringResource(R.plurals.games_stat_line, questions.size, questions.size, mistakes),
            encourage = when (stars) {
                3 -> stringResource(R.string.games_praise_3)
                2 -> stringResource(R.string.games_praise_2)
                else -> stringResource(R.string.games_praise_1)
            },
            onAgain = { seed++ },
            onExit = onExit,
        )
        return
    }

    val q = questions[round]
    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(
                title = stringResource(R.string.games_mole_title),
                onBack = onExit,
                trailing = { KawaiiTag(stringResource(R.string.games_round, round + 1, questions.size), tone = WaTone.Brand) },
            )
            GameProgressBar(round / questions.size.toFloat())
            Spacer(Modifier.height(10.dp))

            // 题面：罗马音大卡 + 重听按钮
            KawaiiCard(
                brush = Brush.verticalGradient(listOf(c.brandLight, c.sunLight)),
                padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.games_mole_q), style = WaType.small, color = c.textSecondary)
                        Text(q.answer.romaji, fontSize = 46.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold, color = c.textPrimary)
                    }
                    KawaiiIconButton(
                        icon = Icons.Rounded.VolumeUp,
                        contentDescription = stringResource(R.string.session_a11y_sound),
                        onClick = { speakAnswer() },
                        bg = c.skyLight,
                        tint = c.skyText,
                        size = 56.dp,
                        borderColor = c.ink,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            // 2×2 地洞
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (r in 0 until 2) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (col in 0 until 2) {
                            val opt = q.options[r * 2 + col]
                            val isWrong = wrongOption == opt
                            GameTile(
                                text = opt,
                                bg = if (isWrong) c.errorLight else c.container,
                                fg = if (isWrong) c.errorText else c.textPrimary,
                                borderColor = if (isWrong) c.error else c.ink,
                                fontSize = 44.sp,
                                enabled = !isWrong,
                                modifier = Modifier.weight(1f).fillMaxHeight().testTag("mole-option-$opt"),
                                onClick = {
                                    if (opt == q.answer.ch) {
                                        combo++
                                        if (combo > bestCombo) bestCombo = combo
                                        wrongOption = null
                                        if (round + 1 >= questions.size) {
                                            stars = MoleGame.starsFor(mistakes)
                                            finished = true
                                            onFinish(stars)
                                        } else {
                                            round++
                                        }
                                    } else {
                                        if (wrongOption != opt) mistakes++
                                        combo = 0
                                        wrongOption = opt
                                        speakAnswer()
                                    }
                                },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))

            // 底部反馈条
            val wrong = wrongOption != null
            KawaiiCard(
                fill = if (wrong) c.errorLight else c.container,
                padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FoxMascot(Modifier.size(40.dp), mood = if (wrong) FoxMood.THINK else FoxMood.HAPPY)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (wrong) stringResource(R.string.games_mole_wrong_hint) else stringResource(R.string.games_mole_hint, q.answer.romaji),
                            style = WaType.caption.copy(fontWeight = FontWeight.Bold),
                            color = if (wrong) c.errorText else c.textPrimary,
                        )
                        Text(
                            if (wrong) stringResource(R.string.games_mole_wrong) else if (combo >= 2) stringResource(R.string.session_combo, combo) else stringResource(R.string.games_mole_wait),
                            style = WaType.small,
                            color = c.textSecondary,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------------------------------------------------------------- 2. 记忆翻牌

@Composable
private fun MemoryGameScreen(
    pool: List<KanaUnit>,
    onExit: () -> Unit,
    onFinish: (stars: Int) -> Unit,
) {
    val c = Wa.c
    var seed by remember { mutableIntStateOf(0) }
    val cards = remember(seed, pool) { MemoryGame.build(pool, Random(seed * 17L + 11)) }
    val totalPairs = cards.size / 2
    var openIdx by remember(seed) { mutableStateOf(listOf<Int>()) }
    var matchedUnits by remember(seed) { mutableStateOf(setOf<String>()) }
    var mismatch by remember(seed) { mutableStateOf<Pair<Int, Int>?>(null) }
    var moves by remember(seed) { mutableIntStateOf(0) }
    var finished by remember(seed) { mutableStateOf(false) }
    var stars by remember(seed) { mutableIntStateOf(0) }

    fun resetRound() {
        openIdx = emptyList()
        matchedUnits = emptySet()
        mismatch = null
        moves = 0
    }

    if (finished) {
        GameResultScreen(
            title = if (stars == 3) stringResource(R.string.games_memory_3_title) else stringResource(R.string.games_memory_all_title),
            stars = stars,
            statLine = pluralStringResource(R.plurals.games_pairs_stat, totalPairs, totalPairs, moves),
            encourage = when (stars) {
                3 -> stringResource(R.string.games_memory_3)
                2 -> stringResource(R.string.games_memory_2)
                else -> stringResource(R.string.games_memory_1)
            },
            onAgain = { seed++; resetRound() },
            onExit = onExit,
        )
        return
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(
                title = stringResource(R.string.games_memory_title),
                onBack = onExit,
                trailing = { KawaiiTag(pluralStringResource(R.plurals.games_matched_of, matchedUnits.size, totalPairs, matchedUnits.size), tone = WaTone.Sky) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                KawaiiTag(pluralStringResource(R.plurals.games_moves, moves, moves), tone = WaTone.Sun)
                Spacer(Modifier.weight(1f))
                Text(
                    stringResource(R.string.games_memory_rule),
                    style = WaType.small,
                    color = c.textSecondary,
                )
            }
            Spacer(Modifier.height(8.dp))

            val cols = 4
            val rows = (cards.size + cols - 1) / cols
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (col in 0 until cols) {
                            val idx = r * cols + col
                            if (idx >= cards.size) {
                                Spacer(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val card = cards[idx]
                                val isMatched = card.unitId in matchedUnits
                                val isOpen = openIdx.contains(idx) || mismatch?.let { it.first == idx || it.second == idx } == true
                                val isMismatch = mismatch?.let { it.first == idx || it.second == idx } == true
                                val bg: Color
                                val fg: Color
                                val label: String
                                when {
                                    isMatched -> {
                                        bg = c.successLight; fg = c.successText; label = "✓"
                                    }
                                    isMismatch -> {
                                        bg = c.errorLight; fg = c.errorText; label = if (card.isKana) card.ch else card.romaji
                                    }
                                    isOpen -> {
                                        bg = if (card.isKana) c.brandLight else c.skyLight
                                        fg = if (card.isKana) c.brandText else c.skyText
                                        label = if (card.isKana) card.ch else card.romaji
                                    }
                                    else -> {
                                        bg = c.container; fg = c.brand; label = "？"
                                    }
                                }
                                GameTile(
                                    text = label,
                                    bg = bg,
                                    fg = fg,
                                    borderColor = if (isMismatch) c.error else if (isMatched) c.success else c.ink,
                                    fontSize = if (isOpen && !card.isKana) 18.sp else 30.sp,
                                    enabled = !isMatched,
                                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("memory-card-$idx"),
                                    onClick = {
                                        if (isMatched) {
                                            return@GameTile
                                        }
                                        // 翻错后点任意牌：先把上一对盖回去，再处理本次点击
                                        if (mismatch != null) {
                                            mismatch = null
                                            openIdx = emptyList()
                                        }
                                        if (openIdx.contains(idx)) return@GameTile
                                        if (openIdx.isEmpty()) {
                                            openIdx = listOf(idx)
                                        } else {
                                            val first = openIdx[0]
                                            moves++
                                            if (MemoryGame.isMatch(cards[first], cards[idx])) {
                                                matchedUnits = matchedUnits + card.unitId
                                                openIdx = emptyList()
                                                if (matchedUnits.size >= totalPairs) {
                                                    stars = MemoryGame.starsFor(moves)
                                                    finished = true
                                                    onFinish(stars)
                                                }
                                            } else {
                                                openIdx = listOf(first, idx)
                                                mismatch = first to idx
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KawaiiTag(stringResource(R.string.games_legend_pink), tone = WaTone.Brand)
                Spacer(Modifier.width(8.dp))
                KawaiiTag(stringResource(R.string.games_legend_blue), tone = WaTone.Sky)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

// ---------------------------------------------------------------- 3. 假名消消乐

@Composable
private fun MatchGameScreen(
    units: List<KanaUnit>,
    pool: List<KanaUnit>,
    onExit: () -> Unit,
    onFinish: (stars: Int) -> Unit,
) {
    val c = Wa.c
    var seed by remember { mutableIntStateOf(0) }
    val tiles = remember(seed, pool) { MatchGame.build(units, pool, Random(seed * 23L + 13)) }
    val totalPairs = tiles.size / 2
    var selected by remember(seed) { mutableStateOf<Int?>(null) }
    var matchedUnits by remember(seed) { mutableStateOf(setOf<String>()) }
    var wrongPair by remember(seed) { mutableStateOf<Pair<Int, Int>?>(null) }
    var moves by remember(seed) { mutableIntStateOf(0) }
    var finished by remember(seed) { mutableStateOf(false) }
    var stars by remember(seed) { mutableIntStateOf(0) }

    fun resetRound() {
        selected = null
        matchedUnits = emptySet()
        wrongPair = null
        moves = 0
    }

    if (finished) {
        GameResultScreen(
            title = if (stars == 3) stringResource(R.string.games_swap_3_title) else stringResource(R.string.games_swap_all_title),
            stars = stars,
            statLine = pluralStringResource(R.plurals.games_swap_stat, totalPairs, totalPairs, moves),
            encourage = when (stars) {
                3 -> stringResource(R.string.games_swap_3)
                2 -> stringResource(R.string.games_swap_2)
                else -> stringResource(R.string.games_swap_1)
            },
            onAgain = { seed++; resetRound() },
            onExit = onExit,
        )
        return
    }

    KawaiiBackground {
        Column(Modifier.fillMaxSize().padding(horizontal = WaSize.pagePadding)) {
            KawaiiNavBar(
                title = stringResource(R.string.games_swap_title),
                onBack = onExit,
                trailing = { KawaiiTag(pluralStringResource(R.plurals.games_cleared_of, matchedUnits.size, matchedUnits.size, totalPairs), tone = WaTone.Sun) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                KawaiiTag(pluralStringResource(R.plurals.games_moves, moves, moves), tone = WaTone.Sun)
                Spacer(Modifier.weight(1f))
                KauaiLegendDot(stringResource(R.string.chart_hiragana), c.brandLight, c.brandText)
                Spacer(Modifier.width(6.dp))
                KauaiLegendDot(stringResource(R.string.chart_katakana), c.skyLight, c.skyText)
            }
            Spacer(Modifier.height(8.dp))

            val cols = 4
            val rows = (tiles.size + cols - 1) / cols
            Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (col in 0 until cols) {
                            val idx = r * cols + col
                            if (idx >= tiles.size) {
                                Spacer(Modifier.weight(1f).fillMaxHeight())
                            } else {
                                val tile = tiles[idx]
                                val isMatched = tile.unitId in matchedUnits
                                val isWrong = wrongPair?.let { it.first == idx || it.second == idx } == true
                                val isSel = selected == idx
                                val bg = when {
                                    isMatched -> c.containerAlt.copy(alpha = 0.55f)
                                    isWrong -> c.errorLight
                                    isSel -> c.sunLight
                                    tile.script == "hiragana" -> c.brandLight
                                    else -> c.skyLight
                                }
                                val fg = when {
                                    isMatched -> c.textPlaceholder
                                    isWrong -> c.errorText
                                    isSel -> c.sunText
                                    tile.script == "hiragana" -> c.brandText
                                    else -> c.skyText
                                }
                                val border = when {
                                    isMatched -> c.border
                                    isWrong -> c.error
                                    isSel -> c.sun
                                    else -> c.ink
                                }
                                GameTile(
                                    text = if (isMatched) "✿" else tile.ch,
                                    bg = bg,
                                    fg = fg,
                                    borderColor = border,
                                    fontSize = if (isMatched) 20.sp else 32.sp,
                                    enabled = !isMatched,
                                    modifier = Modifier.weight(1f).fillMaxHeight().testTag("match-tile-${tile.ch}"),
                                    onClick = {
                                        if (isMatched) return@GameTile
                                        if (wrongPair != null) {
                                            wrongPair = null
                                        }
                                        val sel = selected
                                        if (sel == null) {
                                            selected = idx
                                        } else if (sel == idx) {
                                            selected = null
                                        } else {
                                            moves++
                                            val a = tiles[sel]
                                            val b = tile
                                            if (MatchGame.isMatch(a, b)) {
                                                matchedUnits = matchedUnits + a.unitId
                                                selected = null
                                                if (matchedUnits.size >= totalPairs) {
                                                    stars = MatchGame.starsFor(moves)
                                                    finished = true
                                                    onFinish(stars)
                                                }
                                            } else {
                                                selected = null
                                                wrongPair = sel to idx
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.games_swap_rule),
                style = WaType.small,
                color = c.textSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun KauaiLegendDot(label: String, bg: Color, fg: Color) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.background(bg, shape).border(1.5.dp, Wa.c.ink.copy(alpha = 0.6f), shape).padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(label, style = WaType.small.copy(fontWeight = FontWeight.Bold), color = fg)
    }
}
