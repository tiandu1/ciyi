package com.ciyi.app.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * SM-2 间隔重复算法（含 Anki 风格的首次学习步长）。
 *
 * 三档自评映射到 SM-2 的 quality：
 *  - 生词 AGAIN = 1
 *  - 模糊 HARD  = 3
 *  - 熟词 GOOD  = 5
 *
 * 状态机：
 *  NEW --GOOD--> REVIEW(1d)
 *  NEW --HARD--> LEARNING(+10min) --GOOD--> REVIEW(1d)
 *  NEW --AGAIN-> LEARNING(+1min)
 *  REVIEW --GOOD--> interval = interval * EF （首次 1d，第二次 6d）
 *  REVIEW --HARD--> interval = max(interval + 1, interval * 1.2)
 *  REVIEW --AGAIN-> LEARNING(+10min)，lapses + 1，EF - 0.2
 *
 * EF（ease factor）初始 2.5，范围 [1.3, 2.8]。
 * 所有时间均以毫秒时间戳持久化，重启后不丢失。
 */
object Sm2 {

    const val STATE_NEW = 0
    const val STATE_LEARNING = 1
    const val STATE_REVIEW = 2

    const val GRADE_AGAIN = 1
    const val GRADE_HARD = 3
    const val GRADE_GOOD = 5

    const val MS_MINUTE = 60_000L
    const val MS_DAY = 86_400_000L

    private const val MIN_EASE = 1.3
    private const val MAX_EASE = 2.8
    private const val MAX_INTERVAL_DAYS = 365

    data class Memory(
        val state: Int = STATE_NEW,
        val ease: Double = 2.5,
        val intervalDays: Int = 0,
        val reps: Int = 0,
        val lapses: Int = 0
    )

    data class Scheduled(
        val memory: Memory,
        val dueAt: Long,
        /** 人类可读的下次复习间隔，用于界面提示 */
        val label: String
    )

    fun schedule(prev: Memory, grade: Int, now: Long): Scheduled {
        val ease = prev.ease.coerceIn(MIN_EASE, MAX_EASE)
        return when (prev.state) {
            STATE_NEW, STATE_LEARNING -> scheduleLearning(prev, ease, grade, now)
            else -> scheduleReview(prev, ease, grade, now)
        }
    }

    private fun scheduleLearning(prev: Memory, ease: Double, grade: Int, now: Long): Scheduled =
        when (grade) {
            GRADE_AGAIN -> Scheduled(
                prev.copy(
                    state = STATE_LEARNING,
                    ease = max(MIN_EASE, ease - 0.20),
                    intervalDays = 0,
                    reps = 0,
                    lapses = prev.lapses + 1
                ),
                now + MS_MINUTE,
                "1 分钟后"
            )

            GRADE_HARD -> Scheduled(
                prev.copy(
                    state = STATE_LEARNING,
                    ease = max(MIN_EASE, ease - 0.10),
                    intervalDays = 0,
                    reps = prev.reps
                ),
                now + 10 * MS_MINUTE,
                "10 分钟后"
            )

            else -> Scheduled(
                prev.copy(
                    state = STATE_REVIEW,
                    ease = min(MAX_EASE, ease + 0.05),
                    intervalDays = 1,
                    reps = max(1, prev.reps),
                    lapses = prev.lapses
                ),
                now + MS_DAY,
                "1 天后"
            )
        }

    private fun scheduleReview(prev: Memory, ease: Double, grade: Int, now: Long): Scheduled =
        when (grade) {
            GRADE_AGAIN -> Scheduled(
                prev.copy(
                    state = STATE_LEARNING,
                    ease = max(MIN_EASE, ease - 0.20),
                    intervalDays = 0,
                    reps = 0,
                    lapses = prev.lapses + 1
                ),
                now + 10 * MS_MINUTE,
                "10 分钟后"
            )

            GRADE_HARD -> {
                val next = min(
                    MAX_INTERVAL_DAYS,
                    max(prev.intervalDays + 1, (prev.intervalDays * 1.2).roundToInt())
                )
                Scheduled(
                    prev.copy(
                        ease = max(MIN_EASE, ease - 0.15),
                        intervalDays = next,
                        reps = prev.reps
                    ),
                    now + next * MS_DAY,
                    intervalLabel(next)
                )
            }

            else -> {
                val next = when {
                    prev.reps <= 0 -> 1
                    prev.reps == 1 -> 6
                    else -> min(MAX_INTERVAL_DAYS, max(1, (prev.intervalDays * ease).roundToInt()))
                }
                Scheduled(
                    prev.copy(
                        ease = min(MAX_EASE, ease + 0.10),
                        intervalDays = next,
                        reps = prev.reps + 1
                    ),
                    now + next * MS_DAY,
                    intervalLabel(next)
                )
            }
        }

    fun intervalLabel(days: Int): String = when {
        days <= 0 -> "稍后"
        days == 1 -> "1 天后"
        days < 30 -> "$days 天后"
        days < 365 -> "${(days / 30.0).roundToInt()} 个月后"
        else -> "1 年后"
    }

    /** 生词/模糊在本次刷词流内的重现间隔（张数） */
    fun reinsertAfter(grade: Int): Int = if (grade == GRADE_AGAIN) 3 else 8
}
