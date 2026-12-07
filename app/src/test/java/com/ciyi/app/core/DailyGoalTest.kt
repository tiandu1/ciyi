package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DailyGoalTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val day16 = LocalDate.of(2026, 11, 16)
    private val day15 = LocalDate.of(2026, 11, 15)

    private fun millisAt(date: LocalDate, hour: Int, minute: Int = 0): Long =
        date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun atTime(date: LocalDate, hour: Int, boundaryHour: Int): Long =
        DailyGoal.epochDay(millisAt(date, hour), boundaryHour, zone)

    @Test
    fun epochDay_earlyMorningBelongsToPreviousBusinessDay() {
        assertEquals(day15.toEpochDay(), atTime(day16, 2, 4))
        assertEquals(day16.toEpochDay(), atTime(day16, 4, 4))
        assertEquals(day16.toEpochDay(), atTime(day16, 23, 4))
    }

    @Test
    fun epochDay_boundaryMidnightMatchesCalendarDay() {
        assertEquals(day16.toEpochDay(), atTime(day16, 0, 0))
        assertEquals(day16.toEpochDay(), atTime(day16, 3, 0))
        assertEquals(day15.toEpochDay(), atTime(day16, 1, 23))
    }

    @Test
    fun metByLearning_historicalDaysCountAnyStudy() {
        val since = day16.toEpochDay()
        assertTrue(DailyGoal.metByLearning(since - 1, 1, 10, since))
        assertFalse(DailyGoal.metByLearning(since - 1, 0, 10, since))
    }

    @Test
    fun metByLearning_fromPolicyDayOnRequiresGoalWords() {
        val since = day16.toEpochDay()
        assertFalse(DailyGoal.metByLearning(since, 9, 10, since))
        assertTrue(DailyGoal.metByLearning(since, 10, 10, since))
    }

    @Test
    fun metByLearning_zeroGoalFallsBackToAnyStudy() {
        val since = day16.toEpochDay()
        assertTrue(DailyGoal.metByLearning(since, 1, 0, since))
        assertFalse(DailyGoal.metByLearning(since, 0, 0, since))
    }

    @Test
    fun isChecked_makeupRescuesAnUnmetDay() {
        val since = day16.toEpochDay()
        assertFalse(DailyGoal.isChecked(since, 3, 10, since, emptySet()))
        assertTrue(DailyGoal.isChecked(since, 3, 10, since, setOf(since)))
        assertTrue(DailyGoal.isChecked(since, 0, 10, since, setOf(since)))
    }

    @Test
    fun makeupAllowed_onlyForDaysThatReallyMissedTheGoal() {
        val today = day16.toEpochDay()
        val since = today - 2
        // 口径启用前完全没学的日子可以补
        assertTrue(DailyGoal.makeupAllowed(since - 1, 0, 10, since, emptySet(), today))
        // 启用前学过（哪怕只有 3 词）已按旧口径打卡，不该再花额度
        assertFalse(DailyGoal.makeupAllowed(since - 1, 3, 10, since, emptySet(), today))
        // 启用后没达标、又没补过的日子才是补签对象
        assertTrue(DailyGoal.makeupAllowed(since, 3, 10, since, emptySet(), today))
        // 今天还在进行中，不能提前补
        assertFalse(DailyGoal.makeupAllowed(today, 3, 10, since, emptySet(), today))
        assertFalse(DailyGoal.makeupAllowed(today + 1, 0, 10, since, emptySet(), today))
        assertFalse(DailyGoal.makeupAllowed(since, 12, 10, since, emptySet(), today))
        assertFalse(DailyGoal.makeupAllowed(since, 3, 10, since, setOf(since), today))
    }

    @Test
    fun currentStreak_startsFromYesterdayWhenTodayIsUnmet() {
        val today = day16.toEpochDay()
        val counts = mapOf(today - 2 to 12, today - 1 to 12, today to 4)
        assertEquals(2, DailyGoal.currentStreak(counts, 10, today - 4, emptySet(), today))
    }

    @Test
    fun currentStreak_goalRuleBreaksRunThatOldRuleWouldKeep() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today - 1 to 3, today - 2 to 12)
        assertEquals(1, DailyGoal.currentStreak(counts, 10, today - 2, emptySet(), today))
        // 3 词的那天在口径启用之前，照旧承认
        assertEquals(3, DailyGoal.currentStreak(counts, 10, today, emptySet(), today))
    }

    @Test
    fun currentStreak_makeupFillsTheGap() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today - 2 to 12)
        assertEquals(1, DailyGoal.currentStreak(counts, 10, 0, emptySet(), today))
        assertEquals(3, DailyGoal.currentStreak(counts, 10, 0, setOf(today - 1), today))
    }

    @Test
    fun bestStreak_returnsLongestRunNotTotalDays() {
        val today = day16.toEpochDay()
        val counts = mapOf(
            today to 12, today - 1 to 12, today - 2 to 12,
            today - 5 to 12, today - 6 to 12,
        )
        assertEquals(3, DailyGoal.bestStreak(counts, 10, today - 10, emptySet(), today))
    }

    @Test
    fun bestStreak_ignoresDaysAfterToday() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today + 1 to 12, today + 2 to 12)
        assertEquals(1, DailyGoal.bestStreak(counts, 10, 0, emptySet(), today))
        assertEquals(3, DailyGoal.bestStreak(counts, 10, 0, emptySet(), today + 2))
    }

    @Test
    fun bestStreak_emptyDataIsZero() {
        assertEquals(0, DailyGoal.bestStreak(emptyMap(), 10, 0, emptySet(), day16.toEpochDay()))
        assertEquals(0, DailyGoal.currentStreak(emptyMap(), 10, 0, emptySet(), day16.toEpochDay()))
    }

    @Test
    fun currentStreak_neverExceedsBestStreak() {
        val today = day16.toEpochDay()
        var seed = 20261116L
        repeat(30) {
            val counts = (0L until 40L).associate { offset ->
                seed = seed * 6364136223846793005L + 1442695040888963407L
                val bit = (seed ushr 40) and 1L == 1L
                today - offset to if (bit) 12 else 4
            }
            val best = DailyGoal.bestStreak(counts, 10, today - 40, emptySet(), today)
            val streak = DailyGoal.currentStreak(counts, 10, today - 40, emptySet(), today)
            assertTrue("streak=$streak best=$best", streak <= best)
        }
    }

    @Test
    fun bestStreak_matchesCurrentStreakWhenEveryRecentDayIsMet() {
        val today = day16.toEpochDay()
        val counts = (0L until 7L).associate { offset -> today - offset to 15 }
        assertEquals(7, DailyGoal.currentStreak(counts, 10, today - 6, emptySet(), today))
        assertEquals(7, DailyGoal.bestStreak(counts, 10, today - 6, emptySet(), today))
    }

    @Test
    fun makeupsUsedThisMonth_resetsAcrossMonthBoundary() {
        val oct31 = LocalDate.of(2026, 10, 31).toEpochDay()
        val nov1 = LocalDate.of(2026, 11, 1).toEpochDay()
        val nov16 = day16.toEpochDay()
        val makeups = setOf(oct31, nov1, nov16)
        assertEquals(2, DailyGoal.makeupsUsedThisMonth(makeups, DailyGoal.monthOf(nov16)))
        assertEquals(1, DailyGoal.makeupsUsedThisMonth(makeups, DailyGoal.monthOf(oct31)))
    }

    @Test
    fun makeupsLeft_zeroQuotaAndOveruseClampToZero() {
        val nov1 = LocalDate.of(2026, 11, 1).toEpochDay()
        val month = DailyGoal.monthOf(nov1)
        assertEquals(0, DailyGoal.makeupsLeft(setOf(nov1), 0, month))
        assertEquals(1, DailyGoal.makeupsLeft(setOf(nov1), 2, month))
        assertEquals(0, DailyGoal.makeupsLeft(setOf(nov1, nov1 + 1, nov1 + 2), 2, month))
        assertEquals(2, DailyGoal.makeupsLeft(emptySet(), 2, month))
    }

    @Test
    fun progress_reportsGoalAndStreakTogether() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 6, today - 1 to 12, today - 2 to 12)
        val progress = DailyGoal.progress(counts, emptySet(), 10, 2, today - 5, today, windowDays = 5)
        assertEquals(6, progress.todayDistinct)
        assertFalse(progress.todayMet)
        assertFalse(progress.todayChecked)
        assertEquals(4, progress.remaining)
        assertEquals(2, progress.streak)
        assertEquals(2, progress.bestStreak)
        assertEquals(2, progress.makeupsLeft)
        assertEquals(5, progress.cells.size)
        assertEquals(
            listOf(DayMark.EMPTY, DayMark.EMPTY, DayMark.MET, DayMark.MET, DayMark.PARTIAL),
            progress.cells.map { it.mark },
        )
        assertEquals(listOf(today - 4, today - 3, today - 2, today - 1, today), progress.cells.map { it.epochDay })
    }

    @Test
    fun progress_makeupTurnsTodayIntoCheckedButNotMet() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 3)
        val progress = DailyGoal.progress(counts, setOf(today), 10, 2, 0, today, windowDays = 3)
        assertFalse(progress.todayMet)
        assertTrue(progress.todayChecked)
        assertEquals(1, progress.makeupsUsedThisMonth)
        assertEquals(1, progress.makeupsLeft)
    }

    @Test
    fun progress_zeroGoalTreatsAnyStudyAsMet() {
        val today = day16.toEpochDay()
        val progress = DailyGoal.progress(mapOf(today to 1), emptySet(), 0, 2, today, today, windowDays = 3)
        assertTrue(progress.todayMet)
        assertEquals(0, progress.remaining)
        assertEquals(1f, progress.fraction)
    }

    @Test
    fun progress_fractionClampsAndCountsMakeupQuotaOff() {
        val today = day16.toEpochDay()
        val over = DailyGoal.progress(mapOf(today to 40), emptySet(), 10, 2, today, today, windowDays = 1)
        assertEquals(1f, over.fraction)
        val off = DailyGoal.progress(mapOf(today to 40), emptySet(), 10, 0, today, today, windowDays = 1)
        assertEquals(0, off.makeupsLeft)
        assertEquals(0, DailyGoal.progress(emptyMap(), emptySet(), 10, 2, today, today, windowDays = 0).cells.size)
    }

    /** 漏学补偿只能抬高今天；历史格子、连续天数与补签额度不许被连带改动。 */
    @Test
    fun progress_raisedTodayTargetAffectsOnlyToday() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today - 1 to 12, today - 2 to 12)
        val base = DailyGoal.progress(counts, emptySet(), 10, 2, today - 5, today, windowDays = 3)
        val strict = DailyGoal.progress(counts, emptySet(), 10, 2, today - 5, today, windowDays = 3, todayTarget = 15)
        assertTrue(base.todayMet)
        assertFalse(strict.todayMet)
        assertEquals(10, base.todayTargetWords)
        assertEquals(15, strict.todayTargetWords)
        assertEquals(3, strict.remaining)
        assertEquals(0.8f, strict.fraction, 0.001f)
        assertEquals(base.cells.take(2), strict.cells.take(2))
        assertEquals(DayMark.PARTIAL, strict.cells.last().mark)
        assertEquals(3, base.streak)
        assertEquals(2, strict.streak)
        assertEquals(3, base.bestStreak)
        assertEquals(2, strict.bestStreak)
        assertEquals(2, strict.makeupsLeft)
    }

    @Test
    fun marks_labelsEveryDayState() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today - 1 to 3, today - 3 to 7)
        val marks = DayMarks.marks(today - 4, today + 1, counts, 10, today - 10, setOf(today - 2), today)
        assertEquals(
            listOf(DayMark.EMPTY, DayMark.PARTIAL, DayMark.MAKEUP, DayMark.PARTIAL, DayMark.MET, DayMark.FUTURE),
            marks,
        )
    }

    @Test
    fun marks_grandfatheredDayBelowGoalStillMet() {
        val today = day16.toEpochDay()
        val counts = mapOf(today - 1 to 2)
        val marks = DayMarks.marks(today - 1, today, counts, 10, today, emptySet(), today)
        assertEquals(listOf(DayMark.MET, DayMark.EMPTY), marks)
    }

    @Test
    fun marks_metDayDoesNotNeedMakeup() {
        val today = day16.toEpochDay()
        val counts = mapOf(today - 1 to 15)
        val marks = DayMarks.marks(today - 1, today, counts, 10, 0, setOf(today - 1), today)
        assertEquals(DayMark.MET, marks.first())
    }

    // ---------------------------------------------------------------- 有效时长口径（1.13）

    private val minutes20 = TimeGoal(GoalMode.MINUTES, 20, day16.toEpochDay())
    private val both = TimeGoal(GoalMode.BOTH, 20, day16.toEpochDay())

    /** 默认档必须逐字不变：今天记到了时长也不许把词数不够的日子判成达标。 */
    @Test
    fun metByLearning_wordsModeIsNotRescuedByRecordedTime() {
        val since = day16.toEpochDay()
        assertFalse(DailyGoal.metByLearning(since, 3, 10, since, activeSeconds = 9_999, hasTime = true))
        assertTrue(DailyGoal.metByLearning(since, 10, 10, since, activeSeconds = 0, hasTime = true))
    }

    @Test
    fun metByLearning_minutesModeIgnoresWordCount() {
        val since = day16.toEpochDay()
        assertTrue(DailyGoal.metByLearning(since, 3, 10, since, 1_200, true, minutes20))
        assertFalse(DailyGoal.metByLearning(since, 40, 10, since, 1_199, true, minutes20))
    }

    @Test
    fun metByLearning_minutesModeStillNeedsSomeStudy() {
        val since = day16.toEpochDay()
        assertFalse(DailyGoal.metByLearning(since, 0, 10, since, 0, true, minutes20))
        assertFalse(DailyGoal.metByLearning(since, 0, 0, since, 0, false, minutes20))
    }

    @Test
    fun metByLearning_bothModeRequiresBothDimensions() {
        val since = day16.toEpochDay()
        assertFalse(DailyGoal.metByLearning(since, 12, 10, since, 600, true, both))
        assertFalse(DailyGoal.metByLearning(since, 3, 10, since, 1_800, true, both))
        assertTrue(DailyGoal.metByLearning(since, 10, 10, since, 1_200, true, both))
    }

    /** 时长口径启用前的日子照旧承认，哪怕那天一条时长都没记到。 */
    @Test
    fun metByLearning_minutesModeAdmitsDaysBeforeEnablement() {
        val since = day16.toEpochDay()
        assertTrue(DailyGoal.metByLearning(since - 1, 1, 10, since, 0, false, minutes20))
        assertTrue(DailyGoal.metByLearning(since, 1, 10, since, 0, false, minutes20))
        assertFalse(DailyGoal.metByLearning(since, 1, 10, since, 0, true, minutes20))
    }

    @Test
    fun makeupAllowed_minutesModeUsesTheTimeJudgement() {
        val today = day16.toEpochDay()
        val since = today - 2
        val time = TimeGoal(GoalMode.MINUTES, 20, since)
        assertTrue(DailyGoal.makeupAllowed(since, 30, 10, since, emptySet(), today, 600, true, time))
        assertFalse(DailyGoal.makeupAllowed(since, 3, 10, since, emptySet(), today, 1_200, true, time))
    }

    @Test
    fun currentStreak_minutesModeBreaksOnAShortDay() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 12, today - 1 to 12, today - 2 to 12)
        val seconds = mapOf(today to 1_200, today - 1 to 300, today - 2 to 1_200)
        val time = TimeGoal(GoalMode.MINUTES, 20, today - 5)
        assertEquals(3, DailyGoal.currentStreak(counts, 10, today - 5, emptySet(), today))
        assertEquals(1, DailyGoal.currentStreak(counts, 10, today - 5, emptySet(), today, seconds = seconds, time = time))
        assertEquals(1, DailyGoal.bestStreak(counts, 10, today - 5, emptySet(), today, seconds = seconds, time = time))
    }

    @Test
    fun progress_minutesModeReportsSecondsAndRemaining() {
        val today = day16.toEpochDay()
        val progress = DailyGoal.progress(
            mapOf(today to 4), emptySet(), 10, 2, today, today, windowDays = 1,
            seconds = mapOf(today to 750), time = minutes20,
        )
        assertEquals(750, progress.todaySeconds)
        assertTrue(progress.todayHasTime)
        assertEquals(20, progress.goalMinutes)
        assertEquals(GoalMode.MINUTES, progress.goalMode)
        assertFalse(progress.todayMet)
        assertEquals(450, progress.remainingSeconds)
        assertEquals(0.625f, progress.fraction, 0.001f)
        assertEquals(DayMark.PARTIAL, progress.cells.single().mark)
        assertEquals(750, progress.cells.single().activeSeconds)
    }

    @Test
    fun progress_bothModeFractionTakesTheSlowerDimension() {
        val today = day16.toEpochDay()
        val slowWords = DailyGoal.progress(
            mapOf(today to 5), emptySet(), 10, 2, today, today, windowDays = 1,
            seconds = mapOf(today to 1_200), time = both,
        )
        assertEquals(0.5f, slowWords.fraction, 0.001f)
        assertFalse(slowWords.todayMet)
        val slowTime = DailyGoal.progress(
            mapOf(today to 10), emptySet(), 10, 2, today, today, windowDays = 1,
            seconds = mapOf(today to 600), time = both,
        )
        assertEquals(0.5f, slowTime.fraction, 0.001f)
        assertEquals(600, slowTime.remainingSeconds)
    }

    /** 只看词数时，时长读数只作展示，不许改进度环。 */
    @Test
    fun progress_wordsModeFractionIgnoresSeconds() {
        val today = day16.toEpochDay()
        val progress = DailyGoal.progress(
            mapOf(today to 4), emptySet(), 10, 2, today, today, windowDays = 1,
            seconds = mapOf(today to 9_999),
        )
        assertEquals(0.4f, progress.fraction, 0.001f)
        assertEquals(0, progress.remainingSeconds)
        assertEquals(9_999, progress.todaySeconds)
        assertFalse(progress.todayMet)
    }

    @Test
    fun progress_minutesModeMetDayHasNoRemaining() {
        val today = day16.toEpochDay()
        val progress = DailyGoal.progress(
            mapOf(today to 2), emptySet(), 10, 2, today, today, windowDays = 1,
            seconds = mapOf(today to 1_500), time = minutes20,
        )
        assertTrue(progress.todayMet)
        assertTrue(progress.todayChecked)
        assertEquals(0, progress.remainingSeconds)
        assertEquals(1f, progress.fraction, 0.001f)
        assertEquals(DayMark.MET, progress.cells.single().mark)
    }

    @Test
    fun marks_minutesModeLabelsByTimeNotWords() {
        val today = day16.toEpochDay()
        val counts = mapOf(today to 30, today - 1 to 2)
        val seconds = mapOf(today to 300, today - 1 to 1_200)
        val marks = DayMarks.marks(
            today - 1, today, counts, 10, today - 5, emptySet(), today,
            seconds = seconds, time = TimeGoal(GoalMode.MINUTES, 20, today - 5),
        )
        assertEquals(listOf(DayMark.MET, DayMark.PARTIAL), marks)
    }

    @Test
    fun readings_activityModeKeepsRawCountsAndUsesWeightedUnits() {
        val today = day16.toEpochDay()
        val raw = mapOf(today to 3)
        val weighted = mapOf(today to 12)
        val activities = mapOf(today to ActivityCounts(newWords = 1, reviews = 2))
        val actual = DailyGoal.progress(
            counts = weighted,
            rawCounts = raw,
            activities = activities,
            activityGoalEnabled = true,
            makeups = emptySet(),
            goalWords = 10,
            makeupQuota = 2,
            policySinceDay = today,
            today = today,
            windowDays = 1,
        )
        assertEquals(3, actual.todayDistinct)
        assertEquals(12, actual.todayGoalUnits)
        assertEquals(3, actual.todayActivity.total)
        assertTrue(actual.todayMet)
        assertEquals(0, actual.remaining)
        assertEquals(1f, actual.fraction, 0.001f)
        assertEquals("今日目标 10 个单位", actual.goalTitle)
        assertEquals("已达标 · 原始 3 词 · 活动 3 次 · 加权 12", actual.goalNote)
        assertEquals(3, actual.cells.single().distinctWords)
        assertEquals(12, actual.cells.single().goalUnits)
        assertEquals(3, actual.cells.single().activityCount)
    }

    @Test
    fun readings_weightedWordsDoNotEraseTimeShortfall() {
        val today = day16.toEpochDay()
        val progress = DailyGoal.progress(
            counts = mapOf(today to 10),
            rawCounts = mapOf(today to 1),
            activities = mapOf(today to ActivityCounts(reviews = 1)),
            activityGoalEnabled = true,
            makeups = emptySet(),
            goalWords = 10,
            makeupQuota = 2,
            policySinceDay = today,
            today = today,
            seconds = mapOf(today to 600),
            time = TimeGoal(GoalMode.BOTH, 20, today),
        )
        assertFalse(progress.todayMet)
        assertEquals(0, progress.remaining)
        assertEquals(600, progress.remainingSeconds)
        assertEquals(0.5f, progress.fraction, 0.001f)
        assertEquals("差 10 分钟 · 原始 1 词 · 活动 1 次 · 加权 10 · 有效学习 10 分钟", progress.goalNote)
    }

    private fun reading(
        counts: Map<Long, Int>,
        seconds: Map<Long, Int> = emptyMap(),
        goalWords: Int = 10,
        time: TimeGoal = TimeGoal.OFF,
        today: Long = day16.toEpochDay(),
        rawCounts: Map<Long, Int> = counts,
        activities: Map<Long, ActivityCounts> = emptyMap(),
        activityGoalEnabled: Boolean = false,
    ): DailyProgress = DailyGoal.progress(
        counts, emptySet(), goalWords, 2, today, today, windowDays = 1,
        seconds = seconds, time = time, rawCounts = rawCounts, activities = activities,
        activityGoalEnabled = activityGoalEnabled,
    )

    /** 词数档的标题 / 说明 / 顶栏文案必须与 1.12 逐字一致，时长读数只作展示。 */
    @Test
    fun readings_wordsModeCopyIsUnchanged() {
        val today = day16.toEpochDay()
        val pending = reading(mapOf(today to 4), mapOf(today to 9_999))
        assertFalse(pending.goalOff)
        assertTrue(pending.timeMet)
        assertEquals("今日目标 10 个不同单词", pending.goalTitle)
        assertEquals("还差 6 个 · 今天已学 4 个", pending.goalNote)
        assertEquals("今日 4 / 10", pending.goalBanner)
        val met = reading(mapOf(today to 10), mapOf(today to 30))
        assertEquals("已达标 · 今天已学 10 个", met.goalNote)
        assertEquals("今日目标已完成 · 10 个", met.goalBanner)
    }

    @Test
    fun readings_wordsModeOffKeepsOldCopy() {
        val today = day16.toEpochDay()
        val off = reading(mapOf(today to 3), goalWords = 0)
        assertTrue(off.goalOff)
        assertEquals("每日目标已关闭", off.goalTitle)
        assertEquals("今天学过 3 个词，按旧口径算打卡", off.goalNote)
    }

    @Test
    fun readings_minutesModeTitleNoteAndBanner() {
        val today = day16.toEpochDay()
        val pending = reading(mapOf(today to 4), mapOf(today to 750), time = minutes20)
        assertFalse(pending.goalOff)
        assertFalse(pending.timeMet)
        assertEquals("今日目标 20 分钟有效学习", pending.goalTitle)
        assertEquals("还差 7 分钟 · 有效学习 12 分钟", pending.goalNote)
        assertEquals("有效学习 12 / 20 分", pending.goalBanner)
        val met = reading(mapOf(today to 2), mapOf(today to 1_500), time = minutes20)
        assertTrue(met.timeMet)
        assertEquals("已达标 · 有效学习 25 分钟", met.goalNote)
        assertEquals("今日目标已完成 · 25 分钟", met.goalBanner)
    }

    /** 没有时长记录的日子照旧承认：不许谎报「还差分钟」，也不许把进度环画成空的。 */
    @Test
    fun readings_minutesModeWithoutTimeDataAdmitsTheDay() {
        val today = day16.toEpochDay()
        val studied = reading(mapOf(today to 3), time = minutes20)
        assertFalse(studied.todayHasTime)
        assertTrue(studied.timeMet)
        assertTrue(studied.todayMet)
        assertEquals(0, studied.remainingSeconds)
        assertEquals(1f, studied.fraction, 0.001f)
        assertEquals("已达标 · 今天已学 3 个 · 还没有时长记录", studied.goalNote)
        assertEquals("今日目标已完成 · 学过就算", studied.goalBanner)
        val untouched = reading(emptyMap(), time = minutes20)
        assertFalse(untouched.todayMet)
        assertEquals(0f, untouched.fraction, 0.001f)
        assertEquals("今天还没有时长记录 · 学过就算打卡", untouched.goalNote)
        assertEquals("今天还没有时长记录", untouched.goalBanner)
    }

    @Test
    fun readings_bothModeListsBothShortfalls() {
        val today = day16.toEpochDay()
        val progress = reading(mapOf(today to 5), mapOf(today to 600), time = both)
        assertEquals("今日目标 10 个词 + 20 分钟", progress.goalTitle)
        assertEquals("差 5 个词、差 10 分钟 · 今天已学 5 个 · 有效学习 10 分钟", progress.goalNote)
        assertEquals("今日 5 / 10 · 有效学习 10 / 20 分", progress.goalBanner)
        assertEquals(0.5f, progress.fraction, 0.001f)
        val met = reading(mapOf(today to 10), mapOf(today to 1_200), time = both)
        assertTrue(met.todayMet)
        assertEquals("已达标 · 今天已学 10 个 · 有效学习 20 分钟", met.goalNote)
        assertEquals("今日目标已完成 · 10 个 + 20 分钟", met.goalBanner)
    }

    @Test
    fun readings_bothModeWithoutTimeDataFallsBackToWords() {
        val today = day16.toEpochDay()
        val progress = reading(mapOf(today to 5), time = both)
        assertTrue(progress.timeMet)
        assertEquals(0, progress.remainingSeconds)
        assertEquals("差 5 个词 · 今天已学 5 个 · 还没有时长记录", progress.goalNote)
        assertEquals("今日 5 / 10", progress.goalBanner)
        assertEquals(0.5f, progress.fraction, 0.001f)
    }

    /** 组合档把词数关掉时，标题与说明都退回时长口径，不能打印「差 0 个词」这种空缺口。 */
    @Test
    fun readings_bothModeWithZeroWordsShowsOnlyTime() {
        val today = day16.toEpochDay()
        val progress = reading(emptyMap(), goalWords = 0, time = both)
        assertFalse(progress.goalOff)
        assertEquals("今日目标 20 分钟有效学习", progress.goalTitle)
        assertEquals("今天还没开始 · 今天已学 0 个 · 还没有时长记录", progress.goalNote)
        assertEquals("今天还没有时长记录", progress.goalBanner)
        val off = reading(emptyMap(), goalWords = 0, time = TimeGoal(GoalMode.BOTH, 0, today))
        assertTrue(off.goalOff)
        assertEquals("每日目标已关闭", off.goalTitle)
    }

    /** 时长口径启用前的日子照旧承认，说明里不出现时长缺口。 */
    @Test
    fun readings_beforeTimeEnablementAdmitsTheDay() {
        val today = day16.toEpochDay()
        val progress = reading(
            mapOf(today to 3), mapOf(today to 0),
            time = TimeGoal(GoalMode.MINUTES, 20, today + 1),
        )
        assertTrue(progress.todayHasTime)
        assertTrue(progress.timeMet)
        assertTrue(progress.todayMet)
        assertEquals(0, progress.remainingSeconds)
        assertEquals("已达标 · 有效学习 0 秒", progress.goalNote)
        assertEquals("今日目标已完成 · 0 秒", progress.goalBanner)
    }
}
