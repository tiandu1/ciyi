package com.ciyi.app.core

/**
 * 有效学习时间的口径：一张卡片从成为当前页到提交评分之间的活跃前台时长。
 *
 * 原始毫秒如实记在事件上（撤销的事件不计、改判不重新计时），封顶与汇总都在这里算，
 * 不另存「今日时长」计数器——改口径后按新口径重算，不出现两套数字。
 *
 * 拼写时长（`spell_log.elapsed_ms`）不参与达标判定，与「拼写默认不计入每日目标」一致。
 */
object StudyTime {

    /** 单条记录的计时上限：超过视为挂机或走神，只按上限计。原始值仍照实保存。 */
    const val MAX_ITEM_MILLIS = 120_000L

    const val DEFAULT_MINUTES = 20

    /** 抽屉 chip 的预设档位，0 表示关闭时长目标。 */
    val MINUTE_PRESETS = listOf(0, 5, 10, 20)

    fun foregroundLearningActive(
        resumed: Boolean,
        feedVisible: Boolean,
        wordDetailOpen: Boolean,
        editorOpen: Boolean,
        drawerBlocking: Boolean,
        progressDetailOpen: Boolean,
        challengeCongratsOpen: Boolean,
        otherBlockingUi: Boolean
    ): Boolean = resumed && feedVisible && !wordDetailOpen && !editorOpen &&
        !drawerBlocking && !progressDetailOpen && !challengeCongratsOpen && !otherBlockingUi

    fun feedTimingActive(
        active: Boolean,
        currentPage: Int,
        cardCount: Int,
        pickup: Boolean,
        resetTarget: Boolean,
        folderTarget: Boolean
    ): Boolean = active && currentPage in 0 until cardCount && !pickup && !resetTarget && !folderTarget

    fun spellingTimingActive(
        active: Boolean,
        hasWord: Boolean,
        loading: Boolean,
        spellLoading: Boolean,
        saveFailed: Boolean,
        checked: Boolean,
        summary: Boolean,
        membership: Boolean,
        reset: Boolean,
        pickup: Boolean
    ): Boolean = active && hasWord && !loading && !spellLoading && !saveFailed &&
        !checked && !summary && !membership && !reset && !pickup

    /** null 表示这条记录没有时长（1.13 之前的事件、被快甩划过没停过的卡片），不猜数。 */
    fun cappedMillis(rawMillis: Long?): Long? =
        rawMillis?.takeIf { it >= 0 }?.coerceAtMost(MAX_ITEM_MILLIS)

    /** 单条记录封顶后的秒数；没有记录时返回 null，调用方据此区分「0 秒」与「未记录」。 */
    fun secondsOf(rawMillis: Long?): Int? = cappedMillis(rawMillis)?.let { (it / 1000).toInt() }

    /** 一天封顶后的总毫秒换算成秒：每天只截断一次，避免逐条截断累积误差。 */
    fun secondsOfTotal(totalMillis: Long): Int = (totalMillis.coerceAtLeast(0) / 1000).toInt()

    fun minutesOf(seconds: Int): Int = seconds.coerceAtLeast(0) / 60

    /** 抽屉与统计页共用的时长文案：不足一分钟按秒显示，免得「0 分钟」看着像没学。 */
    fun label(seconds: Int): String {
        val s = seconds.coerceAtLeast(0)
        return if (s < 60) "$s 秒" else "${s / 60} 分钟"
    }

    /**
     * 时长这一维算不算达标。三种情况直接放行：口径没启用、这天在启用日之前（历史天照旧承认）、
     * 这天根本没有任何时长记录（旧事件或从旧备份恢复）——不拿缺失的数据卡人。
     */
    fun dimensionMet(day: Long, activeSeconds: Int, hasTime: Boolean, goal: TimeGoal): Boolean = when {
        !goal.active -> true
        day < goal.sinceDay -> true
        !hasTime -> true
        goal.minutes <= 0 -> true
        else -> activeSeconds >= goal.minutes * 60
    }

    /** 还差多少秒；已达标或时长目标关闭时为 0。 */
    fun remainingSeconds(activeSeconds: Int, goal: TimeGoal): Int =
        if (!goal.active || goal.minutes <= 0) 0
        else (goal.minutes * 60 - activeSeconds).coerceAtLeast(0)
}

/** 达标口径：只看词数、只看有效时长，或两者都要满足。 */
enum class GoalMode {
    WORDS, MINUTES, BOTH;

    companion object {
        /** 偏好与备份里存名字；未知值一律回退到词数档，不让旧数据把口径悄悄改掉。 */
        fun fromName(raw: String?): GoalMode = values().firstOrNull { it.name == raw } ?: WORDS
    }
}

/** 时长维度；[mode] 为 WORDS 时这一维完全不参与判定，行为与 1.12 逐字一致。 */
data class TimeGoal(
    val mode: GoalMode = GoalMode.WORDS,
    val minutes: Int = 0,
    /** 时长口径的启用日（业务日序号），之前的日子照旧承认。只在本机，不进备份。 */
    val sinceDay: Long = 0,
) {
    val active: Boolean get() = mode != GoalMode.WORDS

    companion object {
        val OFF = TimeGoal()
    }
}