package com.ciyi.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.YearMonth

/**
 * 每日目标与连续天数的口径。只读学习事件的去重词数与有效时长，不写任何原始记录。
 *
 * 达标判定只有这一处：词数维看 [metByLearning] 的 goalWords，时长维交给 [StudyTime.dimensionMet]，
 * 两维各自的启用日独立 grandfather。[TimeGoal] 为 WORDS 档时行为与 1.12 逐字一致。
 *
 * 补签只改「这一天算不算打卡」的展示口径，不会伪造学习记录，也不会影响排期与统计里的复习次数。
 */
object DailyGoal {

    const val DEFAULT_WORDS = 10
    const val DEFAULT_MAKEUP_QUOTA = 2
    const val DEFAULT_BOUNDARY_HOUR = 0

    /** 抽屉 chip 的预设档位，0 表示关闭目标（关闭后退回「学过就算」的旧口径）。 */
    val WORD_PRESETS = listOf(0, 5, 10, 20)
    val BOUNDARY_PRESETS = listOf(0, 4)
    val MAKEUP_PRESETS = listOf(0, 1, 2, 4)

    private const val HOUR_MILLIS = 3_600_000L

    /**
     * 业务日序号（与 `LocalDate.toEpochDay()` 同轴）。分界小时把整条时间轴前移，
     * 于是凌晨 4 点前的记录归到前一天。偏移按绝对毫秒计算，与仓储侧 SQL 的分桶算法保持一致。
     */
    fun epochDay(
        atMillis: Long,
        boundaryHour: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = Instant.ofEpochMilli(atMillis - boundaryHour.coerceIn(0, 23) * HOUR_MILLIS)
        .atZone(zone).toLocalDate().toEpochDay()

    /** 某业务日的起始绝对毫秒（与 [epochDay] 用同一个偏移规则），供仓储侧划定查询下界。 */
    fun dayStart(
        day: Long,
        boundaryHour: Int,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = LocalDate.ofEpochDay(day).atStartOfDay(zone).toInstant().toEpochMilli() +
        boundaryHour.coerceIn(0, 23) * HOUR_MILLIS

    /** 今天所属的业务日序号。 */
    fun today(
        nowMillis: Long = System.currentTimeMillis(),
        boundaryHour: Int = DEFAULT_BOUNDARY_HOUR,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = epochDay(nowMillis, boundaryHour, zone)

    /**
     * 今天这个业务日的起始毫秒。分界设为 4 点时，凌晨 2 点仍属于昨天，
     * 于是「今日已复习」与每日上限的日切跟抽屉/统计页落在同一条线上，而不是各自回到本地零点。
     */
    fun todayStart(
        nowMillis: Long = System.currentTimeMillis(),
        boundaryHour: Int = DEFAULT_BOUNDARY_HOUR,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long = dayStart(epochDay(nowMillis, boundaryHour, zone), boundaryHour, zone)

    /**
     * 某天是否靠真实学习达标。词数维：历史日按「学过就算」，启用日之后按去重词数够不够目标。
     * 时长维由 [StudyTime.dimensionMet] 判定，[time] 为 WORDS 档时完全不参与。
     * [hasTime] 区分「这天记到 0 秒」与「这天没有任何时长记录」，后者不拿缺失数据卡人。
     */
    fun metByLearning(
        day: Long,
        distinctWords: Int,
        goalWords: Int,
        policySinceDay: Long,
        activeSeconds: Int = 0,
        hasTime: Boolean = false,
        time: TimeGoal = TimeGoal.OFF,
    ): Boolean {
        if (distinctWords <= 0 && activeSeconds <= 0) return false
        val wordsOk = day < policySinceDay || goalWords <= 0 || distinctWords >= goalWords
        val timeOk = StudyTime.dimensionMet(day, activeSeconds, hasTime, time)
        return when (time.mode) {
            GoalMode.WORDS -> distinctWords > 0 && wordsOk
            GoalMode.MINUTES -> timeOk
            GoalMode.BOTH -> distinctWords > 0 && wordsOk && timeOk
        }
    }

    /** 打卡 = 真实学习达标，或该日被补签抵消。 */
    fun isChecked(
        day: Long,
        distinctWords: Int,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        activeSeconds: Int = 0,
        hasTime: Boolean = false,
        time: TimeGoal = TimeGoal.OFF,
    ): Boolean = metByLearning(day, distinctWords, goalWords, policySinceDay, activeSeconds, hasTime, time) ||
        day in makeups

    /** 该日是否可以补签：今天还在进行中不算，已达标的日子不该再花额度。 */
    fun makeupAllowed(
        day: Long,
        distinctWords: Int,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        today: Long,
        activeSeconds: Int = 0,
        hasTime: Boolean = false,
        time: TimeGoal = TimeGoal.OFF,
    ): Boolean = day < today && day !in makeups &&
        !metByLearning(day, distinctWords, goalWords, policySinceDay, activeSeconds, hasTime, time)

    /** 今天还没打卡时从昨天起算，避免早上打开就显示 0。 */
    fun currentStreak(
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        today: Long,
        todayTarget: Int = goalWords,
        seconds: Map<Long, Int> = emptyMap(),
        time: TimeGoal = TimeGoal.OFF,
    ): Int {
        var cursor = today
        if (!checked(cursor, counts, goalWords, policySinceDay, makeups, today, todayTarget, seconds, time)) cursor -= 1
        var streak = 0
        while (checked(cursor, counts, goalWords, policySinceDay, makeups, today, todayTarget, seconds, time)) {
            streak++
            cursor--
        }
        return streak
    }

    /** 历史最长：逐日扫描有记录或被补签的区间，中间断一天就重新起算。 */
    fun bestStreak(
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        today: Long,
        todayTarget: Int = goalWords,
        seconds: Map<Long, Int> = emptyMap(),
        time: TimeGoal = TimeGoal.OFF,
    ): Int {
        val days = counts.keys.filter { it > 0 } + seconds.keys.filter { it > 0 } + makeups
        if (days.isEmpty()) return 0
        val first = days.min()
        val last = days.max().coerceAtMost(today)
        var best = 0
        var run = 0
        var day = first
        while (day <= last) {
            run = if (checked(day, counts, goalWords, policySinceDay, makeups, today, todayTarget, seconds, time)) run + 1 else 0
            if (run > best) best = run
            day++
        }
        return best
    }

    /** 当月已用补签次数：按业务日所属月份计，跨月自动重置。 */
    fun makeupsUsedThisMonth(makeups: Set<Long>, month: YearMonth): Int =
        makeups.count { YearMonth.from(LocalDate.ofEpochDay(it)) == month }

    fun monthOf(day: Long): YearMonth = YearMonth.from(LocalDate.ofEpochDay(day))

    /** 额度关闭（0）时余量恒为 0；未用满时返回剩余额度。 */
    fun makeupsLeft(makeups: Set<Long>, quota: Int, month: YearMonth): Int {
        if (quota <= 0) return 0
        return (quota - makeupsUsedThisMonth(makeups, month)).coerceAtLeast(0)
    }

    private fun checked(
        day: Long,
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        today: Long,
        todayTarget: Int = goalWords,
        seconds: Map<Long, Int> = emptyMap(),
        time: TimeGoal = TimeGoal.OFF,
    ): Boolean = isChecked(
        day, counts[day] ?: 0, targetFor(day, goalWords, today, todayTarget), policySinceDay, makeups,
        seconds[day] ?: 0, seconds.containsKey(day), time,
    )

    /**
     * 某天按哪个词数判达标。只有「今天」会被漏学补偿抬高，历史格子保持各自的保底目标，
     * 这样补偿既不会回写历史，也不会让补签额度凭空多出来。
     */
    private fun targetFor(day: Long, goalWords: Int, today: Long, todayTarget: Int): Int =
        if (day == today) todayTarget.coerceAtLeast(0) else goalWords.coerceAtLeast(0)

    /**
     * 把去重词数、有效时长、补签与设置汇总成统计页要展示的一整块。
     * `cells` 是按业务日升序的最近 [windowDays] 天（含今天），供打卡条渲染。
     * [seconds] 只收录「这天至少有一条时长记录」的日子，缺键即视为没有时长数据。
     */
    fun progress(
        counts: Map<Long, Int>,
        makeups: Set<Long>,
        goalWords: Int,
        makeupQuota: Int,
        policySinceDay: Long,
        today: Long,
        windowDays: Int = 14,
        todayTarget: Int = goalWords,
        seconds: Map<Long, Int> = emptyMap(),
        time: TimeGoal = TimeGoal.OFF,
        rawCounts: Map<Long, Int> = counts,
        activities: Map<Long, ActivityCounts> = emptyMap(),
        activityGoalEnabled: Boolean = false,
    ): DailyProgress {
        val month = monthOf(today)
        val used = makeupsUsedThisMonth(makeups, month)
        val from = today - windowDays + 1
        val target = targetFor(today, goalWords, today, todayTarget)
        val cells = DayMarks.marks(from, today, counts, goalWords, policySinceDay, makeups, today, target, seconds, time)
            .mapIndexed { index, mark ->
                val day = from + index
                DayCell(
                    epochDay = day,
                    mark = mark,
                    distinctWords = rawCounts[day] ?: 0,
                    activeSeconds = seconds[day] ?: 0,
                    goalUnits = counts[day] ?: 0,
                    activityCount = activities[day]?.total ?: 0,
                )
            }
        val todayDistinct = rawCounts[today] ?: 0
        val todayActivity = activities[today] ?: ActivityCounts()
        val todayGoalUnits = counts[today] ?: 0
        val todaySeconds = seconds[today] ?: 0
        val todayHasTime = seconds.containsKey(today)
        val met = metByLearning(today, todayGoalUnits, target, policySinceDay, todaySeconds, todayHasTime, time)
        return DailyProgress(
            goalWords = goalWords,
            todayTargetWords = target,
            policySinceDay = policySinceDay,
            todayDistinct = todayDistinct,
            todayActivity = todayActivity,
            todayGoalUnits = todayGoalUnits,
            activityGoalEnabled = activityGoalEnabled,
            todayMet = met,
            todayChecked = met || today in makeups,
            streak = currentStreak(counts, goalWords, policySinceDay, makeups, today, target, seconds, time),
            bestStreak = bestStreak(counts, goalWords, policySinceDay, makeups, today, target, seconds, time),
            makeupQuota = makeupQuota,
            makeupsUsedThisMonth = used,
            makeupsLeft = if (makeupQuota <= 0) 0 else (makeupQuota - used).coerceAtLeast(0),
            cells = cells,
            today = today,
            todaySeconds = todaySeconds,
            todayHasTime = todayHasTime,
            goalMinutes = time.minutes,
            goalMode = time.mode,
            timeSinceDay = time.sinceDay,
        )
    }
}

data class DayCell(
    val epochDay: Long,
    val mark: DayMark,
    val distinctWords: Int,
    val activeSeconds: Int = 0,
    val goalUnits: Int = distinctWords,
    val activityCount: Int = 0,
)

/** 统计页「今日目标」与「连续天数」两个模块的一次性读数。 */
data class DailyProgress(
    val goalWords: Int,
    /**
     * 今天实际要学的词数：默认等于 [goalWords]，开启「补偿计入打卡」后是保底目标加当天补偿。
     * 历史格子仍按 [goalWords] 判达标。
     */
    val todayTargetWords: Int = goalWords,
    /** 目标口径的启用日（业务日序号），之前的日子按「学过就算」。 */
    val policySinceDay: Long,
    val todayDistinct: Int,
    val todayActivity: ActivityCounts = ActivityCounts(),
    val todayGoalUnits: Int = todayDistinct,
    val activityGoalEnabled: Boolean = false,
    /** 今天靠真实学习达标；目标关闭时等于「今天学过」。 */
    val todayMet: Boolean,
    /** 达标或被补签抵消。 */
    val todayChecked: Boolean,
    val streak: Int,
    val bestStreak: Int,
    val makeupQuota: Int,
    val makeupsUsedThisMonth: Int,
    val makeupsLeft: Int,
    val cells: List<DayCell>,
    /** 今天的业务日序号，时长口径的启用日判定要用它。 */
    val today: Long = 0,
    /** 今天封顶后的有效学习秒数；只算刷词事件，拼写时长不参与。 */
    val todaySeconds: Int = 0,
    /** 今天是否至少有一条时长记录；false 表示这天没有时长数据（旧事件或旧备份）。 */
    val todayHasTime: Boolean = false,
    val goalMinutes: Int = 0,
    val goalMode: GoalMode = GoalMode.WORDS,
    /** 时长口径的启用日；之前的日子照旧承认。 */
    val timeSinceDay: Long = 0,
) {
    /** 还差多少个目标单位达标；已达标或目标关闭时为 0。 */
    val remaining: Int
        get() = if (todayTargetWords <= 0 || todayMet) 0
        else (todayTargetWords - todayGoalUnits).coerceAtLeast(0)

    /** 时长这一维今天是否已被承认：只看词数 / 关闭 / 启用前的日子 / 没有时长数据 / 已学满。 */
    val timeMet: Boolean
        get() = StudyTime.dimensionMet(today, todaySeconds, todayHasTime, timeGoal)

    /** 还差多少秒达标；时长这一维已被承认时为 0。 */
    val remainingSeconds: Int
        get() = if (timeMet) 0 else StudyTime.remainingSeconds(todaySeconds, timeGoal)

    /** 0f..1f 的今日进度，供进度环绘制；组合档取两维里较慢的那一维。 */
    val fraction: Float
        get() = when (goalMode) {
            GoalMode.WORDS -> wordsFraction
            GoalMode.MINUTES -> minutesFraction
            GoalMode.BOTH -> minOf(wordsFraction, minutesFraction)
        }

    /** 目标整体关闭：此时「学过就算」，与只看词数档的旧行为一致。 */
    val goalOff: Boolean
        get() = when (goalMode) {
            GoalMode.WORDS -> goalWords <= 0
            GoalMode.MINUTES -> goalMinutes <= 0
            GoalMode.BOTH -> goalWords <= 0 && goalMinutes <= 0
        }

    val goalTitle: String
        get() = when {
            goalOff -> "每日目标已关闭"
            goalMode == GoalMode.MINUTES || todayTargetWords <= 0 -> "今日目标 $goalMinutes 分钟有效学习"
            goalMode == GoalMode.BOTH && goalMinutes > 0 ->
                if (activityGoalEnabled) "今日目标 $todayTargetWords 个单位 + $goalMinutes 分钟"
                else "今日目标 $todayTargetWords 个词 + $goalMinutes 分钟"
            else -> if (activityGoalEnabled) "今日目标 $todayTargetWords 个单位" else "今日目标 $todayTargetWords 个不同单词"
        }

    /** 进度环旁的一行说明：按口径说清还差什么，没有时长数据时不谎报「还差分钟」。 */
    val goalNote: String
        get() {
            val learned = if (activityGoalEnabled) {
                "原始 $todayDistinct 词 · 活动 ${todayActivity.total} 次 · 加权 $todayGoalUnits"
            } else "今天已学 $todayDistinct 个"
            val spent = "有效学习 ${StudyTime.label(todaySeconds)}"
            val unit = if (activityGoalEnabled) "单位" else "个"
            val combinedUnit = if (activityGoalEnabled) "单位" else "个词"
            return when {
                goalOff -> "今天学过 $todayDistinct 个词，按旧口径算打卡"
                goalMode == GoalMode.WORDS ->
                    if (todayMet) "已达标 · $learned" else "还差 $remaining $unit · $learned"
                goalMode == GoalMode.MINUTES -> when {
                    !todayHasTime -> if (todayMet) "已达标 · $learned · 还没有时长记录"
                        else "今天还没有时长记录 · 学过就算打卡"
                    todayMet -> "已达标 · $spent"
                    else -> "还差 ${StudyTime.label(remainingSeconds)} · $spent"
                }
                else -> {
                    val need = listOfNotNull(
                        if (remaining > 0) "差 $remaining $combinedUnit" else null,
                        if (remainingSeconds > 0) "差 ${StudyTime.label(remainingSeconds)}" else null
                    )
                    val tail = if (todayHasTime) "$learned · $spent" else "$learned · 还没有时长记录"
                    when {
                        todayMet -> "已达标 · $tail"
                        need.isEmpty() -> "今天还没开始 · $tail"
                        else -> "${need.joinToString("、")} · $tail"
                    }
                }
            }
        }

    /** 刷词页顶栏的一行轻提示：比统计页短，只报当前口径的进度，不弹窗不打断。 */
    val goalBanner: String
        get() {
            val minutesDone = StudyTime.minutesOf(todaySeconds)
            val wordsPart = if (activityGoalEnabled) "今日 $todayGoalUnits / $todayTargetWords 单位" else "今日 $todayDistinct / $todayTargetWords"
            val timePart = "有效学习 $minutesDone / $goalMinutes 分"
            val completedWords = if (activityGoalEnabled) "今日目标已完成 · 加权 $todayGoalUnits（原始 $todayDistinct 词）" else "今日目标已完成 · $todayDistinct 个"
            return when {
                goalMode == GoalMode.WORDS ->
                    if (todayMet) completedWords else wordsPart
                !todayHasTime -> when {
                    todayMet -> "今日目标已完成 · 学过就算"
                    goalMode == GoalMode.BOTH && todayTargetWords > 0 -> wordsPart
                    else -> "今天还没有时长记录"
                }
                todayMet -> when (goalMode) {
                    GoalMode.MINUTES -> "今日目标已完成 · ${StudyTime.label(todaySeconds)}"
                    else -> if (activityGoalEnabled) {
                        "今日目标已完成 · 加权 $todayGoalUnits + ${StudyTime.label(todaySeconds)}"
                    } else "今日目标已完成 · $todayDistinct 个 + ${StudyTime.label(todaySeconds)}"
                }
                goalMode == GoalMode.MINUTES -> timePart
                todayTargetWords > 0 -> "$wordsPart · $timePart"
                else -> timePart
            }
        }

    private val timeGoal: TimeGoal get() = TimeGoal(goalMode, goalMinutes, timeSinceDay)

    private val wordsFraction: Float
        get() = if (todayTargetWords <= 0) {
            if (todayGoalUnits > 0) 1f else 0f
        } else {
            (todayGoalUnits.toFloat() / todayTargetWords).coerceIn(0f, 1f)
        }

    private val minutesFraction: Float
        get() = if (goalMinutes <= 0 || timeMet) {
            if (todaySeconds > 0 || todayGoalUnits > 0) 1f else 0f
        } else {
            (todaySeconds.toFloat() / (goalMinutes * 60)).coerceIn(0f, 1f)
        }
}

/** 打卡日历上一格的状态。 */
enum class DayMark { MET, MAKEUP, PARTIAL, EMPTY, FUTURE }

object DayMarks {

    /** 逐日打标，供统计页的连续天数条渲染。`todayTarget` 只作用于今天那一格。 */
    fun marks(
        from: Long,
        to: Long,
        counts: Map<Long, Int>,
        goalWords: Int,
        policySinceDay: Long,
        makeups: Set<Long>,
        today: Long,
        todayTarget: Int = goalWords,
        seconds: Map<Long, Int> = emptyMap(),
        time: TimeGoal = TimeGoal.OFF,
    ): List<DayMark> = (from..to).map { day ->
        val distinct = counts[day] ?: 0
        val secs = seconds[day] ?: 0
        val target = if (day == today) todayTarget.coerceAtLeast(0) else goalWords.coerceAtLeast(0)
        when {
            day > today -> DayMark.FUTURE
            DailyGoal.metByLearning(day, distinct, target, policySinceDay, secs, seconds.containsKey(day), time) -> DayMark.MET
            day in makeups -> DayMark.MAKEUP
            distinct > 0 || secs > 0 -> DayMark.PARTIAL
            else -> DayMark.EMPTY
        }
    }
}
