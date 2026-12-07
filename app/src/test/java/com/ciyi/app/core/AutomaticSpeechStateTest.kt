package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutomaticSpeechStateTest {
    @Test fun enqueueDoesNotCompleteUntilTheEngineReportsDone() {
        val initial = AutomaticSpeechState()
        assertTrue(initial.canSpeak("card-a"))
        val pending = initial.enqueued("card-a", "utterance-1")
        assertFalse(pending.canSpeak("card-a"))
        assertEquals(pending, pending.enqueued("card-a", "utterance-duplicate"))
        assertEquals(pending, pending.finished("stale-utterance", AutomaticSpeechOutcome.COMPLETED))
        val completed = pending.finished("utterance-1", AutomaticSpeechOutcome.COMPLETED)
        assertFalse(completed.canSpeak("card-a"))
        assertEquals(completed, completed.finished("utterance-1", AutomaticSpeechOutcome.FAILED))
    }

    @Test fun failureRetriesOnceAndThenStops() {
        val pending = AutomaticSpeechState().enqueued("card-a", "utterance-1")
        val retryable = pending.finished("utterance-1", AutomaticSpeechOutcome.FAILED)
        assertTrue(retryable.canSpeak("card-a"))
        val retry = retryable.enqueued("card-a", "utterance-2")
        assertFalse(retry.canSpeak("card-a"))
        val exhausted = retry.finished("utterance-2", AutomaticSpeechOutcome.FAILED)
        assertFalse(exhausted.canSpeak("card-a"))
        assertFalse(exhausted.enqueued("card-a", "utterance-3").canSpeak("card-a"))
    }

    @Test fun synchronousRejectionUsesTheSameBoundedRetryBudget() {
        val retryable = AutomaticSpeechState().rejected("card-a")
        assertTrue(retryable.canSpeak("card-a"))
        val exhausted = retryable.rejected("card-a")
        assertFalse(exhausted.canSpeak("card-a"))
        assertEquals(exhausted, exhausted.rejected("card-a"))
    }

    @Test fun interruptedSpeechNeverRetriesAutomatically() {
        val interrupted = AutomaticSpeechState()
            .enqueued("card-a", "utterance-1")
            .finished("utterance-1", AutomaticSpeechOutcome.INTERRUPTED)
        assertFalse(interrupted.canSpeak("card-a"))
        assertFalse(interrupted.finished("utterance-1", AutomaticSpeechOutcome.FAILED).canSpeak("card-a"))
    }

    @Test fun retryBudgetAndCompletionAreIndependentPerCard() {
        val firstCompleted = AutomaticSpeechState()
            .enqueued("card-a", "utterance-a")
            .finished("utterance-a", AutomaticSpeechOutcome.COMPLETED)
        assertTrue(firstCompleted.canSpeak("card-b"))
        val firstFailed = firstCompleted.enqueued("card-b", "utterance-b1")
            .finished("utterance-b1", AutomaticSpeechOutcome.FAILED)
        assertTrue(firstFailed.canSpeak("card-b"))
        assertFalse(firstFailed.canSpeak("card-a"))
    }

    @Test fun rebuildingTheFeedStartsANewSpeechSession() {
        val exhausted = AutomaticSpeechState()
            .enqueued("card-a", "utterance-1")
            .finished("utterance-1", AutomaticSpeechOutcome.FAILED)
            .enqueued("card-a", "utterance-2")
            .finished("utterance-2", AutomaticSpeechOutcome.FAILED)
        assertFalse(exhausted.canSpeak("card-a"))
        assertTrue(exhausted.clear().canSpeak("card-a"))
    }
}
