package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatPlanTest {

    @Test
    fun shouldInsert_onlyWhenNewlyBad() {
        assertTrue(RepeatPlan.shouldInsert(null, Sm2.GRADE_AGAIN))
        assertTrue(RepeatPlan.shouldInsert(null, Sm2.GRADE_HARD))
        assertTrue(RepeatPlan.shouldInsert(Sm2.GRADE_GOOD, Sm2.GRADE_AGAIN))
        assertFalse(RepeatPlan.shouldInsert(null, Sm2.GRADE_GOOD))
        assertFalse(RepeatPlan.shouldInsert(Sm2.GRADE_AGAIN, Sm2.GRADE_AGAIN))
        assertFalse(RepeatPlan.shouldInsert(Sm2.GRADE_HARD, Sm2.GRADE_HARD))
        assertFalse(RepeatPlan.shouldInsert(Sm2.GRADE_AGAIN, Sm2.GRADE_GOOD))
    }

    @Test
    fun shouldRemove_onlyWhenCorrectedToGood() {
        assertTrue(RepeatPlan.shouldRemove(Sm2.GRADE_AGAIN, Sm2.GRADE_GOOD))
        assertTrue(RepeatPlan.shouldRemove(Sm2.GRADE_HARD, Sm2.GRADE_GOOD))
        assertFalse(RepeatPlan.shouldRemove(null, Sm2.GRADE_GOOD))
        assertFalse(RepeatPlan.shouldRemove(Sm2.GRADE_GOOD, Sm2.GRADE_GOOD))
        assertFalse(RepeatPlan.shouldRemove(Sm2.GRADE_AGAIN, Sm2.GRADE_AGAIN))
    }

    @Test
    fun reinsertAfter_againThree_hardEight() {
        assertEquals(3, Sm2.reinsertAfter(Sm2.GRADE_AGAIN))
        assertEquals(8, Sm2.reinsertAfter(Sm2.GRADE_HARD))
    }

    @Test
    fun insertIndex_usesMaxOfIndexAndPage_plusDelay() {
        assertEquals(8, RepeatPlan.insertIndex(2, 5, 20, Sm2.GRADE_AGAIN))
        assertEquals(13, RepeatPlan.insertIndex(2, 5, 20, Sm2.GRADE_HARD))
        assertEquals(10, RepeatPlan.insertIndex(7, 5, 20, Sm2.GRADE_AGAIN))
    }

    @Test
    fun insertIndex_clampsToQueueSize() {
        assertEquals(20, RepeatPlan.insertIndex(18, 18, 20, Sm2.GRADE_AGAIN))
        assertEquals(20, RepeatPlan.insertIndex(19, 19, 20, Sm2.GRADE_HARD))
        assertEquals(0, RepeatPlan.insertIndex(0, 0, 0, Sm2.GRADE_AGAIN))
    }

    @Test
    fun insertIndex_nullWhenCardNotInQueue() {
        assertNull(RepeatPlan.insertIndex(-1, 5, 20, Sm2.GRADE_AGAIN))
    }

    @Test
    fun staleIndices_onlyAfterCurrentPage_unsubmitted_prefixMatch() {
        val uids = listOf("w1", "p9-0", "p9-1", "p9-2", "w2", "p8-0")
        val submitted = setOf("p9-1")
        assertEquals(listOf(3), RepeatPlan.staleIndices(uids, "p9-", 1, submitted))
    }

    @Test
    fun staleIndices_excludesAtOrBeforeCurrentPage() {
        val uids = listOf("p9-0", "p9-1", "p9-2")
        assertEquals(listOf(2), RepeatPlan.staleIndices(uids, "p9-", 1, emptySet()))
        assertEquals(emptyList<Int>(), RepeatPlan.staleIndices(uids, "p9-", 2, emptySet()))
    }

    @Test
    fun staleIndices_emptyWhenNoPrefixMatch() {
        assertEquals(emptyList<Int>(), RepeatPlan.staleIndices(listOf("w1", "w2"), "p9-", 0, emptySet()))
    }
}