package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 「按分钟」重现的纯决策：FSRS 默认 learning 步长 1/10 分钟，熟词不重现。 */
class TimedRepeatTest {

    private val base = 1_000_000L

    private fun pending(uid: String, wordId: Long, dueIn: Long) =
        TimedRepeat.Pending(uid, wordId, base + dueIn)

    @Test fun gradesMapToFsrsDefaultLearningSteps() {
        assertEquals(1, TimedRepeat.minutesFor(Sm2.GRADE_AGAIN))
        assertEquals(10, TimedRepeat.minutesFor(Sm2.GRADE_HARD))
        assertNull(TimedRepeat.minutesFor(Sm2.GRADE_GOOD))
    }

    @Test fun scheduleUsesMonotonicDeadlineAndSkipsGood() {
        val again = TimedRepeat.schedule(base, Sm2.GRADE_AGAIN, "u1", 7L)
        assertEquals(base + TimedRepeat.MINUTE_MILLIS, again?.dueAtElapsed)
        assertEquals("u1", again?.uid)
        val hard = TimedRepeat.schedule(base, Sm2.GRADE_HARD, "u2", 8L)
        assertEquals(base + 10 * TimedRepeat.MINUTE_MILLIS, hard?.dueAtElapsed)
        assertNull(TimedRepeat.schedule(base, Sm2.GRADE_GOOD, "u3", 9L))
    }

    @Test fun dueIsInclusiveAndOrderedAndNotYetStaysOut() {
        val list = listOf(pending("b", 2, 120_000), pending("a", 1, 60_000), pending("c", 3, 600_000))
        val due = TimedRepeat.due(list, base + 60_000)
        assertEquals(listOf("a"), due.map { it.uid })
        assertEquals(listOf("a", "b"), TimedRepeat.due(list, base + 120_000).map { it.uid })
        assertTrue(TimedRepeat.due(list, base + 59_999).isEmpty())
    }

    @Test fun remainingDropsExactlyTheFlushedOnes() {
        val list = listOf(pending("a", 1, 60_000), pending("b", 2, 120_000))
        val due = TimedRepeat.due(list, base + 60_000)
        assertEquals(listOf("b"), TimedRepeat.remaining(list, due).map { it.uid })
        assertEquals(listOf<String>(), TimedRepeat.remaining(list, list))
    }

    @Test fun cancellingForOneWordLeavesOthersPending() {
        val list = listOf(pending("a", 1, 60_000), pending("b", 2, 120_000), pending("c", 1, 180_000))
        assertEquals(listOf("b"), TimedRepeat.cancelFor(list, 1L).map { it.uid })
        assertEquals("没有该词时原样保留", 3, TimedRepeat.cancelFor(list, 99L).size)
    }
}
