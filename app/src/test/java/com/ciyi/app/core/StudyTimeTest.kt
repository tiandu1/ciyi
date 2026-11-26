package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 有效学习时间的口径：封顶、缺失数据不猜数、汇总截断与时长维达标判定。 */
class StudyTimeTest {

    private val day = 20773L
    private val minutes20 = TimeGoal(GoalMode.MINUTES, 20, day)

    @Test
    fun cappedMillis_missingStaysMissing() {
        assertNull(StudyTime.cappedMillis(null))
        assertNull(StudyTime.secondsOf(null))
    }

    @Test
    fun cappedMillis_negativeIsTreatedAsMissing() {
        assertNull(StudyTime.cappedMillis(-1))
        assertNull(StudyTime.cappedMillis(-120_000))
        assertEquals(0L, StudyTime.cappedMillis(0))
    }

    @Test
    fun cappedMillis_clampsIdleCardsAtTwoMinutes() {
        assertEquals(120_000L, StudyTime.cappedMillis(120_001))
        assertEquals(120_000L, StudyTime.cappedMillis(3_600_000))
        assertEquals(120_000L, StudyTime.cappedMillis(120_000))
        assertEquals(45_000L, StudyTime.cappedMillis(45_000))
    }

    @Test
    fun secondsOf_floorsEachItem() {
        assertEquals(0, StudyTime.secondsOf(999))
        assertEquals(1, StudyTime.secondsOf(1_000))
        assertEquals(120, StudyTime.secondsOf(999_999))
    }

    /** 逐条截断会少算：三条 1999 ms 应得 5 秒，不是 3 秒。 */
    @Test
    fun secondsOfTotal_truncatesOncePerDay() {
        val items = listOf(1_999L, 1_999L, 1_999L)
        assertEquals(5, StudyTime.secondsOfTotal(items.sum()))
        assertEquals(3, items.mapNotNull { StudyTime.secondsOf(it) }.sum())
        assertEquals(0, StudyTime.secondsOfTotal(-5))
    }

    @Test
    fun minutesOf_floorsAndClamps() {
        assertEquals(0, StudyTime.minutesOf(59))
        assertEquals(1, StudyTime.minutesOf(60))
        assertEquals(20, StudyTime.minutesOf(1_200))
        assertEquals(0, StudyTime.minutesOf(-10))
    }

    @Test
    fun label_showsSecondsBelowOneMinute() {
        assertEquals("0 秒", StudyTime.label(0))
        assertEquals("45 秒", StudyTime.label(45))
        assertEquals("1 分钟", StudyTime.label(60))
        assertEquals("12 分钟", StudyTime.label(750))
        assertEquals("0 秒", StudyTime.label(-3))
    }

    @Test
    fun presets_startAtOffAndAscend() {
        assertEquals(0, StudyTime.MINUTE_PRESETS.first())
        assertEquals(StudyTime.MINUTE_PRESETS.sorted(), StudyTime.MINUTE_PRESETS)
        assertTrue(StudyTime.DEFAULT_MINUTES in StudyTime.MINUTE_PRESETS)
    }

    @Test
    fun dimensionMet_wordsModeNeverBlocks() {
        assertFalse(TimeGoal.OFF.active)
        assertTrue(StudyTime.dimensionMet(day, 0, false, TimeGoal.OFF))
        assertTrue(StudyTime.dimensionMet(day, 0, true, TimeGoal(GoalMode.WORDS, 20, day)))
    }

    @Test
    fun dimensionMet_daysBeforeEnablementAreAdmitted() {
        assertTrue(StudyTime.dimensionMet(day - 1, 0, true, minutes20))
        assertFalse(StudyTime.dimensionMet(day, 0, true, minutes20))
    }

    /** 这天一条时长都没记到（旧事件或旧备份恢复），不拿缺失的数据卡人。 */
    @Test
    fun dimensionMet_dayWithoutAnyTimeDataIsAdmitted() {
        assertTrue(StudyTime.dimensionMet(day, 0, false, minutes20))
        assertFalse(StudyTime.dimensionMet(day, 0, true, minutes20))
    }

    @Test
    fun dimensionMet_zeroMinutesGoalIsOff() {
        assertTrue(StudyTime.dimensionMet(day, 0, true, TimeGoal(GoalMode.MINUTES, 0, day)))
        assertTrue(StudyTime.dimensionMet(day, 0, true, TimeGoal(GoalMode.BOTH, -5, day)))
    }

    @Test
    fun dimensionMet_requiresTheFullMinuteCount() {
        assertFalse(StudyTime.dimensionMet(day, 1_199, true, minutes20))
        assertTrue(StudyTime.dimensionMet(day, 1_200, true, minutes20))
        assertTrue(StudyTime.dimensionMet(day, 5_000, true, minutes20))
    }

