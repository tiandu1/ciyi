package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 补签准入：名额、当天状态、今天之内、窗口外静默。 */
class MakeupGuardTest {

    private val day = 20000L

    private fun cell(mark: DayMark, words: Int = 3, at: Long = day) = DayCell(at, mark, words)

    private fun progress(quota: Int, left: Int, cells: List<DayCell>) = DailyProgress(
        goalWords = 10, policySinceDay = 1, todayDistinct = 0, todayMet = false, todayChecked = false,
        streak = 0, bestStreak = 0, makeupQuota = quota, makeupsUsedThisMonth = quota - left,
        makeupsLeft = left, cells = cells, today = day + 1)

    @Test fun partialPastDayIsAllowed() {
        val d = MakeupGuard.add(progress(2, 1, listOf(cell(DayMark.PARTIAL))), day, day + 1)
        assertTrue(d.allowed)
        assertNull(d.message)
    }

    @Test fun emptyDayIsAllowed() {
        assertTrue(MakeupGuard.add(progress(2, 2, listOf(cell(DayMark.EMPTY))), day, day + 1).allowed)
    }

    @Test fun closedQuotaRejectsWithTheSwitchPointer() {
        val d = MakeupGuard.add(progress(0, 0, listOf(cell(DayMark.PARTIAL))), day, day + 1)
        assertFalse(d.allowed)
        assertTrue(d.message!!.contains("每月补签次数"))
    }

    @Test fun exhaustedMonthRejects() {
        val d = MakeupGuard.add(progress(2, 0, listOf(cell(DayMark.PARTIAL))), day, day + 1)
        assertFalse(d.allowed)
        assertEquals("本月 2 次补签已经用完，下月重置", d.message)
    }

    @Test fun alreadyMetDayRejectsAndReportsItsWordCount() {
        val d = MakeupGuard.add(progress(2, 1, listOf(cell(DayMark.MET, words = 7))), day, day + 1)
        assertFalse(d.allowed)
        assertTrue(d.message!!.contains("7"))
    }

    @Test fun alreadyMadeUpDayRejects() {
        val d = MakeupGuard.add(progress(2, 1, listOf(cell(DayMark.MAKEUP))), day, day + 1)
        assertFalse(d.allowed)
        assertTrue(d.message!!.contains("已经补过签"))
    }

    @Test fun todayAndFutureAreNotMakeupTargets() {
        assertFalse(MakeupGuard.add(progress(2, 2, listOf(cell(DayMark.EMPTY, at = day + 1))), day + 1, day + 1).allowed)
        assertFalse(MakeupGuard.add(progress(2, 2, listOf(cell(DayMark.EMPTY, at = day + 2))), day + 2, day + 1).allowed)
    }

    @Test fun dayOutsideTheViewedWindowIsRejectedSilently() {
        val d = MakeupGuard.add(progress(2, 2, listOf(cell(DayMark.EMPTY, at = day - 90))), day, day + 1)
        assertFalse(d.allowed)
        assertNull(d.message)
    }

    /**
     * 双花的根源是喂旧视图：名额只剩 1 次时两次点击各拿一份「还剩 1 次」的视图就都会放行。
     * 判定改成喂写入后现读的那份，第二次就会被拒。
     */
    @Test fun secondSpendSeesTheReducedQuota() {
        val stale = progress(2, 1, listOf(cell(DayMark.PARTIAL)))
        assertTrue(MakeupGuard.add(stale, day, day + 1).allowed)
        assertFalse(MakeupGuard.add(progress(2, 0, listOf(cell(DayMark.MAKEUP))), day, day + 1).allowed)
        // 对照：若两次都喂同一份 stale 视图，第二次仍然放行——这就是要防的那种错。
        assertTrue(MakeupGuard.add(stale, day, day + 1).allowed)
    }
}
