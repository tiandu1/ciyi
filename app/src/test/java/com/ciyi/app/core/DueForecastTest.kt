package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DueForecastTest {

    private val today = 1_762_000_000_000L

    @Test
    fun dayStarts_sizeAndOrder() {
        val starts = DueForecast.dayStarts(today, 8)
        assertEquals(8, starts.size)
        assertEquals(today, starts[0])
        for (i in 1 until starts.size) {
            assertTrue(starts[i] > starts[i - 1])
        }
    }

    @Test
    fun counts_overdueGoesToFirstBucket() {
        val starts = DueForecast.dayStarts(today, 8)
        val horizonEnd = starts[7]
        val dues = listOf(starts[0] - 1, starts[0] - 86_400_000L * 30)
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0), DueForecast.counts(starts.take(7), horizonEnd, dues))
    }

    @Test
    fun counts_boundaryAtDayStartBelongsToThatDay() {
        val starts = DueForecast.dayStarts(today, 8)
        val dues = listOf(starts[0], starts[2], starts[6])
        assertEquals(listOf(1, 0, 1, 0, 0, 0, 1), DueForecast.counts(starts.take(7), starts[7], dues))
    }

    @Test
    fun counts_withinDayAndBeyondHorizon() {
        val starts = DueForecast.dayStarts(today, 8)
        val horizonEnd = starts[7]
        val dues = listOf(
            starts[0] + 3_600_000L,
            starts[3] + 86_399_000L,
            horizonEnd,
            horizonEnd + 1
        )
        assertEquals(listOf(1, 0, 0, 1, 0, 0, 0), DueForecast.counts(starts.take(7), horizonEnd, dues))
    }

    @Test
    fun counts_emptyInput() {
        val starts = DueForecast.dayStarts(today, 8)
        assertEquals(List(7) { 0 }, DueForecast.counts(starts.take(7), starts[7], emptyList()))
    }

    @Test(expected = IllegalArgumentException::class)
    fun counts_rejectsEmptyDayStarts() {
        DueForecast.counts(emptyList(), today, listOf(today))
    }
}