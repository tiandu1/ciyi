package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 撤销该做什么：最近一次动作是改判就只回档，否则整条撤销。 */
class UndoPlanTest {

    @Test fun noCorrectionTrail_revokesTheWholeRecord() {
        val step = UndoPlan.step(null)
        assertNull(step.restoredGrade)
        assertTrue(step.revokedAfter)
    }

    @Test fun correctionTrail_restoresPreviousGradeAndKeepsTheRecordValid() {
        val step = UndoPlan.step(UndoPlan.Correction(Sm2.GRADE_GOOD, false))
        assertEquals(Sm2.GRADE_GOOD, step.restoredGrade)
        assertFalse(step.revokedAfter)
    }

    @Test fun correctingARevokedRecord_undoesBackToRevoked() {
        // 把已撤销的记录改判回来，撤销就该再把它放回「已撤销」，而不是删掉那次原始评分。
        val step = UndoPlan.step(UndoPlan.Correction(Sm2.GRADE_AGAIN, true))
        assertEquals(Sm2.GRADE_AGAIN, step.restoredGrade)
        assertTrue(step.revokedAfter)
    }

    @Test fun gradesRoundTripThroughEveryPreset() {
        listOf(Sm2.GRADE_AGAIN, Sm2.GRADE_HARD, Sm2.GRADE_GOOD).forEach { grade ->
            assertEquals(grade, UndoPlan.step(UndoPlan.Correction(grade, false)).restoredGrade)
        }
    }
}
