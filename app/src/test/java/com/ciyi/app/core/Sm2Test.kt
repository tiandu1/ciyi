package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2Test {

    private val now = 1_700_000_000_000L
    private val day = Sm2.MS_DAY

    @Test
    fun newWord_good_graduatesToOneDay() {
        val r = Sm2.schedule(Sm2.Memory(), Sm2.GRADE_GOOD, now)
        assertEquals(Sm2.STATE_REVIEW, r.memory.state)
        assertEquals(1, r.memory.intervalDays)
        assertEquals(1, r.memory.reps)
        assertEquals(now + day, r.dueAt)
        assertTrue(r.label.contains("1"))
    }

    @Test
    fun newWord_again_staysLearningOneMinute() {
        val r = Sm2.schedule(Sm2.Memory(), Sm2.GRADE_AGAIN, now)
        assertEquals(Sm2.STATE_LEARNING, r.memory.state)
        assertEquals(now + Sm2.MS_MINUTE, r.dueAt)
        assertEquals(1, r.memory.lapses)
        assertTrue(r.memory.ease < 2.5)
    }

    @Test
    fun newWord_hard_staysLearningTenMinutes() {
        val r = Sm2.schedule(Sm2.Memory(), Sm2.GRADE_HARD, now)
        assertEquals(Sm2.STATE_LEARNING, r.memory.state)
        assertEquals(now + 10 * Sm2.MS_MINUTE, r.dueAt)
    }

    @Test
    fun learning_good_graduates() {
        val learning = Sm2.Memory(state = Sm2.STATE_LEARNING, ease = 2.3, intervalDays = 0, reps = 0)
        val r = Sm2.schedule(learning, Sm2.GRADE_GOOD, now)
        assertEquals(Sm2.STATE_REVIEW, r.memory.state)
        assertEquals(1, r.memory.intervalDays)
        assertEquals(now + day, r.dueAt)
    }

    @Test
    fun review_good_secondTimeIsSixDays() {
        val review = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.5, intervalDays = 1, reps = 1)
        val r = Sm2.schedule(review, Sm2.GRADE_GOOD, now)
        assertEquals(6, r.memory.intervalDays)
        assertEquals(2, r.memory.reps)
        assertEquals(now + 6 * day, r.dueAt)
    }

    @Test
    fun review_good_multipliesByEase() {
        val review = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.5, intervalDays = 6, reps = 2)
        val r = Sm2.schedule(review, Sm2.GRADE_GOOD, now)
        assertEquals(15, r.memory.intervalDays) // 6 * 2.5 = 15
        assertEquals(2.6, r.memory.ease, 0.0001)
    }

    @Test
    fun review_again_lapsesAndReschedulesInTenMinutes() {
        val review = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.5, intervalDays = 15, reps = 3)
        val r = Sm2.schedule(review, Sm2.GRADE_AGAIN, now)
        assertEquals(Sm2.STATE_LEARNING, r.memory.state)
        assertEquals(0, r.memory.intervalDays)
        assertEquals(1, r.memory.lapses)
        assertEquals(now + 10 * Sm2.MS_MINUTE, r.dueAt)
        assertEquals(2.3, r.memory.ease, 0.0001)
    }

    @Test
    fun review_hard_growsSlowlyAndLowersEase() {
        val review = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.5, intervalDays = 10, reps = 3)
        val r = Sm2.schedule(review, Sm2.GRADE_HARD, now)
        assertEquals(12, r.memory.intervalDays) // max(11, 12)
        assertEquals(2.35, r.memory.ease, 0.0001)
    }

    @Test
    fun easeIsClamped() {
        var m = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 1.3, intervalDays = 10, reps = 3)
        repeat(5) { m = Sm2.schedule(m, Sm2.GRADE_AGAIN, now).memory }
        assertTrue(m.ease >= 1.3)
        var g = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.8, intervalDays = 10, reps = 3)
        repeat(5) { g = Sm2.schedule(g, Sm2.GRADE_GOOD, now).memory }
        assertTrue(g.ease <= 2.8)
    }

    @Test
    fun longTermIntervalIsCappedAtOneYear() {
        val review = Sm2.Memory(state = Sm2.STATE_REVIEW, ease = 2.8, intervalDays = 300, reps = 9)
        val r = Sm2.schedule(review, Sm2.GRADE_GOOD, now)
        assertEquals(365, r.memory.intervalDays)
        assertEquals(now + 365 * day, r.dueAt)
    }
}
