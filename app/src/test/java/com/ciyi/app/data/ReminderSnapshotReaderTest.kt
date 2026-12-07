package com.ciyi.app.data

import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.GoalMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ReminderSnapshotReaderTest {
    private val today = LocalDate.of(2026, 11, 16).toEpochDay()
    private val now = LocalDate.of(2026, 11, 16)
        .atTime(12, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    @Test fun newWordCount_unlimitedUsesAllUnlearned() {
        assertEquals(37, remainingNewWordCount(37, 12, 0))
        assertEquals(37, remainingNewWordCount(37, 12, -1))
    }

    @Test fun newWordCount_limitedByRemainingAllowanceAndUnlearned() {
        assertEquals(6, remainingNewWordCount(30, 4, 10))
        assertEquals(2, remainingNewWordCount(2, 4, 10))
        assertEquals(0, remainingNewWordCount(30, 10, 10))
        assertEquals(0, remainingNewWordCount(30, 12, 10))
    }

    @Test fun goalPending_makeupDoesNotCountAsMet() {
        val settings = Settings(dailyGoalWords = 10)
        assertTrue(goalPending(settings, words = mapOf(today to ids(9)), makeups = setOf(today)))
        assertFalse(goalPending(settings, words = mapOf(today to ids(10)), makeups = setOf(today)))
    }

    @Test fun goalPending_currentActivitySettingsOverrideStaleTimelineInMemory() {
        val stale = ActivityGoalTimeline(
            listOf(ActivityGoalRule(today, ActivityGoalPreferences(enabled = true, newWordWeight = 1)))
        ).encode()
        val settings = Settings(
            dailyGoalWords = 5,
            activityGoal = ActivityGoalPreferences(enabled = true, newWordWeight = 2),
        )
        assertFalse(
            goalPending(
                settings,
                timelineText = stale,
                activities = mapOf(today to ActivityCounts(newWords = 3)),
            )
        )
    }

    @Test fun goalPending_strictBacklogRaisesTodayTarget() {
        val words = mapOf(today - 1 to ids(2), today to ids(10))
        val strict = Settings(dailyGoalWords = 10, backlogIntensity = 2, strictMakeup = true)
        val relaxed = strict.copy(strictMakeup = false)
        assertTrue(goalPending(strict, policyDay = today - 10, words = words))
        assertFalse(goalPending(relaxed, policyDay = today - 10, words = words))
    }

    @Test fun goalPending_timeOnlyUsesActiveSeconds() {
        val settings = Settings(
            dailyGoalWords = 0,
            dailyGoalMode = GoalMode.MINUTES,
            dailyGoalMinutes = 10,
        )
        assertTrue(goalPending(settings, seconds = mapOf(today to 300)))
        assertFalse(goalPending(settings, seconds = mapOf(today to 600)))
    }

    @Test fun goalPending_bothRequiresWordsAndTime() {
        val settings = Settings(
            dailyGoalWords = 10,
            dailyGoalMode = GoalMode.BOTH,
            dailyGoalMinutes = 10,
        )
        val words = mapOf(today to ids(10))
        assertTrue(goalPending(settings, words = words, seconds = mapOf(today to 300)))
        assertFalse(goalPending(settings, words = words, seconds = mapOf(today to 600)))
    }

    @Test fun goalPending_missingPolicyDayFallsBackToTodayWithoutHistoricalDebt() {
        val settings = Settings(dailyGoalWords = 10, backlogIntensity = 2, strictMakeup = true)
        val words = mapOf(today - 1 to ids(2), today to ids(10))
        assertFalse(goalPending(settings, policyDay = -1L, words = words))
    }

    @Test fun goalPending_boundaryHourUsesBusinessDay() {
        val earlyMorning = LocalDate.of(2026, 11, 17)
            .atTime(2, 0)
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()
        val settings = Settings(dailyGoalWords = 10, dayBoundaryHour = 4)
        assertFalse(
            goalPending(
                settings,
                at = earlyMorning,
                words = mapOf(today to ids(10)),
            )
        )
    }

    private fun goalPending(
        settings: Settings,
        timelineText: String? = null,
        policyDay: Long = today,
        timeGoalDay: Long = today,
        at: Long = now,
        words: Map<Long, Set<Long>> = emptyMap(),
        activities: Map<Long, ActivityCounts> = emptyMap(),
        seconds: Map<Long, Int> = emptyMap(),
        makeups: Set<Long> = emptySet(),
    ): Boolean = computeReminderGoalPending(
        settings = settings,
        timelineText = timelineText,
        storedPolicyDay = policyDay,
        storedTimeGoalDay = timeGoalDay,
        now = at,
        wordIdsByDay = words,
        activityCountsByDay = activities,
        activeSecondsByDay = seconds,
        makeups = makeups,
    )

    private fun ids(count: Int): Set<Long> = (1L..count.toLong()).toSet()
}
