package com.spectralis.learning

/** A question asked some days after [lessonId] was finished. It never repeats one from the lesson. */
data class ReviewQuestion(val lessonId: String, val step: Step)

/** How well one review question is remembered. */
data class Memory(
    /** Times in a row it was answered right first time, each on a later day. */
    val streak: Int,
    val dueAtMillis: Long,
)

/**
 * Decides when to ask again. Each right answer makes the wait longer; a wrong one starts over. Recalling
 * something just before it is forgotten is what makes it last.
 */
object ReviewSchedule {
    /** A question remembered this many times in a row counts as mastered. */
    const val MASTERED = 2
    const val ROUND = 5

    private const val DAY = 24 * 60 * 60 * 1000L
    private val WAITS = longArrayOf(1, 3, 7, 21, 60)

    fun after(before: Memory?, firstTry: Boolean, now: Long): Memory {
        val streak = if (firstTry) (before?.streak ?: 0) + 1 else 0
        return Memory(streak, now + WAITS[streak.coerceAtMost(WAITS.lastIndex)] * DAY)
    }

    /** Questions to ask now, longest overdue first. [finished] maps lessons to when they were finished. */
    fun due(questions: List<ReviewQuestion>, finished: Map<String, Long>, memories: Map<String, Memory>, now: Long) =
        questions.mapNotNull { q ->
            val finishedAt = finished[q.lessonId] ?: return@mapNotNull null
            val at = memories[q.step.id]?.dueAtMillis ?: (finishedAt + WAITS[0] * DAY)
            if (at <= now) q to at else null
        }.sortedBy { it.second }.map { it.first }

    fun isMastered(lessonId: String, questions: List<ReviewQuestion>, memories: Map<String, Memory>): Boolean =
        questions.filter { it.lessonId == lessonId }
            .let { own -> own.isNotEmpty() && own.all { (memories[it.step.id]?.streak ?: 0) >= MASTERED } }
}
