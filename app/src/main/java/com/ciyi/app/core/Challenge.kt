package com.ciyi.app.core

/**
 * 个人挑战：从起始业务日起，在 N 天窗口内累计学习 M 个不同单词。
 * 达成记录单独列，不改动打卡/连续天数/每日目标口径——本对象只读 wordIdsByDay，不写任何状态。
 * 起始日由调用方在开启当天记录（仅本机、不进备份），与 DailyGoal 的 policySinceDay 同口径。
 */
object Challenge {
    val DAY_PRESETS = listOf(7, 14, 30, 60, 90)
    val WORD_PRESETS = listOf(100, 300, 500, 1000, 2000)
    const val DEFAULT_DAYS = 30
    const val DEFAULT_TARGET_WORDS = 300

    data class Progress(
        val enabled: Boolean,
        val startDay: Long,
        val days: Int,
        val targetWords: Int,
        val deadlineDay: Long,
        val learned: Int,
        val remaining: Int,
        val met: Boolean,
        val expired: Boolean
    ) {
        val inactive: Boolean get() = !enabled || startDay <= 0L || days <= 0 || targetWords <= 0
    }

    /**
     * wordIdsByDay：业务日 epoch day → 该日学过的词 id 集合（与 DailyGoal 同源）。
     * today：当前业务日 epoch day。窗口内取的是词 id 的并集，不是逐日词数之和——
     * 同一个词隔几天再学一次仍然只算一个，跟「不同单词」这句话和里程碑的并集口径对齐。
     */
    fun progress(wordIdsByDay: Map<Long, Set<Long>>, enabled: Boolean, startDay: Long, days: Int,
                 targetWords: Int, today: Long): Progress {
        if (!enabled || startDay <= 0L || days <= 0 || targetWords <= 0) {
            return Progress(false, startDay, days, targetWords, startDay + days - 1, 0, 0, false, false)
        }
        val deadlineDay = startDay + days - 1L
        val learned = wordIdsByDay.entries
            .filter { (d, _) -> d >= startDay && d <= deadlineDay }
            .flatMapTo(HashSet<Long>()) { it.value }
            .size
        val met = learned >= targetWords
        val expired = !met && today > deadlineDay
        return Progress(true, startDay, days, targetWords, deadlineDay, learned,
            maxOf(0, targetWords - learned), met, expired)
    }
}