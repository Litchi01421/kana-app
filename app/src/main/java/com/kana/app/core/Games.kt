package com.kana.app.core

import java.util.Random

/**
 * 小游戏乐园 · 纯逻辑层（无 Android / Compose 依赖，便于单测与固定随机种子复现）。
 *
 * 学习科学依据：
 * - **提取练习（retrieval practice）**：打地鼠与翻牌都要求从记忆里主动提取读音/字形，而不是重复阅读；
 * - **交错与辨别（interleaving / discrimination）**：选项优先放入形近混淆字（content.json 的 confusables），
 *   专治 ぬ/め、シ/ツ、わ/ね 这类儿童高发混淆；
 * - **双重编码 / 字形-读音配对**：消消乐把同一音的平假名与片假名配对，翻牌把假名与罗马音配对；
 * - 小游戏是「轻练习」：不写 review_log、不参与 FSRS 调度与今日正确率，只记录最高星级与一条 game_play 事件。
 */
enum class GameKind(val id: String, val title: String, val tagline: String, val howTo: String) {
    MOLE("mole", "小新打地鼠", "看罗马音 · 听发音 · 拍中假名", "听一听、看一看读音，从四个地洞里拍中正确的假名"),
    MEMORY("memory", "记忆翻牌", "假名 ↔ 罗马音 配成一对", "一次翻两张牌，把假名和它的罗马音配成一对"),
    MATCH("match", "假名消消乐", "平假名 ↔ 片假名 两两消除", "找出同一个音的平假名和片假名，点一点把它们消掉"),
}

object GamePools {
    /** 清音平假名（あ行…わ行，共 46 个） */
    fun basicHiragana(units: List<KanaUnit>): List<KanaUnit> =
        units.filter { it.script == "hiragana" && it.group == "basic" }

    /**
     * 小游戏题库：优先用孩子**已经学过**的清音平假名（≥8 个时）；否则退回清音前 10 个
     * （あ行 + か行），保证刚装好、一个字都没学时也能立刻玩。
     */
    fun pool(units: List<KanaUnit>, learnedUnitIds: Set<String>): List<KanaUnit> {
        val basic = basicHiragana(units)
        val learned = basic.filter { it.id in learnedUnitIds }
        return if (learned.size >= MIN_LEARNED_POOL) learned else basic.take(FALLBACK_SIZE)
    }

    const val MIN_LEARNED_POOL = 8
    const val FALLBACK_SIZE = 10
}

object MoleGame {
    const val ROUNDS = 8
    const val OPTIONS = 4

    data class Question(val answer: KanaUnit, val options: List<String>)

    /** 生成 [rounds] 道题：题目尽量不重复；选项 = 正确答案 + 3 个干扰项（优先形近混淆字） */
    fun build(
        pool: List<KanaUnit>,
        allUnits: List<KanaUnit>,
        rng: Random,
        rounds: Int = ROUNDS,
    ): List<Question> {
        require(pool.size >= OPTIONS) { "题库至少需要 $OPTIONS 个字，当前 ${pool.size}" }
        val byId = allUnits.associateBy { it.id }
        val poolIds = pool.map { it.id }.toSet()
        val bag = ArrayDeque(pool.shuffled(rng))
        val answers = ArrayList<KanaUnit>(rounds)
        repeat(rounds) {
            if (bag.isEmpty()) bag.addAll(pool.shuffled(rng))
            answers += bag.removeFirst()
        }
        return answers.map { ans ->
            val confusable = ans.confusables
                .mapNotNull { byId[it] }
                .filter { it.id in poolIds && it.id != ans.id && it.ch != ans.ch }
                .distinctBy { it.ch }
            val rest = pool.filter { it.id != ans.id && it.ch != ans.ch && confusable.none { c -> c.ch == it.ch } }
                .shuffled(rng)
            val distractors = (confusable.shuffled(rng) + rest).distinctBy { it.ch }.take(OPTIONS - 1)
            val options = (listOf(ans.ch) + distractors.map { it.ch }).shuffled(rng)
            Question(ans, options)
        }
    }

    fun starsFor(mistakes: Int): Int = when {
        mistakes == 0 -> 3
        mistakes <= 2 -> 2
        else -> 1
    }
}

object MemoryGame {
    const val PAIRS = 6

    data class Card(
        val index: Int,
        val unitId: String,
        val ch: String,
        val romaji: String,
        /** true = 假名面；false = 罗马音面 */
        val isKana: Boolean,
    )

    fun build(pool: List<KanaUnit>, rng: Random, pairs: Int = PAIRS): List<Card> {
        val n = minOf(pairs, pool.size)
        val picked = pool.shuffled(rng).take(n)
        return picked
            .flatMap { u -> listOf(u to true, u to false) }
            .shuffled(rng)
            .mapIndexed { idx, (u, isKana) ->
                Card(idx, u.id, u.ch, u.romaji, isKana)
            }
    }

    fun isMatch(a: Card, b: Card): Boolean = a.unitId == b.unitId && a.isKana != b.isKana

    /** 6 对牌最少 6 步翻完：≤8 步 3 星，≤11 步 2 星，其余 1 星 */
    fun starsFor(moves: Int): Int = when {
        moves <= 8 -> 3
        moves <= 11 -> 2
        else -> 1
    }
}

object MatchGame {
    const val PAIRS = 8

    data class Tile(
        val index: Int,
        val unitId: String,
        val ch: String,
        val romaji: String,
        val script: String,
    )

    /** 同一个音对应的片假名（Unicode 平假名 + 0x60 = 片假名；如 あ U+3042 → ア U+30A2） */
    fun katakanaOf(hira: KanaUnit, allUnits: List<KanaUnit>): KanaUnit? {
        if (hira.script != "hiragana") return null
        val target = hira.ch[0].code + 0x60
        val id = "k" + Integer.toHexString(target)
        return allUnits.firstOrNull { it.id == id && it.script == "katakana" && it.ch[0].code == target }
    }

    fun build(allUnits: List<KanaUnit>, pool: List<KanaUnit>, rng: Random, pairs: Int = PAIRS): List<Tile> {
        val picked = pool.shuffled(rng).filter { katakanaOf(it, allUnits) != null }.take(pairs)
        require(picked.size >= pairs) { "可配对的平/片假名不足 $pairs 对" }
        return picked
            .flatMap { h ->
                val k = katakanaOf(h, allUnits)!!
                // 两张牌共用平假名的 unitId 作为配对键（片假名自身的 k 前缀 id 不同，直接比会永远配不上）
                listOf(Tile(-1, h.id, h.ch, h.romaji, "hiragana"), Tile(-1, h.id, k.ch, k.romaji, "katakana"))
            }
            .shuffled(rng)
            .mapIndexed { idx, t -> t.copy(index = idx) }
    }

    fun isMatch(a: Tile, b: Tile): Boolean = a.unitId == b.unitId && a.script != b.script

    /** 8 对最少 8 步；≤10 步 3 星，≤14 步 2 星，其余 1 星 */
    fun starsFor(moves: Int): Int = when {
        moves <= 10 -> 3
        moves <= 14 -> 2
        else -> 1
    }
}