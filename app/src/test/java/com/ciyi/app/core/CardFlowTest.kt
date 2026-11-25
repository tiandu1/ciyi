package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFlowTest {

    @Test
    fun defaultGradeIsGood() {
        assertEquals(Sm2.GRADE_GOOD, CardFlow.effectiveGrade(null))
        assertEquals(Sm2.GRADE_GOOD, CardFlow.effectiveGrade(CardFlow.Draft(back = true)))
        assertEquals(Sm2.GRADE_AGAIN, CardFlow.effectiveGrade(CardFlow.Draft(grade = Sm2.GRADE_AGAIN)))
    }

    @Test
    fun onlyForwardPagesSubmit() {
        assertEquals(0 until 1, CardFlow.indicesToSubmit(0, 1))
        assertEquals(2 until 5, CardFlow.indicesToSubmit(2, 5))
        assertTrue(CardFlow.indicesToSubmit(3, 2).isEmpty())
        assertTrue(CardFlow.indicesToSubmit(3, 3).isEmpty())
    }

    @Test
    fun terminalPageLetsTheLastAndOnlyCardLeave() {
        assertEquals(0, CardFlow.pageCount(0))
        assertEquals(2, CardFlow.pageCount(1))
        assertTrue(CardFlow.isValidPage(1, 1))
        assertTrue(!CardFlow.isValidPage(2, 1))
        assertEquals(listOf(0), CardFlow.indicesToSubmit(0, 1).toList())
        assertEquals(listOf(3), CardFlow.indicesToSubmit(3, 4).toList())
        assertTrue(CardFlow.indicesToSubmit(4, 3).isEmpty())
    }

    @Test
    fun freshCardIsMarkedWithDraftOrDefault() {
        assertEquals(CardFlow.Action.Mark(Sm2.GRADE_GOOD), CardFlow.decide(null, null, null))
        assertEquals(
            CardFlow.Action.Mark(Sm2.GRADE_HARD),
            CardFlow.decide(CardFlow.Draft(back = true, grade = Sm2.GRADE_HARD), null, null)
        )
    }

    @Test
    fun revisitingWithoutChangeDoesNotRecordAgain() {
        assertEquals(
            CardFlow.Action.None,
            CardFlow.decide(CardFlow.Draft(grade = Sm2.GRADE_GOOD), Sm2.GRADE_GOOD, 7L)
        )
        assertEquals(CardFlow.Action.None, CardFlow.decide(null, Sm2.GRADE_GOOD, 7L))
    }

    @Test
    fun changedGradeAmendsPreviousRecord() {
        assertEquals(
            CardFlow.Action.Amend(7L, Sm2.GRADE_AGAIN),
            CardFlow.decide(CardFlow.Draft(grade = Sm2.GRADE_AGAIN), Sm2.GRADE_GOOD, 7L)
        )
    }

    @Test
    fun resumeRoundTrip() {
        val r = CardFlow.Resume(wordId = 42, review = true, back = true, grade = Sm2.GRADE_HARD)
        assertEquals(r, CardFlow.Resume.decode(r.encode()))
        assertNull(CardFlow.Resume.decode(null))
        assertNull(CardFlow.Resume.decode(""))
        assertNull(CardFlow.Resume.decode("{bad"))
        assertNull(CardFlow.Resume.decode("""{"word":0}"""))
        val legacy = CardFlow.Resume.decode("""{"word":5}""")
        assertEquals(CardFlow.Resume(5, review = false, back = false, grade = CardFlow.NO_GRADE), legacy)
    }
}
