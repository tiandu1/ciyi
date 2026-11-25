package com.ciyi.app.core

/** 重现强度档：按张数（现状默认）或按分钟（FSRS 风格 learning 步长）。 */
enum class RepeatMode { COUNTS, MINUTES }

/**
 * 「按分钟」档的短期重现决策：判坏后不再按张数插队，而是记一个到点时刻，
 * 由调用方在翻页时把已到点的卡刷进队列。
 *
 * 步长取 FSRS 官方默认 learning 步长：生词 1 分钟、模糊 10 分钟，熟词不重现。
 * 计时用单调时钟（elapsedRealtime），只在本次会话内有效——重建队列或重启应用后
 * 未到的重现直接作废，不伪造「你还没练够」。
 */
object TimedRepeat {

    const val MINUTE_MILLIS = 60_000L

    data class Pending(val uid: String, val wordId: Long, val dueAtElapsed: Long)

    /** 该档位几分钟重现；熟词返回 null。 */
    fun minutesFor(grade: Int): Int? = when (grade) {
        Sm2.GRADE_AGAIN -> 1
        Sm2.GRADE_HARD -> 10
        else -> null
    }

    /** 排一个待重现；熟词或未知档位返回 null。 */
    fun schedule(nowElapsed: Long, grade: Int, uid: String, wordId: Long): Pending? =
        minutesFor(grade)?.let { Pending(uid, wordId, nowElapsed + it * MINUTE_MILLIS) }

    /** 已到点的待重现，按到点先后排；恰好等于到点时刻算已到。 */
    fun due(pending: List<Pending>, nowElapsed: Long): List<Pending> =
        pending.filter { it.dueAtElapsed <= nowElapsed }.sortedBy { it.dueAtElapsed }

    /** 刷进队列后剩下的继续等。 */
    fun remaining(pending: List<Pending>, flushed: List<Pending>): List<Pending> = pending.filterNot { it in flushed }

    /** 改判成熟词：这个词还没到点的重现全部作废。 */
    fun cancelFor(pending: List<Pending>, wordId: Long): List<Pending> = pending.filterNot { it.wordId == wordId }
}
