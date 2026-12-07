package com.ciyi.app.data

import com.ciyi.app.core.ReminderDelivery
import com.ciyi.app.core.ReminderKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderHistoryTest {
    @Test fun roundTripKeepsSnoozedDeliveriesAndSortsByTime() {
        val history = listOf(
            ReminderDelivery(ReminderKind.CUSTOM, 2_000L, 3_000L),
            ReminderDelivery(ReminderKind.DUE, 1_000L, 1_500L, snoozed = true),
        )
        assertEquals(history.sortedBy { it.deliveredAtMillis }, ReminderHistory.decode(ReminderHistory.encode(history)))
    }

    @Test fun missingMalformedOrTrailingJsonStartsWithNoHistory() {
        assertTrue(ReminderHistory.decode(null).isEmpty())
        assertTrue(ReminderHistory.decode("").isEmpty())
        assertTrue(ReminderHistory.decode("not json").isEmpty())
        assertTrue(ReminderHistory.decode("[] trailing").isEmpty())
        assertTrue(ReminderHistory.decode("{}").isEmpty())
    }

    @Test fun invalidRowsAreIgnoredWithoutDiscardingValidRows() {
        val raw = """[
            {"kind":"DUE","occurrenceAt":1000,"deliveredAt":1200,"snoozed":true},
            {"kind":"UNKNOWN","occurrenceAt":1000,"deliveredAt":1200},
            {"kind":"CUSTOM","occurrenceAt":-1,"deliveredAt":1200},
            {"kind":"NEW_WORDS","occurrenceAt":"bad","deliveredAt":1200},
            null
        ]"""
        assertEquals(
            listOf(ReminderDelivery(ReminderKind.DUE, 1_000L, 1_200L, snoozed = true)),
            ReminderHistory.decode(raw),
        )
    }
}
