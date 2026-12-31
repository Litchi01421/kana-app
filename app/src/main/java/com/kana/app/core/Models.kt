package com.kana.app.core

enum class Skill { RECOG, WRITE, AUDIO }

enum class Rating(val v: Int) {
    AGAIN(1), HARD(2), GOOD(3), EASY(4);

    companion object {
        fun of(v: Int): Rating = entries.first { it.v == v }
    }
}

data class Pt(val x: Float, val y: Float)

data class KanaUnit(
    val id: String,
    val ch: String,
    val romaji: String,
    val script: String,
    val row: String,
    val group: String,
    val strokes: List<List<Pt>>,
    val confusables: List<String>,
) {
    val known: Boolean get() = strokes.isNotEmpty()
}

data class CardState(
    val cardId: String,
    val d: Double,
    val s: Double,
    val dueAt: Long,
    val reps: Int = 0,
    val lapses: Int = 0,
    val lastRating: Int = 0,
    val lastReviewedAt: Long = 0L,
)

data class Scheduled(val d: Double, val s: Double, val dueAt: Long, val intervalDays: Double)

data class Card(val cardId: String, val unitId: String, val skill: Skill, val isNew: Boolean)

fun cardIdOf(unitId: String, skill: Skill) = "$unitId:${skill.name}"
