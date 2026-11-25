package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 补偿读数只依赖业务日序号与去重词数，因此这里用整数日直接构造，不碰时区。
 */
class BacklogTest {

    private val today = 20000L

    /** 目标口径启用日刻意设在窗口内，好让「启用日之前」与「窗口之外」两件事分开测。 */
    private val since = today - 10

    private fun plan(counts: Map<Long, Int>, goal: Int = 10, intensity: Int = 2, strict: Boolean = false) =
        Backlog.plan(counts, goal, since, today, intensity, strict)

    @Test
    fun addFor_scalesIntensityToGoal() {
        assertEquals(listOf(0, 3, 5, 8, 10), (0..4).map { Backlog.addFor(10, it) })
        assertEquals(listOf(0, 1, 3, 4, 5), (0..4).map { Backlog.addFor(5, it) })
        assertEquals(0, Backlog.addFor(0, 4))
    }

    @Test
    fun addFor_clampsIntensityOutOfRange() {
        assertEquals(0, Backlog.addFor(10, -3))
        assertEquals(10, Backlog.addFor(10, 9))
    }

    /** 抽屉把滑块两端写成「不追加 … 每天多学一个完整目标」；公式越过这条线就会在这里失败。 */
    @Test
    fun addFor_staysBetweenZeroAndOneFullGoal() {
        for (goal in 0..500) {
            val adds = Backlog.INTENSITY_PRESETS.map { Backlog.addFor(goal, it) }
            assertEquals(0, adds.first())
            assertEquals(goal, adds.last())
            assertTrue(adds.zipWithNext().all { (lower, upper) -> upper >= lower })
            assertTrue(adds.all { it in 0..goal })
        }
    }

    @Test
    fun owedByDay_skipsTodayAndMetDays() {
        val owed = Backlog.owedByDay(
            mapOf(today to 10, today - 1 to 4, today - 2 to 10, today - 3 to 3),
            10, since, today, windowDays = 14,
        )
        assertEquals(listOf(today - 3 to 7, today - 1 to 6), owed)
    }

    @Test
    fun owedByDay_untouchedDaysCreateNoDebt() {
        val owed = Backlog.owedByDay(
            mapOf(today - 5 to 0, today - 4 to 0, today - 1 to 5, today - 2 to 10),
            10, since, today, windowDays = 30,
        )
        assertEquals(listOf(today - 1 to 5), owed)
    }

    @Test
    fun owedByDay_grandfatheredDaysOweNothing() {
        val counts = mapOf(since - 2 to 1, since - 1 to 3, since to 2)
        assertEquals(listOf(since to 8), Backlog.owedByDay(counts, 10, since, today, windowDays = 30))
    }

    @Test
    fun owedByDay_windowCapsHowFarBackItLooks() {
        val counts = mapOf(today - 30 to 1, today - 1 to 1)
        assertEquals(listOf(today - 1 to 9), Backlog.owedByDay(counts, 10, 0L, today, windowDays = 30))
    }

    @Test
    fun owedByDay_emptyRangeOrClosedGoalOwesNothing() {
        assertTrue(Backlog.owedByDay(mapOf(today to 1), 10, since, today, windowDays = 30).isEmpty())
        assertTrue(Backlog.owedByDay(mapOf(today - 1 to 1), 0, since, today, windowDays = 30).isEmpty())
        assertTrue(Backlog.owedByDay(mapOf(today - 1 to 1), 10, since, today, windowDays = 0).isEmpty())
        assertTrue(Backlog.owedByDay(emptyMap(), 10, since, today, windowDays = 30).isEmpty())
    }

    @Test
    fun plan_todayAddNeverExceedsBacklog() {
        val small = plan(mapOf(today - 1 to 8), intensity = 4)
        assertEquals(2, small.backlogWords)
        assertEquals(2, small.todayAdd)
        val large = plan(mapOf(today - 1 to 1, today - 2 to 1), intensity = 4)
        assertEquals(18, large.backlogWords)
        assertEquals(10, large.todayAdd)
    }

    @Test
    fun plan_intensityZeroAddsNothingButStillReportsBacklog() {
        val p = plan(mapOf(today - 1 to 2), intensity = 0)
        assertEquals(8, p.backlogWords)
        assertEquals(1, p.owedDays)
        assertEquals(0, p.todayAdd)
        assertFalse(p.active)
        assertEquals(10, p.todayTarget)
    }

