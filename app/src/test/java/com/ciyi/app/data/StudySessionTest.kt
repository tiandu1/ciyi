package com.ciyi.app.data

import com.ciyi.app.core.CardFlow
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StudySessionTest {
    private val cards = listOf(
        StudySession.Card("w1", 1, 2, false, 0, false, CardFlow.Draft(true, 1)),
        StudySession.Card("p1-0", 1, 2, true, 123, true, CardFlow.Draft(false, 5))
    )

    @Test fun backtrackingPreservesDistinctEventsAndDraftsForSameWord() {
        val s = StudySession("stable-session", 0, 80, 1, true, cards)
        val restored = StudySession.decode(s.encode())
        assertEquals(s, restored)
        assertNotEquals(restored.cards[0].uid, restored.cards[1].uid)
        assertEquals("stable-session/w1", "${restored.key}/${restored.cards[0].uid}")
    }

    @Test fun terminalAndEmptyPositionsRoundTrip() {
        val completed = StudySession("s", 2, 80, 1, false, cards)
        assertEquals(completed, StudySession.decode(completed.encode()))
        val empty = StudySession("empty", 0, 0, 0, false, emptyList())
        assertEquals(empty, StudySession.decode(empty.encode()))
    }

    @Test fun durationsRoundTripWithoutCapping() {
        listOf(null, 0L, 1234L, 240001L, Long.MAX_VALUE).forEach { durationMs ->
            val s = StudySession("s", 0, 0, 0, false, cards.map { it.copy(durationMs = durationMs) })
            val encoded = s.encode()
            val row = JSONObject(encoded).getJSONArray("cards").getJSONObject(0)
            assertTrue(row.has("durationMs"))
            if (durationMs == null) assertTrue(row.isNull("durationMs"))
            assertEquals(s, StudySession.decode(encoded))
        }
    }

    @Test fun olderSessionsWithoutDurationsDecodeAsNull() {
        val s = StudySession("s", 0, 0, 0, false, cards)
        val json = JSONObject(s.encode())
        val rows = json.getJSONArray("cards")
        for (i in 0 until rows.length()) rows.getJSONObject(i).remove("durationMs")
        val restored = StudySession.decode(json.toString())
        assertEquals(s, restored)
        restored.cards.forEach { assertNull(it.durationMs) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun negativeDurationIsRejected() {
        StudySession.decode(StudySession("s", 0, 0, 0, false,
            listOf(cards[0].copy(durationMs = -1L))).encode())
    }

    @Test(expected = IllegalArgumentException::class)
    fun duplicateCardIdentityIsRejected() {
        StudySession.decode(StudySession("s", 0, 0, 0, false, listOf(cards[0], cards[0])).encode())
    }

    @Test(expected = IllegalArgumentException::class)
    fun cursorOutsideQueueIsRejected() {
        StudySession.decode(StudySession("s", 3, 0, 0, false, cards).encode())
    }
}