    private fun foreground(
        resumed: Boolean = true,
        feedVisible: Boolean = true,
        wordDetailOpen: Boolean = false,
        editorOpen: Boolean = false,
        drawerBlocking: Boolean = false,
        progressDetailOpen: Boolean = false,
        challengeCongratsOpen: Boolean = false,
        otherBlockingUi: Boolean = false
    ): Boolean = StudyTime.foregroundLearningActive(
        resumed = resumed,
        feedVisible = feedVisible,
        wordDetailOpen = wordDetailOpen,
        editorOpen = editorOpen,
        drawerBlocking = drawerBlocking,
        progressDetailOpen = progressDetailOpen,
        challengeCongratsOpen = challengeCongratsOpen,
        otherBlockingUi = otherBlockingUi
    )

    @Test
    fun foregroundLearningRequiresResumedFeedWithNoBlockingUi() {
        assertTrue(foreground())
        assertFalse(foreground(resumed = false))
        assertFalse(foreground(feedVisible = false))
    }

    @Test
    fun foregroundLearningStopsForEachOverlay() {
        val blockers = listOf<Pair<String, () -> Boolean>>(
            "word detail" to { foreground(wordDetailOpen = true) },
            "editor" to { foreground(editorOpen = true) },
            "drawer" to { foreground(drawerBlocking = true) },
            "progress detail" to { foreground(progressDetailOpen = true) },
            "challenge congrats" to { foreground(challengeCongratsOpen = true) },
            "other blocking UI" to { foreground(otherBlockingUi = true) }
        )
        blockers.forEach { (name, blocked) -> assertFalse(name, blocked()) }
    }

    private fun spell(
        loading: Boolean = false,
        spellLoading: Boolean = false,
        saveFailed: Boolean = false,
        checked: Boolean = false,
        summary: Boolean = false,
        membership: Boolean = false,
        reset: Boolean = false,
        pickup: Boolean = false,
        hasWord: Boolean = true
    ): Boolean = StudyTime.spellingTimingActive(
        active = true,
        hasWord = hasWord,
        loading = loading,
        spellLoading = spellLoading,
        saveFailed = saveFailed,
        checked = checked,
        summary = summary,
        membership = membership,
        reset = reset,
        pickup = pickup
    )

    @Test
    fun feedTimingRequiresLiveCardAndNoInterruption() {
        assertTrue(StudyTime.feedTimingActive(true, 0, 3, pickup = false, resetTarget = false, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(false, 0, 3, pickup = false, resetTarget = false, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(true, 0, 3, pickup = true, resetTarget = false, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(true, 0, 3, pickup = false, resetTarget = true, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(true, 0, 3, pickup = false, resetTarget = false, folderTarget = true))
    }

    @Test
    fun feedTimingStopsOutsideCardPages() {
        assertFalse(StudyTime.feedTimingActive(true, -1, 3, pickup = false, resetTarget = false, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(true, 3, 3, pickup = false, resetTarget = false, folderTarget = false))
        assertFalse(StudyTime.feedTimingActive(true, 0, 0, pickup = false, resetTarget = false, folderTarget = false))
    }

    @Test
    fun spellingTimingRunsOnlyForReadyUnblockedWord() {
        assertTrue(spell())
        assertFalse(spell(hasWord = false))
    }

    @Test
    fun spellingTimingStopsForEachBlockingState() {
        val blockers = listOf<Pair<String, () -> Boolean>>(
            "loading" to { spell(loading = true) },
            "spellLoading" to { spell(spellLoading = true) },
            "saveFailed" to { spell(saveFailed = true) },
            "checked" to { spell(checked = true) },
            "summary" to { spell(summary = true) },
            "membership" to { spell(membership = true) },
            "reset" to { spell(reset = true) },
            "pickup" to { spell(pickup = true) }
        )
        blockers.forEach { (name, blocked) -> assertFalse(name, blocked()) }
    }

    @Test
    fun remainingSeconds_clampsToZeroAndIgnoresWordsMode() {
        assertEquals(0, StudyTime.remainingSeconds(0, TimeGoal.OFF))
        assertEquals(0, StudyTime.remainingSeconds(0, TimeGoal(GoalMode.MINUTES, 0, day)))
        assertEquals(1_200, StudyTime.remainingSeconds(0, minutes20))
        assertEquals(1, StudyTime.remainingSeconds(1_199, minutes20))
        assertEquals(0, StudyTime.remainingSeconds(1_200, minutes20))
        assertEquals(0, StudyTime.remainingSeconds(9_999, minutes20))
    }
}