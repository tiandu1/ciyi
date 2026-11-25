package com.ciyi.app.data

import com.ciyi.app.core.CardFlow
import org.junit.Assert.*
import org.junit.Test

class ResumeSummaryTest {

    private fun feed(key: String, cards: List<StudySession.Card>) =
        StudySession(key, 0, 0, 0, false, cards).encode()

    private fun card(uid: String, grade: Int = CardFlow.NO_GRADE, durationMs: Long? = null) =
        StudySession.Card(uid, 10L + uid.hashCode().toLong(), 2L, false, 0L, false,
            CardFlow.Draft(grade != CardFlow.NO_GRADE, grade), durationMs)

    @Test fun feedRowCountsCardsGradesAndDurations() {
        val rows = listOf("7/-1/false/false/false/REVIEW_RECOMMENDED/false" to
            feed("s1", listOf(card("w1", grade = 2, durationMs = 1200L), card("w2", durationMs = 300L), card("w3"))))
        val r = ResumeSummary.of(rows)
        assertEquals(1, r.sessions)
        assertEquals(3, r.feedCards)
        assertEquals(1, r.stagedGrades)
        assertEquals(0, r.spellWords)
        assertEquals(1500L, r.millis)
        assertFalse(r.none)
    }

    @Test fun spellingRowCountsWordsPendingInputAndElapsed() {
        val state = SpellingState("k", listOf(11L to 2L, 12L to 2L, 13L to 2L), index = 2,
            input = "exc", errors = setOf(11L), elapsedMs = 4200L)
        val r = ResumeSummary.of(listOf("spell/2/-1/false/true" to state.encode()))
        assertEquals(1, r.sessions)
        assertEquals(0, r.feedCards)
        assertEquals(3, r.spellWords)
        assertEquals(1, r.pendingInputs)
        assertEquals(4200L, r.millis)
    }

    @Test fun bothKindsAggregateIndependently() {
        val rows = listOf(
            "7/-1/false/false/false/REVIEW_RECOMMENDED/false" to feed("s1", listOf(card("w1", 1, 60_000L))),
            "8/-1/false/false/false/REVIEW_RECOMMENDED/false" to feed("s2", listOf(card("w9", durationMs = 5L))),
            "spell/7/-1/false/true" to SpellingState("k", listOf(21L to 7L), index = 0).encode()
        )
        val r = ResumeSummary.of(rows)
        assertEquals(3, r.sessions)
        assertEquals(2, r.feedCards)
        assertEquals(1, r.stagedGrades)
        assertEquals(60_005L, r.millis)
        assertEquals(1, r.spellWords)
        assertEquals(0, r.pendingInputs)
    }

    @Test fun noRowsMeansNothingToDiscard() {
        val r = ResumeSummary.of(emptyList())
        assertEquals(0, r.sessions)
        assertTrue(r.none)
        assertEquals(0L, r.millis)
    }

    @Test fun emptyQueuesAreNotCountedAsUnfinishedSessions() {
        val rows = listOf(
            "7/-1/false/false/false/REVIEW_RECOMMENDED/false" to feed("s1", emptyList()),
            "spell/7/-1/false/true" to SpellingState("k", emptyList()).encode()
        )
        val r = ResumeSummary.of(rows)
        assertEquals(0, r.sessions)
        assertTrue(r.none)
    }

    @Test fun undecodableRowsAreSkippedWithoutThrowing() {
        val rows = listOf(
            "7/-1/false/false/false/REVIEW_RECOMMENDED/false" to "{not json",
            "8/-1/false/false/false/REVIEW_RECOMMENDED/false" to feed("s2", listOf(card("w5", 3, 10L)))
        )
        val r = ResumeSummary.of(rows)
        assertEquals(1, r.sessions)
        assertEquals(1, r.feedCards)
        assertEquals(10L, r.millis)
    }

    @Test fun nullDurationsContributeNothingButStillCountTheCard() {
        val r = ResumeSummary.of(listOf("7/-1/false/false/false/REVIEW_RECOMMENDED/false" to
            feed("s1", listOf(card("w1"), card("w2", durationMs = 0L)))))
        assertEquals(2, r.feedCards)
        assertEquals(0, r.stagedGrades)
        assertEquals(0L, r.millis)
    }
}
