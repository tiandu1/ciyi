package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgorithmStateTest {
    @Test fun storedFsrsIsUsedForScheduling() {
        assertTrue(AlgorithmState.useFsrs(FakeDb(AlgoMode.FSRS.name)))
        assertEquals(AlgoMode.FSRS, AlgorithmState.of(FakeDb(AlgoMode.FSRS.name)))
    }

    @Test fun storedSm2AndMissingStateBothUseSm2() {
        assertFalse(AlgorithmState.useFsrs(FakeDb(AlgoMode.SM2.name)))
        assertFalse(AlgorithmState.useFsrs(FakeDb(null)))
        assertNull(AlgorithmState.of(FakeDb(null)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidStoredAlgorithmFailsInsteadOfSilentlySwitching() {
        AlgorithmState.useFsrs(FakeDb("NOT_AN_ALGORITHM"))
    }

    private class FakeDb(private val value: String?) : JournalDatabase {
        override val inTransaction = false
        override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
            value?.let { listOf(mapOf("value" to it)) } ?: emptyList()
        override fun execute(sql: String, args: List<Any?>) = error("只读夹具")
    }
}
