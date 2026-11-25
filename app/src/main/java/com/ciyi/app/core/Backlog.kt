package com.ciyi.app.core

/**
 * 漏学补偿：把「过去学过但没学够的那些天欠下的差额」换算成今天实际多学的词数。
 *
 * 只读去重词数，不写任何原始记录，也不改排期与到期时间；待补数量不会超过真实欠下的量，
 * 强度调到最左就完全不追加。是否把补偿计入打卡由 [Compensation.strict] 控制，默认不计入。
 */
object Backlog {

    const val DEFAULT_INTENSITY = 2
    const val MAX_INTENSITY = 4

    /** 只回看最近这么多天，避免久未使用后待补数量无限增长。 */
    const val WINDOW_DAYS = 30

    val INTENSITY_PRESETS = listOf(0, 1, 2, 3, 4)

    /** 一个完整目标日在给定强度下应追加多少词；强度 4 等于再加一个完整目标。 */
    fun addFor(goalWords: Int, intensity: Int): Int {
        val goal = goalWords.coerceAtLeast(0)
        val step = intensity.coerceIn(0, MAX_INTENSITY)
        return (goal * step + MAX_INTENSITY / 2) / MAX_INTENSITY
    }

    /**
     * 窗口内每个「学过但没学够」的日子欠下的词数（不含今天，今天还在进行中）。
     *
     * 完全没学的日子不算欠：那是断签的代价，已由连续天数与补签承载，不再叠加成任务量，
     * 否则偶尔用一用的用户会看到一笔永远补不完的账。启用日之前的日子按旧口径算达标，也不欠。
     * 目标关闭时没有任何欠账。
     */
    fun owedByDay(
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        today: Long,
        windowDays: Int = WINDOW_DAYS,
    ): List<Pair<Long, Int>> {
        if (goalWords <= 0 || windowDays <= 0) return emptyList()
        val from = maxOf(policySinceDay, today - windowDays + 1)
        if (from > today - 1) return emptyList()
        return (from until today).mapNotNull { day ->
            val learned = counts[day] ?: 0
            val missing = goalWords - learned
            if (learned > 0 && missing > 0) day to missing else null
        }
    }

    fun plan(
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        today: Long,
        intensity: Int,
        strict: Boolean,
        windowDays: Int = WINDOW_DAYS,
    ): Compensation {
        val owed = owedByDay(counts, goalWords, policySinceDay, today, windowDays)
        val backlog = owed.sumOf { it.second }
        val todayDistinct = counts[today] ?: 0
        val add = addFor(goalWords, intensity).coerceAtMost(backlog)
        val baseMet = DailyGoal.metByLearning(today, todayDistinct, goalWords, policySinceDay)
        val target = goalWords + add
        return Compensation(
            intensity = intensity.coerceIn(0, MAX_INTENSITY),
            goalWords = goalWords.coerceAtLeast(0),
            todayDistinct = todayDistinct,
            todayAdd = add,
            backlogWords = backlog,
            owedDays = owed.size,
            strict = strict,
            todayTarget = if (strict && add > 0) target else goalWords.coerceAtLeast(0),
            baseMet = baseMet,
            todayMet = if (strict && add > 0) baseMet && todayDistinct >= target else baseMet,
        )
    }
}

/** 补偿的一次性读数：待补总量、今天追加多少、以及严格模式下的达标判定。 */
data class Compensation(
    val intensity: Int,
    val goalWords: Int,
    val todayDistinct: Int,
    /** 今天实际追加的词数，已裁剪到不超过待补总量。 */
    val todayAdd: Int,
    val backlogWords: Int,
    /** 窗口内欠着进度的天数，用来说明待补数量从哪来。 */
    val owedDays: Int,
    val strict: Boolean,
    /** 打卡要看的词数：严格模式下含补偿，否则就是保底目标。 */
    val todayTarget: Int,
    /** 只看保底目标是否完成。 */
    val baseMet: Boolean,
    /** 按当前严格模式口径是否完成。 */
    val todayMet: Boolean,
) {
    /** 补偿链条是否真的在工作：目标开着、有欠账、强度不为 0。 */
    val active: Boolean get() = goalWords > 0 && todayAdd > 0

    /** 距离今天要完成的词数还差多少；已完成或目标关闭时为 0。 */
    val remaining: Int
        get() = if (todayTarget <= 0 || todayMet) 0 else (todayTarget - todayDistinct).coerceAtLeast(0)
}
