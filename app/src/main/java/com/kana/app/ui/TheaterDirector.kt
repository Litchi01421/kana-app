package com.kana.app.ui

import kotlin.math.abs
import kotlin.math.sin

/**
 * v3.1「导演层」—— 把 8 拍剧本翻成镜头语言。
 *
 * v3.0 的舞台只有「背景缓慢横移 + 角色 6 帧循环」，一集 8 拍的镜头完全一样，
 * 所以孩子看到的是 8 张会动一点的 PPT，而不是一集动画。这里补上动画番真正在用的三样东西：
 *
 *  1. **每拍一镜**：[BeatKind] 决定这一拍是开场拉镜 / 词汇推近 / 大喊冲击 / 拆音节分段摇镜 /
 *     短语缓推 / 找字特写 / 跟读左右摇 / 告别拉远。镜头参数随**拍内时间 t** 连续变化，不是硬切。
 *  2. **冲击帧**：喊叫与开场在 0~50ms 内有一次白闪（[Shot.flash]），配合 [Shot.lines] 的集中线，
 *     这是动画里"气势"的来源，也是 v3.0 最缺的部分。
 *  3. **多层摄影**：背景按 [Shot.zoom] 全量位移，角色层只取 45%（[Shot.actorZoom]），
 *     两层速度不同 → 视差，画面立刻有纵深，不再是一张贴图在飘。
 *
 * 全部是纯函数（[shot] 只吃 kind + t），因此导演逻辑可以脱离 Compose 单测。
 */
enum class BeatKind { OPEN, WORD, SHOUT, FIND, SPELL, PHRASE, REPEAT, BYE }

object Director {

    /** 一拍的全部镜头参数（长度单位为 dp，由舞台按 density 换成 px） */
    data class Shot(
        val zoom: Float = 1f,
        val panX: Float = 0f,
        val panY: Float = 0f,
        val shake: Float = 0f,
        val flash: Float = 0f,
        val lines: Float = 0f,
        val bob: Float = 0f,
        val actorZoom: Float = 1f,
    )

    /**
     * 8 拍固定结构的镜头类型。第 3 拍（idx 2）在大喊集是 SHOUT、在找字集是 FIND，
     * 由互动类型决定 —— 这样镜头跟着"孩子要做什么"走。
     */
    fun kindOf(idx: Int, interact: String): BeatKind = when (idx) {
        0 -> BeatKind.OPEN
        1 -> BeatKind.WORD
        2 -> if (interact == "SHOUT") BeatKind.SHOUT else BeatKind.FIND
        3 -> BeatKind.SPELL
        4 -> BeatKind.PHRASE
        5 -> BeatKind.FIND
        6 -> BeatKind.REPEAT
        else -> BeatKind.BYE
    }

    /** 每拍的镜头提示语（给家长看的"这一镜在干嘛"，也解释给孩子听） */
    fun hintOf(kind: BeatKind): String = when (kind) {
        BeatKind.OPEN -> "开场拉镜"
        BeatKind.WORD -> "词汇推近"
        BeatKind.SHOUT -> "一起喊 · 冲击镜"
        BeatKind.FIND -> "找字特写"
        BeatKind.SPELL -> "拆音节 · 分段摇镜"
        BeatKind.PHRASE -> "短语缓推"
        BeatKind.REPEAT -> "跟读左右摇"
        BeatKind.BYE -> "告别拉远"
    }

    private fun out(x: Float): Float {
        val v = x.coerceIn(0f, 1f)
        return 1f - (1f - v) * (1f - v) * (1f - v)
    }

    private fun inOut(x: Float): Float {
        val v = x.coerceIn(0f, 1f)
        return v * v * (3f - 2f * v)
    }

    private fun lerp(a: Float, b: Float, x: Float) = a + (b - a) * x

    /** 拍内时间 t∈[0,1] → 镜头。t 用线性推进（easing 在这里按镜头分别做） */
    fun shot(kind: BeatKind, tRaw: Float): Shot {
        val t = tRaw.coerceIn(0f, 1f)
        val openFlash = if (t < 0.06f) (1f - t / 0.06f) * 0.30f else 0f
        return when (kind) {
            // 开场：从略远处一口气推到全景，落地时有一点白闪
            BeatKind.OPEN -> Shot(
                zoom = lerp(1.26f, 1.02f, out(t)),
                panY = lerp(8f, 0f, out(t)),
                flash = openFlash,
                actorZoom = lerp(0.97f, 1f, out(t)),
            )
            // 词汇：缓慢推近到中景，画面上抬一点（像抬头看这朵云/这栋楼）
            BeatKind.WORD -> Shot(
                zoom = lerp(1.04f, 1.16f, inOut(t)),
                panY = -5f * t,
                lines = 0.16f * (1f - t),
            )
            // 大喊：冲击镜 —— 一进来就是大特写 + 震动 + 集中线，然后缓回
            BeatKind.SHOUT -> Shot(
                zoom = lerp(1.36f, 1.06f, out(t)),
                shake = 11f * (1f - t) * (1f - t),
                flash = openFlash + if (t < 0.14f) 0.16f * (1f - t / 0.14f) else 0f,
                lines = 1f - t * 0.8f,
                bob = -abs(sin(t * 6.2831855f * 2f)) * 13f,
            )
            // 找字：稳稳的特写，角色轻轻起伏，等孩子点
            BeatKind.FIND -> Shot(
                zoom = 1.13f + 0.02f * sin(t * 3.14159f),
                bob = sin(t * 6.2831855f) * 2f,
            )
            // 拆音节：三段摇镜，每切一个音画面往右挪一格（"音一个音一个地过"）
            BeatKind.SPELL -> {
                val seg = (t * 3f).toInt().coerceIn(0, 2)
                val pan = when (seg) {
                    0 -> -17f
                    1 -> -3f
                    else -> 11f
                }
                Shot(
                    zoom = 1.10f,
                    panX = pan,
                    flash = if (t < 0.05f) 0.22f else 0f,
                )
            }
            // 短语：极缓的推 + 下沉，像镜头跟着孩子的视线看完整幅画
            BeatKind.PHRASE -> Shot(
                zoom = lerp(1.06f, 1.14f, inOut(t)),
                panY = -4f,
            )
            // 跟读：左右摇 + 轻微集中线，制造"该你说了"的节奏
            BeatKind.REPEAT -> Shot(
                zoom = 1.16f,
                panX = sin(t * 6.2831855f) * 12f,
                lines = 0.24f,
            )
            // 告别：镜头慢慢拉开，露出整个场景（收尾）
            BeatKind.BYE -> Shot(
                zoom = lerp(1.18f, 1.0f, inOut(t)),
                panY = lerp(0f, 12f, t),
                actorZoom = lerp(1f, 0.96f, t),
            )
        }
    }

    /**
     * v3.2.0「减少动画」：把一镜的强动效全部归零，只保留静止全景（zoom=1、无位移、无抖动、无白闪、无集中线）。
     * 舞台在 [KanaMotion.calm] 为 true 时用 [calm] 覆盖 [shot] 的结果——导演逻辑本身不变，只是不去"晃"孩子。
     */
    fun calm(shot: Shot): Shot = Shot(zoom = 1f, panX = 0f, panY = 0f, shake = 0f, flash = 0f, lines = 0f, bob = 0f, actorZoom = 1f)

    /** 拍内进度：给字幕牌上方那条细进度条用（0..1） */
    fun progress(t: Float): Float = t.coerceIn(0f, 1f)
}
