package com.ciyi.app.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal fun <T> resultUnlessCancelled(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}

internal suspend fun <T> nonCancellableResult(block: suspend () -> T): Result<T> = withContext(NonCancellable) {
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

internal suspend fun <T> Mutex.withLockAndCleanup(cleanup: () -> Unit, block: suspend () -> T): T {
    try {
        return withLock { block() }
    } finally {
        cleanup()
    }
}
