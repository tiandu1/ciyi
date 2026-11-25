package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「已学过却没有排期」这种行的识别与修补。 */
class ScheduleRowsTest {

    @Test fun learnedRowWithoutScheduleIsTheBrokenShape() {
        assertTrue(ScheduleRows.isUnscheduledLearned(state = 2, dueAt = 0L))
        assertTrue(ScheduleRows.isUnscheduledLearned(state = 1, dueAt = -5L))
        assertFalse(ScheduleRows.isUnscheduledLearned(state = 1, dueAt = 1L))
        // 没学过的词本来就没有到期时刻，那不是畸形。
        assertFalse(ScheduleRows.isUnscheduledLearned(state = 0, dueAt = 0L))
    }

    @Test fun normalRowsPassThroughUntouched() {
        assertEquals(12345L, ScheduleRows.repairedDueAt(state = 2, dueAt = 12345L, lastReviewAt = 999L, now = 7777L))
        assertEquals(0L, ScheduleRows.repairedDueAt(state = 0, dueAt = 0L, lastReviewAt = 999L, now = 7777L))
        assertEquals(-1L, ScheduleRows.repairedDueAt(state = 0, dueAt = -1L, lastReviewAt = 0L, now = 7777L))
    }

    @Test fun repairPrefersTheLastReviewMomentOverNow() {
        // 上次复习时刻已经是过去，补上它就等于「早该复习了」，不会凭空推远排期。
        assertEquals(5000L, ScheduleRows.repairedDueAt(state = 2, dueAt = 0L, lastReviewAt = 5000L, now = 9000L))
    }

    @Test fun repairFallsBackToTheImportMomentWhenNothingIsKnown() {
        assertEquals(9000L, ScheduleRows.repairedDueAt(state = 2, dueAt = 0L, lastReviewAt = 0L, now = 9000L))
        assertEquals(9000L, ScheduleRows.repairedDueAt(state = 2, dueAt = -1L, lastReviewAt = -2L, now = 9000L))
    }

    /** 修补后必然满足「state>0 ⇒ due_at>0」，两处读数才有同一份账。 */
    @Test fun repairedRowNeverStaysUnscheduled() {
        listOf(0L, -1L, Long.MIN_VALUE).forEach { due ->
            val repaired = ScheduleRows.repairedDueAt(state = 2, dueAt = due, lastReviewAt = 0L, now = 9000L)
            assertFalse(ScheduleRows.isUnscheduledLearned(2, repaired))
            assertTrue(repaired > 0L)
        }
    }
}
