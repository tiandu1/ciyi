package com.ciyi.app.data

import com.ciyi.app.core.Sm2
import org.junit.Assert.*
import org.junit.Test

class ReviewHistoryTest {
    private fun event(id: Long, grade: Int = Sm2.GRADE_GOOD,
                      kind: ReviewHistory.Kind = ReviewHistory.Kind.REVIEW, fsrs: Boolean = false) =
        ReviewHistory.Event(id, "session/$id", 7, 2, kind, grade, 1_700_000_000_000L + id * Sm2.MS_DAY,
            fsrs, if (kind == ReviewHistory.Kind.REVIEW) id else null, null, null)

    @Test fun correctionReplaysLaterSameWordWithoutChangingIdentityOrTime() {
        val original = ReviewHistory.replay(listOf(event(1), event(2), event(3)))
        val corrected = ReviewHistory.replay(listOf(original[0].copy(grade = Sm2.GRADE_AGAIN)) + original.drop(1))
        assertEquals(original.map { Triple(it.id, it.logId, it.at) }, corrected.map { Triple(it.id, it.logId, it.at) })
        assertEquals(3, corrected.size)
        assertEquals(corrected[0].after, corrected[1].before)
        assertEquals(corrected[1].after, corrected[2].before)
        assertNotEquals(original.last().after, corrected.last().after)
        val oldUndoAndMark = ReviewHistory.schedule(original[0].before, Sm2.GRADE_AGAIN, event(8).at, false)
        assertNotEquals(oldUndoAndMark, corrected.last().after)
        assertEquals(event(3).at, corrected.last().after!!.lastReviewAt)
    }

    @Test fun undoOldEventKeepsAndRecalculatesLaterEvents() {
        val original = ReviewHistory.replay(listOf(event(1), event(2), event(3)))
        val undone = ReviewHistory.replay(listOf(original[0].copy(revoked = true)) + original.drop(1))
        val expected = ReviewHistory.replay(listOf(event(2), event(3))).last().after
        assertEquals(expected, undone.last().after)
        assertNull(undone.first().after)
        assertEquals(2, undone.count { !it.revoked })
    }

    @Test fun resetBoundaryPreventsOldCorrectionResurrectingProgress() {
        val reset = event(2, kind = ReviewHistory.Kind.RESET)
        val original = ReviewHistory.replay(listOf(event(1), reset, event(3)))
        val changed = ReviewHistory.replay(listOf(original[0].copy(grade = 1)) + original.drop(1))
        assertEquals(original.last().after, changed.last().after)
        assertNull(changed[1].after)
        assertNull(ReviewHistory.replay(listOf(event(1), reset)).last().after)
    }

    @Test fun replayIncludesAlgorithmSwitchInBothDirections() {
        val timeline = listOf(event(1), event(2, kind = ReviewHistory.Kind.SWITCH, fsrs = true),
            event(3, fsrs = true), event(4, kind = ReviewHistory.Kind.SWITCH), event(5))
        val original = ReviewHistory.replay(timeline)
        val changed = ReviewHistory.replay(listOf(original.first().copy(grade = 1)) + original.drop(1))
        var state: ProgressSnapshot? = ReviewHistory.schedule(null, 1, event(1).at, false)
        state = ReviewHistory.switch(state!!, true)
        state = ReviewHistory.schedule(state, 5, event(3).at, true)
        state = ReviewHistory.switch(state, false)
        state = ReviewHistory.schedule(state, 5, event(5).at, false)
        assertEquals(state, changed.last().after)
        assertTrue(changed[2].after!!.fsrsStability > 0)
        assertEquals(original.map { it.useFsrs }, changed.map { it.useFsrs })
    }

    @Test fun practiceNeverChangesEitherAlgorithmOrDueDate() {
        for (fsrs in listOf(false, true)) {
            val initial = ReviewHistory.schedule(null, 5, event(1).at, fsrs)
            val practice = event(2, 1, ReviewHistory.Kind.PRACTICE, fsrs).copy(before = initial)
            assertEquals(initial, ReviewHistory.replay(listOf(practice)).single().after)
            assertEquals(initial, ReviewHistory.replay(listOf(practice.copy(grade = 3))).single().after)
            assertEquals(initial, ReviewHistory.replay(listOf(practice.copy(revoked = true))).single().after)
        }
    }

    @Test fun importedBaselineIsNotOverwrittenByEarlierCorrections() {
        val incoming = ReviewHistory.schedule(null, 1, event(8).at, true)
        val baseline = event(2, kind = ReviewHistory.Kind.BASELINE).copy(after = incoming)
        val timeline = ReviewHistory.replay(listOf(event(1), baseline, event(3, fsrs = true)))
        val corrected = ReviewHistory.replay(listOf(timeline[0].copy(grade = 1)) + timeline.drop(1))
        assertEquals(timeline.last().after, corrected.last().after)
    }

    @Test fun softenSurvivesReplayAndRetainsItsOriginalTime() {
        val original = ReviewHistory.replay(listOf(event(1), event(2, kind = ReviewHistory.Kind.SOFTEN)))
        val replayed = ReviewHistory.replay(listOf(original[0].copy(grade = 1), original[1]))
        assertEquals(event(2).at, replayed.last().after!!.dueAt)
        assertEquals(0, replayed.last().after!!.lapses)
        assertEquals(1, replayed.last().after!!.intervalDays)
    }

    @Test fun snapshotsRoundTripIncludingNullAndFsrsMirrors() {
        assertNull(ReviewHistory.decode(ReviewHistory.encode(null)))
        val s = ReviewHistory.replay(listOf(event(1), event(2, kind = ReviewHistory.Kind.SWITCH, fsrs = true),
            event(3, fsrs = true))).last().after
        assertEquals(s, ReviewHistory.decode(ReviewHistory.encode(s)))
    }
}
