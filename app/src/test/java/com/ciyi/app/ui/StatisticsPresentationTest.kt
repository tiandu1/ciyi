package com.ciyi.app.ui

import com.ciyi.app.data.StatisticsDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatisticsPresentationTest {
    @Test fun milestonesUseExactLifetimeThresholds() {
        val expected = mapOf(0 to 0, 99 to 0, 100 to 1, 101 to 1, 499 to 1, 500 to 2,
            501 to 2, 999 to 2, 1000 to 3, 1001 to 3, Int.MAX_VALUE to 3)
        expected.forEach { (words, reached) ->
            val actual = statisticsMilestones(words)
            assertEquals(listOf(100, 500, 1000), actual.map { it.words })
            assertEquals("$words", List(3) { it < reached }, actual.map { it.reached })
        }
    }

    @Test fun milestonesRecalculateDownwardRatherThanLatchingUnlocks() {
        assertEquals(3, statisticsMilestones(1000).count { it.reached })
        assertEquals(2, statisticsMilestones(999).count { it.reached })
        assertEquals(1, statisticsMilestones(499).count { it.reached })
        assertEquals(0, statisticsMilestones(99).count { it.reached })
        assertEquals(0, statisticsMilestones(0).count { it.reached })
    }

    @Test fun calendarWindowsAlignToSelectedWeekAndContainToday() {
        val base = LocalDate.of(2026, 11, 16).toEpochDay()
        for (offset in 0..6) for (weeks in listOf(8, 12, 26)) for (monday in listOf(true, false)) {
            val today = base + offset
            val days = statisticsCalendarDays(today, weeks, monday)
            assertEquals(weeks * 7, days.size)
            assertEquals(if (monday) 1 else 7, LocalDate.ofEpochDay(days.first()).dayOfWeek.value)
            assertEquals(if (monday) 7 else 6, LocalDate.ofEpochDay(days.last()).dayOfWeek.value)
            assertTrue(days.zipWithNext().all { (a, b) -> b == a + 1 })
            assertTrue(today in days.takeLast(7))
            assertTrue(days.first() >= today - 187)
            assertTrue(days.last() - today in 0..6)
        }
    }

    @Test fun calendarsCrossYearAndLeapDayWithoutDuplicatingDates() {
        for (date in listOf("2027-01-01", "2024-03-01")) {
            val today = LocalDate.parse(date).toEpochDay()
            val days = statisticsCalendarDays(today, 8, true)
            assertEquals(56, days.distinct().size)
            assertTrue(today in days)
            if (date == "2024-03-01") assertTrue(LocalDate.of(2024, 2, 29).toEpochDay() in days)
        }
    }

    @Test fun invalidCalendarWindowUsesTwelveWeeks() {
        assertEquals(84, statisticsCalendarDays(0, 0, true).size)
        assertEquals(84, statisticsCalendarDays(0, Int.MAX_VALUE, false).size)
    }

    @Test fun timeLabelsPreserveMissingMeasuredZeroAndRemainders() {
        assertEquals("未记录", statisticsTimeLabel(null))
        assertEquals("0 秒", statisticsTimeLabel(0))
        assertEquals("59 秒", statisticsTimeLabel(59))
        assertEquals("1 分钟", statisticsTimeLabel(60))
        assertEquals("2 分 1 秒", statisticsTimeLabel(121))
    }

    @Test fun attemptsIncludeSpellingButDoNotDoubleCountWordsOrGrades() {
        val day = StatisticsDay(1, newCount = 1, reviewCount = 2, practiceCount = 3,
            spellingCount = 4, distinctWords = 6, gradeAgain = 1, gradeGood = 2, activeSeconds = 120)
        assertEquals(10, day.statisticsAttempts())
        assertEquals(0, StatisticsDay(1).statisticsAttempts())
    }
}
