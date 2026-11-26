package com.ciyi.app.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CoroutineSupportTest {
    @Test
    fun resultUnlessCancelledReturnsSuccessAndOrdinaryFailure() {
        assertEquals(7, resultUnlessCancelled { 7 }.getOrThrow())
        val failure = IllegalStateException("broken")
        assertSame(failure, resultUnlessCancelled { throw failure }.exceptionOrNull())
    }

    @Test
    fun resultUnlessCancelledRethrowsCancellation() {
        val cancellation = CancellationException("cancelled")
        assertThrows(CancellationException::class.java) {
            resultUnlessCancelled<Unit> { throw cancellation }
        }
    }

    @Test
    fun nonCancellableResultReturnsSuccessAndOrdinaryFailure() = runBlocking {
        assertEquals(11, nonCancellableResult { 11 }.getOrThrow())
        val failure = IllegalStateException("broken")
        val result = nonCancellableResult<Int> { throw failure }
        assertSame(failure, result.exceptionOrNull())
    }

    @Test
    fun nonCancellableResultRethrowsCancellation() = runBlocking {
        val cancellation = CancellationException("cancelled")
        try {
            nonCancellableResult<Unit> { throw cancellation }
            fail("cancellation must propagate")
        } catch (e: CancellationException) {
            assertEquals(cancellation.message, e.message)
        }
    }

    @Test
    fun nonCancellableResultFinishesCommitAfterParentCancellation() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val completed = CompletableDeferred<Result<Int>>()
        val job = launch(Dispatchers.Default) {
            completed.complete(nonCancellableResult {
                started.complete(Unit)
                release.await()
                23
            })
        }
        withTimeout(2_000) { started.await() }
        job.cancel()
        release.complete(Unit)
        val result = withTimeout(2_000) { completed.await() }
        assertEquals(23, result.getOrThrow())
        job.join()
    }

    @Test
    fun cleanupRunsAfterSuccessfulLock() = runBlocking {
        val mutex = Mutex()
        var cleaned = false
        val value = mutex.withLockAndCleanup({ cleaned = true }) { 9 }
        assertEquals(9, value)
        assertTrue(cleaned)
        assertFalse(mutex.isLocked)
    }

    @Test
    fun cleanupRunsAfterBlockFailure() = runBlocking {
        val mutex = Mutex()
        val failure = IllegalStateException("broken")
        var cleaned = false
        val result = runCatching { mutex.withLockAndCleanup({ cleaned = true }) { throw failure } }
        assertSame(failure, result.exceptionOrNull())
        assertTrue(cleaned)
        assertFalse(mutex.isLocked)
    }

    @Test
    fun cleanupRunsWhenCancelledWhileWaitingForLock() = runBlocking {
        val mutex = Mutex()
        mutex.lock()
        val entered = CompletableDeferred<Unit>()
        var cleaned = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            mutex.withLockAndCleanup({ cleaned = true }) { entered.complete(Unit) }
        }
        yield()
        assertFalse(entered.isCompleted)
        assertFalse(cleaned)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(cleaned)
        mutex.unlock()
    }
}