    @Test
    fun plan_closedGoalDisablesCompensationEntirely() {
        val p = plan(mapOf(today to 3, today - 1 to 2), goal = 0, intensity = 4, strict = true)
        assertEquals(0, p.backlogWords)
        assertEquals(0, p.todayAdd)
        assertEquals(0, p.todayTarget)
        assertEquals(0, p.remaining)
        assertTrue(p.todayMet)
    }

    @Test
    fun plan_strictModeRaisesTodayTarget() {
        val p = plan(mapOf(today to 10, today - 1 to 2, today - 2 to 2), intensity = 2, strict = true)
        assertEquals(5, p.todayAdd)
        assertEquals(15, p.todayTarget)
        assertTrue(p.baseMet)
        assertFalse(p.todayMet)
        assertEquals(5, p.remaining)
    }

    @Test
    fun plan_strictModeIsSatisfiedOnceTargetWordsAreLearned() {
        val p = plan(mapOf(today to 15, today - 1 to 2), intensity = 2, strict = true)
        assertTrue(p.todayMet)
        assertEquals(0, p.remaining)
    }

    @Test
    fun plan_defaultModeChecksAgainstBaseGoalOnly() {
        val p = plan(mapOf(today to 10, today - 1 to 3), intensity = 2, strict = false)
        assertEquals(10, p.todayTarget)
        assertEquals(5, p.todayAdd)
        assertTrue(p.todayMet)
        assertTrue(p.active)
    }

    @Test
    fun plan_strictWithoutAdditionKeepsBaseBehaviour() {
        val noDebt = plan(mapOf(today to 9, today - 1 to 10, today - 2 to 0), intensity = 2, strict = true)
        assertEquals(0, noDebt.todayAdd)
        assertEquals(10, noDebt.todayTarget)
        assertFalse(noDebt.todayMet)
        assertEquals(1, noDebt.remaining)
        val closedGoal = plan(mapOf(today to 9), goal = 0, intensity = 2, strict = true)
        assertEquals(0, closedGoal.todayTarget)
        assertTrue(closedGoal.todayMet)
    }

    @Test
    fun plan_partialStudyReducesTheDebtOfThatDay() {
        val p = plan(mapOf(today - 1 to 6, today - 2 to 7, today - 3 to 10), intensity = 4)
        assertEquals(2, p.owedDays)
        assertEquals(7, p.backlogWords)
        assertEquals(7, p.todayAdd)
    }

    @Test
    fun plan_matchesDailyGoalMetWhenCompensationIsIdle() {
        val counts = mapOf(today to 4)
        val progress = DailyGoal.progress(counts, emptySet(), 10, 2, since, today, windowDays = 3)
        val p = plan(counts, intensity = 3)
        assertEquals(progress.todayMet, p.baseMet)
        assertEquals(progress.todayDistinct, p.todayDistinct)
        assertEquals(0, p.todayAdd)
    }

    /**
     * 打卡口径只有一个来源：把 plan 的目标交给 DailyGoal，两边的达标与「还差几个」必须逐项相等，
     * 否则统计页的环、打卡条最后一格和顶栏轻提示会互相打脸。
     */
    @Test
    fun plan_todayTargetAgreesWithDailyGoalProgress() {
        for (learned in listOf(0, 4, 10, 12, 15, 20)) {
            for (intensity in 0..4) {
                for (strict in listOf(false, true)) {
                    val counts = mapOf(today to learned, today - 1 to 4)
                    val p = plan(counts, intensity = intensity, strict = strict)
                    val progress = DailyGoal.progress(
                        counts = counts,
                        makeups = emptySet(),
                        goalWords = 10,
                        makeupQuota = 2,
                        policySinceDay = since,
                        today = today,
                        windowDays = 3,
                        todayTarget = p.todayTarget,
                    )
                    val tag = "learned=$learned intensity=$intensity strict=$strict"
                    assertEquals(tag, p.todayMet, progress.todayMet)
                    assertEquals(tag, p.remaining, progress.remaining)
                    assertEquals(tag, p.todayTarget, progress.todayTargetWords)
                }
            }
        }
    }
}
