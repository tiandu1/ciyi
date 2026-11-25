package com.ciyi.app.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * FSRS-5 可选调度算法，默认参数取自 open-spaced-repetition 公开实现。
 * 三档自评映射：生词=Again(1)、模糊=Hard(2)、熟词=Good(3)。
 * 与 SM-2 各自独立保存状态；切换算法时由 Repository 用各自状态重算 due，互不覆盖。
 */
object Fsrs {

    const val STATE_NEW = 0
    const val STATE_LEARNING = 1
    const val STATE_REVIEW = 2

    const val RATING_AGAIN = 1
    const val RATING_HARD = 2
    const val RATING_GOOD = 3

    const val MS_MINUTE = 60_000L
    const val MS_DAY = 86_400_000L

    private const val DECAY = -0.5
    private const val FACTOR = 19.0 / 81.0
    private const val DESIRED_RETENTION = 0.9
    private const val MAX_INTERVAL_DAYS = 365
    private const val MIN_STABILITY = 0.1
    private const val MAX_STABILITY = 36500.0

    private val LEARNING_FIRST_MS = MS_MINUTE
    private val LEARNING_HARD_MS = 330_000L
    private val LEARNING_GOOD_MS = 10 * MS_MINUTE
    private val RELEARN_MS = 10 * MS_MINUTE

    private val W = doubleArrayOf(
        0.40255, 1.18385, 3.173, 15.69105,
        7.1949, 0.5345, 1.4604, 0.0046,
        1.54575, 0.1192, 1.01925, 1.9395,
        0.11, 0.29605, 2.2698, 0.2315,
        2.9898, 0.51655, 0.6621
    )

    data class Memory(
        val state: Int = STATE_NEW,
        val stability: Double = 0.0,
        val difficulty: Double = 0.0,
        val intervalDays: Int = 0,
        val reps: Int = 0,
        val lapses: Int = 0,
        val lastReviewAt: Long = 0L
    )

    data class Scheduled(
        val memory: Memory,
        val dueAt: Long,
        val label: String
    )

    fun ratingFor(grade: Int): Int = when (grade) {
        Sm2.GRADE_AGAIN -> RATING_AGAIN
        Sm2.GRADE_HARD -> RATING_HARD
        else -> RATING_GOOD
    }

    fun retrievability(elapsedDays: Double, stability: Double): Double =
        if (stability <= 0.0) 0.0 else (1.0 + FACTOR * elapsedDays / stability).pow(DECAY)

    fun initStability(rating: Int): Double = W[rating - 1].coerceAtLeast(MIN_STABILITY)

    fun initDifficulty(rating: Int): Double =
        (W[4] - exp(W[5] * (rating - 1)) + 1).coerceIn(1.0, 10.0)

    fun nextDifficulty(difficulty: Double, rating: Int): Double {
        val delta = difficulty - W[6] * (rating - 3)
        return (W[7] * initDifficulty(4) + (1 - W[7]) * delta).coerceIn(1.0, 10.0)
    }

    /** 默认期望保留率 0.9 下，间隔天数约等于稳定度。 */
    fun nextInterval(stability: Double): Int =
        (stability / FACTOR * (DESIRED_RETENTION.pow(1.0 / DECAY) - 1))
            .roundToInt().coerceIn(1, MAX_INTERVAL_DAYS)

    private fun recallStability(d: Double, s: Double, r: Double, rating: Int): Double {
        val hardPenalty = if (rating == RATING_HARD) W[15] else 1.0
        val easyBonus = if (rating == 4) W[16] else 1.0
        return (
            s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) *
                (exp(W[10] * (1 - r)) - 1) * hardPenalty * easyBonus)
            ).coerceIn(MIN_STABILITY, MAX_STABILITY)
    }

    private fun forgetStability(d: Double, s: Double, r: Double): Double =
        (W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp(W[14] * (1 - r)))
            .coerceIn(MIN_STABILITY, MAX_STABILITY)

    private fun shortTermStability(s: Double, rating: Int): Double =
        (s * exp(W[17] * (rating - 3 + W[18]))).coerceIn(MIN_STABILITY, MAX_STABILITY)

    fun schedule(prev: Memory, rating: Int, now: Long): Scheduled =
        if (prev.state == STATE_REVIEW) scheduleReview(prev, rating, now)
        else scheduleLearning(prev, rating, now)

    private fun scheduleLearning(prev: Memory, rating: Int, now: Long): Scheduled {
        val first = prev.state == STATE_NEW
        val s = if (first) initStability(rating) else shortTermStability(prev.stability, rating)
        val d = if (first) initDifficulty(rating) else nextDifficulty(prev.difficulty, rating)
        return when (rating) {
            RATING_AGAIN -> Scheduled(
                prev.copy(
                    state = STATE_LEARNING, stability = s, difficulty = d,
                    intervalDays = 0, lastReviewAt = now
                ),
                now + LEARNING_FIRST_MS,
                minuteLabel(LEARNING_FIRST_MS)
            )

            RATING_HARD -> Scheduled(
                prev.copy(
                    state = STATE_LEARNING, stability = s, difficulty = d,
                    intervalDays = 0, lastReviewAt = now
                ),
                now + LEARNING_HARD_MS,
                minuteLabel(LEARNING_HARD_MS)
            )

            else -> if (first) {
                Scheduled(
                    prev.copy(
                        state = STATE_LEARNING, stability = s, difficulty = d,
                        intervalDays = 0, lastReviewAt = now
                    ),
                    now + LEARNING_GOOD_MS,
                    minuteLabel(LEARNING_GOOD_MS)
                )
            } else {
                val interval = nextInterval(s)
                Scheduled(
                    prev.copy(
                        state = STATE_REVIEW, stability = s, difficulty = d,
                        intervalDays = interval, reps = prev.reps + 1, lastReviewAt = now
                    ),
                    now + interval * MS_DAY,
                    Sm2.intervalLabel(interval)
                )
            }
        }
    }

    private fun scheduleReview(prev: Memory, rating: Int, now: Long): Scheduled {
        val elapsed = max(0.0, (now - prev.lastReviewAt).toDouble() / MS_DAY)
        val r = retrievability(elapsed, prev.stability)
        return if (rating == RATING_AGAIN) {
            val s = forgetStability(prev.difficulty, prev.stability, r)
            Scheduled(
                prev.copy(
                    state = STATE_LEARNING, stability = s,
                    difficulty = nextDifficulty(prev.difficulty, RATING_AGAIN),
                    intervalDays = 0, lapses = prev.lapses + 1, lastReviewAt = now
                ),
                now + RELEARN_MS,
                minuteLabel(RELEARN_MS)
            )
        } else {
            val s = recallStability(prev.difficulty, prev.stability, r, rating)
            val interval = nextInterval(s)
            Scheduled(
                prev.copy(
                    stability = s, difficulty = nextDifficulty(prev.difficulty, rating),
                    intervalDays = interval, reps = prev.reps + 1, lastReviewAt = now
                ),
                now + interval * MS_DAY,
                Sm2.intervalLabel(interval)
            )
        }
    }

    private fun minuteLabel(ms: Long): String = "${(ms.toDouble() / MS_MINUTE).roundToInt()} 分钟后"
}