package com.ciyi.app.data

import org.junit.Assert.*
import org.junit.Test

class SpellingStateTest {
    private val words = (1L..12L).map { it to 2L }

    @Test fun correctAnswerKeepsOriginalAttemptIdentity() {
        val state = SpellingState("session", words, input = " Word ")
        assertEquals("session/0/0", state.attemptKey)
        val checked = state.answer("word", false, 400)
        assertTrue(checked.correct)
        assertEquals("session/0/1", checked.attemptKey)
        assertEquals(400L, checked.elapsedMs)
        val next = checked.advance(true)
        assertEquals(1, next.index)
        assertEquals("", next.input)
        assertEquals(0L, next.elapsedMs)
        assertFalse(next.summary)
    }

    @Test fun retryDoesNotRewriteFirstAttemptScore() {
        val wrong = SpellingState("session", words, input = "wrod").answer("word", false, 200)
        assertThrows(IllegalStateException::class.java) { wrong.advance(true) }
        val edited = wrong.editInput("word")
        assertEquals(0L, edited.elapsedMs)
        assertFalse(edited.checked)
        assertEquals(wrong.attemptKey, edited.attemptKey)
        assertEquals(wrong.errors, edited.errors)
        assertEquals(350L, edited.copy(elapsedMs = 350).editInput("word ").elapsedMs)
        val answered = edited.answer("word", false, 700)
        assertEquals(700L, answered.elapsedMs)
        val retry = answered.advance(true)
        assertEquals(setOf(1L), retry.errors)
        assertEquals(0, retry.blockCorrect)
        assertEquals(1, retry.index)
    }

    @Test fun revealCountsAsErrorEvenWithCorrectText() {
        val state = SpellingState("session", words, input = "word").answer("word", true, 5)
        assertFalse(state.correct)
        assertTrue(state.revealed)
        assertEquals(setOf(1L), state.errors)
        assertEquals(1, state.advance(false).index)
    }

    @Test fun previewDoesNotSubmitAndSurvivesDraftRestore() {
        val draft = SpellingState("session", words, input = "wo", elapsedMs = 200)
        val preview = draft.previewAnswer()
        assertEquals(draft.copy(revealed = true), preview)
        assertEquals(draft.attemptKey, preview.attemptKey)
        assertTrue(preview.errors.isEmpty())
        assertFalse(preview.checked)
        val restored = SpellingState.decode(preview.encode()).editInput("word")
        assertTrue(restored.revealed)
        val answered = restored.answer("word", false, 400)
        assertFalse(answered.correct)
        assertTrue(answered.revealed)
        assertEquals(setOf(1L), answered.errors)
        assertEquals(1, answered.attempt)
        val retry = answered.editInput("word").answer("word", false, 500)
        assertTrue(retry.correct)
        assertFalse(retry.revealed)
        assertEquals(setOf(1L), retry.errors)
    }

    @Test fun previewLeavesCheckedSummaryAndEmptyStatesUnchanged() {
        val checked = SpellingState("s", words, input = "word").answer("word", false, 1)
        assertEquals(checked, checked.previewAnswer())
        val summary = checked.copy(index = 10, summary = true)
        assertEquals(summary, summary.previewAnswer())
        val empty = SpellingState("s", emptyList())
        assertEquals(empty, empty.previewAnswer())
    }

    @Test fun summaryEveryTenAndPartialLastGroup() {
        var state = SpellingState("session", words)
        repeat(10) { state = state.copy(input = "a").answer("a", false, 1).advance(true) }
        assertTrue(state.summary)
        assertEquals(10, state.blockWords.size)
        assertEquals(10, state.blockCorrect)
        assertThrows(IllegalStateException::class.java) { state.answer("a", false, 1) }
        state = state.copy(summary = false)
        repeat(2) { state = state.copy(input = "x").answer("a", false, 2).advance(false) }
        assertTrue(state.summary)
        assertEquals(2, state.blockWords.size)
        assertEquals(0, state.blockCorrect)
        assertEquals(listOf(11L, 12L), state.blockWords.map { it.first })
    }

    @Test fun draftCheckedAndSummarySurviveRoundTrip() {
        val draft = SpellingState("session", words, index = 3, input = "hal", elapsedMs = 123)
        assertEquals(draft, SpellingState.decode(draft.encode()))
        val wrong = draft.answer("half", true, 456)
        assertEquals(wrong, SpellingState.decode(wrong.encode()))
        val summary = SpellingState("session", words, index = 10, summary = true, errors = setOf(2, 4))
        assertEquals(summary, SpellingState.decode(summary.encode()))
    }

    @Test fun emptyQueueCannotSubmitOrAdvance() {
        val empty = SpellingState("session", emptyList())
        assertEquals(empty, SpellingState.decode(empty.encode()))
        assertTrue(empty.blockWords.isEmpty())
        assertThrows(IllegalStateException::class.java) { empty.answer("word", false, 0) }
        assertThrows(IllegalStateException::class.java) { empty.advance(false) }
    }

    @Test fun duplicateWordAndInvalidCursorAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            SpellingState.decode(SpellingState("s", listOf(1L to 2L, 1L to 3L)).encode())
        }
        assertThrows(IllegalArgumentException::class.java) {
            SpellingState.decode(SpellingState("s", words, index = 50).encode())
        }
    }
}
