package com.ciyi.app.ui

import com.ciyi.app.core.QuizMode
import com.ciyi.app.core.QuizPrompt
import com.ciyi.app.core.QuizRecall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallQuizStateTest {
    @Test
    fun blankSearchDoesNotLoadAndClearsPreviousCandidates() = withQuizScope { scope ->
        var calls = 0
        val result = listOf(prompt(1))
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            result
        }
        assertClosed(state)

        for (blank in listOf("", " ", "\t\r\n", "\u3000\u00a0")) {
            state.search(blank)
            awaitLoadJobs(scope)
            assertEquals(blank, state.query)
            assertFalse(state.loading)
            assertTrue(state.candidates.isEmpty())
            assertNull(state.error)
            assertEquals(0, calls)
        }

        state.search("word")
        awaitLoadJobs(scope)
        assertEquals(result, state.candidates)
        state.toggle(result.single())

        state.search(" \t ")
        assertTrue(state.candidates.isEmpty())
        assertFalse(state.loading)
        awaitLoadJobs(scope)
        assertEquals(1, calls)
        assertEquals(result, state.selected)
        assertNull(state.error)
        assertNull(state.round)
    }

    @Test
    fun searchPassesAtMostOneHundredCharactersToLoader() = withQuizScope { scope ->
        val requests = mutableListOf<Pair<String, Long?>>()
        val result = listOf(prompt(1))
        val state = RecallQuizState(scope) { query, folder ->
            requests.add(query to folder)
            result
        }
        val hundred = "ab".repeat(50)

        for (input in listOf(hundred, hundred + "must-not-reach-loader")) {
            state.search(input)
            assertEquals(hundred, state.query)
            assertEquals(100, state.query.length)
            assertTrue(state.loading)
            assertTrue(state.candidates.isEmpty())
            awaitLoadJobs(scope)
            assertEquals(hundred to null, requests.last())
            assertEquals(result, state.candidates)
            assertFalse(state.loading)
            assertNull(state.error)
        }
        assertEquals(2, requests.size)
    }

    @Test
    fun rapidSearchesOnlyLoadAndPublishLastQuery() = withQuizScope { scope ->
        val requests = mutableListOf<Pair<String, Long?>>()
        val latest = listOf(prompt(3))
        val state = RecallQuizState(scope) { query, folder ->
            requests.add(query to folder)
            if (query == "latest") latest else listOf(prompt(1))
        }

        // No suspension between keystrokes: all requests are inside the debounce window.
        state.search("first")
        state.search("second")
        state.search("latest")
        assertEquals("latest", state.query)
        assertTrue(state.loading)
        assertTrue(requests.isEmpty())
        awaitLoadJobs(scope)

        assertEquals(listOf("latest" to null), requests)
        assertEquals(latest, state.candidates)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun newSearchCancelsEnteredSlowLoadAndKeepsLatestLoading() = withQuizScope { scope ->
        val old = PendingLoad()
        val latest = PendingLoad()
        val requests = mutableListOf<String>()
        val state = RecallQuizState(scope) { query, _ ->
            requests.add(query)
            if (query == "old") old.load() else latest.load()
        }

        state.search("old")
        old.entered.await()
        val oldJob = scope.coroutineContext[Job]!!.children.single()
        assertTrue(state.loading)

        state.search("latest")
        assertTrue(state.candidates.isEmpty())
        assertCancelled(old, oldJob)
        // The old job's finally block must not stop the new request's loading indicator.
        assertTrue(state.loading)
        assertNull(state.error)
        latest.entered.await()
        assertTrue(state.candidates.isEmpty())

        val expected = listOf(prompt(2))
        latest.reply.complete(expected)
        awaitLoadJobs(scope)
        // Release the old reply only AFTER proving controller-driven cancellation.
        old.reply.complete(listOf(prompt(1)))
        awaitLoadJobs(scope)

        assertEquals(listOf("old", "latest"), requests)
        assertEquals("latest", state.query)
        assertEquals(expected, state.candidates)
        assertFalse(old.returned)
        assertTrue(latest.returned)
        assertFalse(state.loading)
        assertNull(state.error)
        assertNull(state.round)
    }

    @Test
    fun sameRequestRefreshKeepsLoadingUntilNewestLoadFinishes() = withQuizScope { scope ->
        val old = PendingLoad()
        val latest = PendingLoad()
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            if (++calls == 1) old.load() else latest.load()
        }
        state.search("same")
        old.entered.await()
        val oldJob = scope.coroutineContext[Job]!!.children.single()
        state.refresh()
        assertCancelled(old, oldJob)
        assertTrue(state.loading)
        latest.entered.await()
        assertTrue(state.loading)
        latest.reply.complete(listOf(prompt(2)))
        awaitLoadJobs(scope)
        assertEquals(listOf(prompt(2)), state.candidates)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun blankSearchCancelsEnteredLoadWithoutError() = withQuizScope { scope ->
        val pending = PendingLoad()
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            pending.load()
        }
        val selected = prompt(1)
        state.toggle(selected)
        state.search("pending")
        pending.entered.await()
        val loadJob = scope.coroutineContext[Job]!!.children.single()

        state.search(" \t ")
        assertFalse(state.loading)
        assertTrue(state.candidates.isEmpty())
        assertCancelled(pending, loadJob)
        pending.reply.complete(listOf(prompt(2)))
        awaitLoadJobs(scope)

        assertEquals(1, calls)
        assertEquals(" \t ", state.query)
        assertNull(state.folderId)
        assertEquals(listOf(selected), state.selected)
        assertTrue(state.candidates.isEmpty())
        assertNull(state.round)
        assertFalse(state.loading)
        assertNull(state.error)
        assertFalse(pending.returned)
    }

    @Test
    fun loaderErrorIsClearedByRefreshAndSameRequestCanSucceed() = withQuizScope { scope ->
        val requests = mutableListOf<Pair<String, Long?>>()
        val retryLoad = PendingLoad()
        val state = RecallQuizState(scope) { query, folder ->
            requests.add(query to folder)
            if (requests.size == 1) throw IllegalStateException("load failed")
            retryLoad.load()
        }
        val selected = prompt(1)
        state.toggle(selected)
        state.chooseFolder(42L)
        state.search("needle")
        awaitLoadJobs(scope)

        assertEquals(listOf("needle" to 42L), requests)
        assertEquals("未能读取词条，请重试。", state.error)
        assertFalse(state.loading)
        assertTrue(state.candidates.isEmpty())
        assertEquals(listOf(selected), state.selected)
        assertNull(state.round)

        // The loading-error Retry button calls refresh(); retry() is for quiz rounds.
        state.refresh()
        assertNull(state.error)
        assertTrue(state.loading)
        assertTrue(state.candidates.isEmpty())
        retryLoad.entered.await()
        val expected = listOf(prompt(2))
        retryLoad.reply.complete(expected)
        awaitLoadJobs(scope)

        assertEquals(listOf("needle" to 42L, "needle" to 42L), requests)
        assertEquals("needle", state.query)
        assertEquals(42L, state.folderId)
        assertEquals(expected, state.candidates)
        assertEquals(listOf(selected), state.selected)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun choosingFolderResetsQueryPreservesSelectionAndLoadsBlankQuery() = withQuizScope { scope ->
        val requests = mutableListOf<Pair<String, Long?>>()
        val original = prompt(1)
        val folderResult = listOf(prompt(2))
        val state = RecallQuizState(scope) { query, folder ->
            requests.add(query to folder)
            if (folder == null) listOf(original) else folderResult
        }
        state.search("original")
        awaitLoadJobs(scope)
        state.toggle(original)

        state.chooseFolder(7L)
        assertEquals("", state.query)
        assertEquals(7L, state.folderId)
        assertEquals(listOf(original), state.selected)
        assertTrue(state.candidates.isEmpty())
        assertTrue(state.loading)
        awaitLoadJobs(scope)
        assertEquals(listOf("original" to null, "" to 7L), requests)
        assertEquals(folderResult, state.candidates)
        assertEquals(listOf(original), state.selected)
        assertFalse(state.loading)

        state.search(" \t ")
        awaitLoadJobs(scope)
        assertEquals(" \t " to 7L, requests.last())
        assertEquals(folderResult, state.candidates)

        state.chooseFolder(null)
        awaitLoadJobs(scope)
        assertEquals(3, requests.size)
        assertEquals("", state.query)
        assertNull(state.folderId)
        assertTrue(state.candidates.isEmpty())
        assertEquals(listOf(original), state.selected)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun startCancelsEnteredLoadWithoutChangingCandidatesOrRound() = withQuizScope { scope ->
        val pending = PendingLoad()
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            pending.load()
        }
        val selected = prompt(1)
        state.toggle(selected)
        state.search("pending")
        pending.entered.await()
        val loadJob = scope.coroutineContext[Job]!!.children.single()

        state.start()
        val started = state.round!!
        val candidatesAtStart = state.candidates
        assertEquals(listOf(selected), started.prompts)
        assertTrue(started.answers.isEmpty())
        assertFalse(started.revealed)
        assertFalse(state.loading)
        assertCancelled(pending, loadJob)
        pending.reply.complete(listOf(prompt(2)))
        awaitLoadJobs(scope)

        assertEquals(1, calls)
        assertFalse(pending.returned)
        assertEquals(candidatesAtStart, state.candidates)
        assertSame(started, state.round)
        assertEquals(listOf(selected), state.selected)
        assertFalse(state.loading)
        assertNull(state.error)

        state.toggle(selected)
        state.toggle(prompt(3))
        state.reveal()
        val revealed = state.round!!
        state.start()
        assertTrue(revealed.revealed)
        assertSame(revealed, state.round)
        assertEquals(listOf(selected), state.selected)
        awaitLoadJobs(scope)
        assertEquals(1, calls)
    }

    @Test
    fun startDuringDebouncePreventsLoaderInvocation() = withQuizScope { scope ->
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            listOf(prompt(2))
        }
        val selected = prompt(1)
        state.toggle(selected)
        state.search("pending")
        assertTrue(state.loading)
        state.start()
        val started = state.round!!
        awaitLoadJobs(scope)

        assertEquals(0, calls)
        assertEquals(listOf(selected), started.prompts)
        assertSame(started, state.round)
        assertTrue(state.candidates.isEmpty())
        assertFalse(state.loading)
        assertNull(state.error)
    }

    @Test
    fun closeCancelsEnteredLoadAndResetsState() = withQuizScope { scope ->
        val pending = PendingLoad()
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            pending.load()
        }
        state.toggle(prompt(1))
        state.chooseFolder(9L)
        state.search("pending")
        pending.entered.await()
        val loadJob = scope.coroutineContext[Job]!!.children.single()
        assertEquals(9L, state.folderId)
        assertEquals("pending", state.query)
        assertFalse(state.selected.isEmpty())
        assertTrue(state.loading)

        state.close()
        assertClosed(state)
        assertCancelled(pending, loadJob)
        pending.reply.complete(listOf(prompt(2)))
        awaitLoadJobs(scope)

        assertFalse(pending.returned)
        assertEquals(1, calls)
        assertClosed(state)
        assertTrue("close must not cancel its caller-owned scope", scope.coroutineContext[Job]!!.isActive)
        state.close()
        assertClosed(state)
    }

    @Test
    fun closeClearsLoadedCandidatesSelectionAndCompletedRound() = withQuizScope { scope ->
        var calls = 0
        val result = listOf(prompt(1))
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            result
        }
        state.chooseFolder(9L)
        state.search("word")
        awaitLoadJobs(scope)
        state.toggle(result.single())
        state.start()
        state.reveal()
        state.respond(result.single().id, QuizRecall.PRACTICE)
        assertEquals(result, state.candidates)
        assertEquals(result, state.selected)
        assertTrue(state.round!!.finished)
        assertEquals(result, state.round!!.practice)

        state.close()
        awaitLoadJobs(scope)
        assertClosed(state)
        assertEquals(1, calls)
    }

    @Test
    fun closeClearsLoadErrorAndIsIdempotent() = withQuizScope { scope ->
        var calls = 0
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            throw IllegalArgumentException("load failed")
        }
        state.toggle(prompt(1))
        state.chooseFolder(9L)
        state.search("word")
        awaitLoadJobs(scope)
        assertNotNull(state.error)
        assertFalse(state.loading)
        assertFalse(state.selected.isEmpty())

        state.close()
        assertClosed(state)
        state.close()
        awaitLoadJobs(scope)
        assertClosed(state)
        assertEquals(1, calls)
    }

    @Test
    fun roundActionsAndRetryDoNotTriggerAdditionalLoaderCalls() = withQuizScope { scope ->
        var calls = 0
        val prompts = listOf(prompt(1), prompt(2), prompt(3))
        val state = RecallQuizState(scope) { _, _ ->
            calls++
            prompts
        }
        state.search("word")
        awaitLoadJobs(scope)
        prompts.forEach { state.toggle(it) }
        state.toggle(prompts[2])
        assertEquals(prompts.take(2), state.selected)
        state.toggle(prompts[2])
        state.start()
        val initial = state.round!!
        state.retry()
        assertSame(initial, state.round)

        state.reveal()
        state.respond(1L, QuizRecall.RECALLED)
        state.respond(2L, QuizRecall.SKIPPED)
        state.reveal()
        state.respond(3L, QuizRecall.PRACTICE)
        val completed = state.round!!
        assertTrue(completed.finished)
        assertEquals(prompts.drop(1), completed.practice)

        state.retry()
        val retried = state.round!!
        assertNotSame(completed, retried)
        assertEquals(prompts.drop(1), retried.prompts)
        assertEquals(prompts[1], retried.current)
        assertTrue(retried.answers.isEmpty())
        assertFalse(retried.revealed)
        assertFalse(retried.finished)
        assertEquals(prompts, state.selected)
        assertEquals(prompts, state.candidates)

        state.reveal()
        state.respond(2L, QuizRecall.RECALLED)
        state.reveal()
        state.respond(3L, QuizRecall.RECALLED)
        val allRecalled = state.round!!
        assertTrue(allRecalled.finished)
        assertTrue(allRecalled.practice.isEmpty())
        state.retry()
        assertSame(allRecalled, state.round)
        state.close()
        awaitLoadJobs(scope)
        assertClosed(state)

        // This only verifies the injected loader boundary, not database/preferences writes.
        assertEquals(1, calls)
    }

    @Test
    fun reselectRefreshesSameSourceAndPreservesSelectionForNewRound() = withQuizScope { scope ->
        val requests = mutableListOf<Pair<String, Long?>>()
        val first = prompt(1)
        val second = prompt(2)
        val reload = PendingLoad()
        val state = RecallQuizState(scope) { query, folder ->
            requests.add(query to folder)
            if (requests.size == 1) listOf(first) else reload.load()
        }
        state.chooseFolder(8L)
        state.search("word")
        awaitLoadJobs(scope)
        state.toggle(first)
        state.start()
        state.respond(first.id, QuizRecall.SKIPPED)
        assertTrue(state.round!!.finished)

        state.reselect()
        assertNull(state.round)
        assertEquals("word", state.query)
        assertEquals(8L, state.folderId)
        assertEquals(listOf(first), state.selected)
        assertTrue(state.candidates.isEmpty())
        assertTrue(state.loading)
        assertNull(state.error)
        state.retry()
        assertNull(state.round)
        reload.entered.await()
        reload.reply.complete(listOf(first, second))
        awaitLoadJobs(scope)

        assertEquals(listOf("word" to 8L, "word" to 8L), requests)
        assertEquals(listOf(first, second), state.candidates)
        assertEquals(listOf(first), state.selected)
        assertNull(state.round)
        assertFalse(state.loading)
        state.toggle(second)
        state.start()
        assertEquals(listOf(first, second), state.round!!.prompts)
        assertTrue(state.round!!.answers.isEmpty())
        assertFalse(state.round!!.revealed)
        awaitLoadJobs(scope)
        assertEquals(2, requests.size)
    }

    @Test
    fun listenModeHidesAnswerUntilReveal() = withQuizScope { scope ->
        val state = RecallQuizState(scope) { _, _ -> listOf(prompt(1), prompt(2)) }
        state.toggle(prompt(1))
        state.selectMode(QuizMode.LISTEN)
        state.start()
        val round = state.round!!
        assertEquals(QuizMode.LISTEN, round.mode)
        assertFalse(round.showsAnswer()) // LISTEN 揭示前隐藏词头/释义
        state.reveal()
        assertTrue(state.round!!.showsAnswer())
        awaitLoadJobs(scope)
    }

    @Test
    fun visualModeAlwaysShowsAnswer() = withQuizScope { scope ->
        val state = RecallQuizState(scope) { _, _ -> listOf(prompt(1)) }
        state.toggle(prompt(1))
        state.start()
        assertTrue(state.round!!.showsAnswer()) // VISUAL 默认即显
        assertEquals(QuizMode.VISUAL, state.round!!.mode)
        awaitLoadJobs(scope)
    }

    @Test
    fun selectModeIgnoredAfterStart() = withQuizScope { scope ->
        val state = RecallQuizState(scope) { _, _ -> listOf(prompt(1)) }
        state.toggle(prompt(1))
        state.start()
        state.selectMode(QuizMode.LISTEN) // 已开局，忽略
        assertEquals(QuizMode.VISUAL, state.round!!.mode)
        awaitLoadJobs(scope)
    }

    @Test
    fun retryPreservesListenMode() = withQuizScope { scope ->
        val state = RecallQuizState(scope) { _, _ -> listOf(prompt(1), prompt(2)) }
        state.toggle(prompt(1))
        state.selectMode(QuizMode.LISTEN)
        state.start()
        state.reveal()
        state.respond(1, QuizRecall.PRACTICE) // 完成后 practice 重练
        state.reveal()
        state.respond(2, QuizRecall.RECALLED)
        val next = state.round!!.retry()
        assertNotNull(next)
        assertEquals(QuizMode.LISTEN, next!!.mode)
        awaitLoadJobs(scope)
    }

    private fun prompt(id: Long) = QuizPrompt(id, "word$id", "n.", "释义$id")

    private fun withQuizScope(block: suspend (CoroutineScope) -> Unit) {
        runBlocking {
            // Keep controller writes and assertions on this event loop, without Dispatchers.Main.
            val scopeJob = Job()
            val scope = CoroutineScope(coroutineContext + scopeJob)
            try {
                // Bounds all deferred awaits and joins, including missing-cancellation failures.
                withTimeout(5_000) { block(scope) }
            } finally {
                scope.cancel()
                withTimeout(5_000) { scopeJob.join() }
            }
        }
    }

    private suspend fun awaitLoadJobs(scope: CoroutineScope) {
        // Join actual controller jobs (including debounce), rather than guessing a sleep duration.
        scope.coroutineContext[Job]!!.children.toList().forEach { it.join() }
    }

    private suspend fun assertCancelled(load: PendingLoad, job: Job) {
        // Do not cancel the job here: only cancellation performed by the controller may satisfy this.
        load.cancelled.await()
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(load.returned)
    }

    private fun assertClosed(state: RecallQuizState) {
        assertEquals("", state.query)
        assertNull(state.folderId)
        assertTrue(state.candidates.isEmpty())
        assertTrue(state.selected.isEmpty())
        assertNull(state.round)
        assertFalse(state.loading)
        assertNull(state.error)
    }

    private class PendingLoad {
        val entered = CompletableDeferred<Unit>()
        val reply = CompletableDeferred<List<QuizPrompt>>()
        val cancelled = CompletableDeferred<Unit>()
        var returned = false
            private set

        suspend fun load(): List<QuizPrompt> {
            entered.complete(Unit)
            return try {
                val result = reply.await()
                returned = true
                result
            } catch (exception: CancellationException) {
                cancelled.complete(Unit)
                throw exception
            }
        }
    }
}
