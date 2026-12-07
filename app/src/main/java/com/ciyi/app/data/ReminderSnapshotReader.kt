package com.ciyi.app.data

import android.content.Context
import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.Backlog
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.TimeGoal

/** 提醒到点所需的最小只读结果。 */
internal data class ReminderSnapshot(
    val dueCount: Int,
    val goalPending: Boolean,
    val newWordCount: Int,
)

private const val GOAL_WINDOW_DAYS = 14

internal object ReminderSnapshotReader {
    private const val PREFS = "ciyi_prefs"
    private const val GOAL_POLICY_DAY = "goal_policy_since_day"
    private const val TIME_GOAL_DAY = "time_goal_since_day"

    fun read(
        context: Context,
        bankId: Long,
        settings: Settings,
        now: Long = System.currentTimeMillis(),
    ): ReminderSnapshot {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val data = WordRepository(context).reminderSnapshot(
            bankId = bankId,
            coreOnly = settings.coreOnly,
            boundaryHour = settings.dayBoundaryHour,
            now = now,
        )
        return ReminderSnapshot(
            dueCount = data.dueCount,
            goalPending = computeReminderGoalPending(
                settings = settings,
                timelineText = prefs.getString(ActivityGoalTimeline.PREFS_KEY, null),
                storedPolicyDay = prefs.getLong(GOAL_POLICY_DAY, -1L),
                storedTimeGoalDay = prefs.getLong(TIME_GOAL_DAY, -1L),
                now = now,
                wordIdsByDay = data.wordIdsByDay,
                activityCountsByDay = data.activityCountsByDay,
                activeSecondsByDay = data.activeSecondsByDay,
                makeups = data.makeups,
            ),
            newWordCount = remainingNewWordCount(
                unlearnedWordCount = data.unlearnedWordCount,
                newWordsToday = data.todayCounts.first,
                dailyNewLimit = settings.dailyNewLimit,
            ),
        )
    }
}

/** 与 MainViewModel.computeGoalView 的今日目标部分等价；偏好启用日缺失时只回退到 today。 */
internal fun computeReminderGoalPending(
    settings: Settings,
    timelineText: String?,
    storedPolicyDay: Long,
    storedTimeGoalDay: Long,
    now: Long,
    wordIdsByDay: Map<Long, Set<Long>>,
    activityCountsByDay: Map<Long, ActivityCounts>,
    activeSecondsByDay: Map<Long, Int>,
    makeups: Set<Long>,
): Boolean {
    val boundary = settings.dayBoundaryHour
    val today = DailyGoal.today(now, boundary)
    val policy = storedPolicyDay.takeIf { it > 0L } ?: today
    val counts = wordIdsByDay.mapValues { it.value.size }
    var timeline = ActivityGoalTimeline.decode(timelineText)
    if (timeline.preferencesFor(today) != settings.activityGoal.normalized()) {
        timeline = timeline.with(settings.activityGoal, today)
    }
    val goalCounts = timeline.unitsByDay(counts, activityCountsByDay)
    val plan = Backlog.plan(
        counts = goalCounts,
        goalWords = settings.dailyGoalWords,
        policySinceDay = policy,
        today = today,
        intensity = settings.backlogIntensity,
        strict = settings.strictMakeup,
    )
    val time = if (settings.dailyGoalMode == GoalMode.WORDS) {
        TimeGoal.OFF
    } else {
        TimeGoal(
            mode = settings.dailyGoalMode,
            minutes = settings.dailyGoalMinutes,
            sinceDay = storedTimeGoalDay.takeIf { it > 0L } ?: today,
        )
    }
    val progress = DailyGoal.progress(
        counts = goalCounts,
        rawCounts = counts,
        activities = activityCountsByDay,
        activityGoalEnabled = settings.activityGoal.enabled,
        makeups = makeups,
        goalWords = settings.dailyGoalWords,
        makeupQuota = settings.makeupQuota,
        policySinceDay = policy,
        today = today,
        windowDays = GOAL_WINDOW_DAYS,
        todayTarget = plan.todayTarget,
        seconds = activeSecondsByDay,
        time = time,
    )
    return !progress.todayMet
}

/** 新词可学数同时受未学词总数与当日剩余额度约束。 */
internal fun remainingNewWordCount(
    unlearnedWordCount: Int,
    newWordsToday: Int,
    dailyNewLimit: Int,
): Int {
    val unlearned = unlearnedWordCount.coerceAtLeast(0)
    if (dailyNewLimit <= 0) return unlearned
    val remaining = (dailyNewLimit - newWordsToday.coerceAtLeast(0)).coerceAtLeast(0)
    return minOf(unlearned, remaining)
}
