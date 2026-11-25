package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {

    private val now = 1_700_000_000_000L

    @Test
    fun ratingMapsThreeGrades() {
        assertEquals(Fsrs.RATING_AGAIN, Fsrs.ratingFor(Sm2.GRADE_AGAIN))
        assertEquals(Fsrs.RATING_HARD, Fsrs.ratingFor(Sm2.GRADE_HARD))
        assertEquals(Fsrs.RATING_GOOD, Fsrs.ratingFor(Sm2.GRADE_GOOD))
    }

    @Test
    fun retrievabilityAtStabilityEqualsRetention() {
        assertEquals(0.9, Fsrs.retrievability(10.0, 10.0), 1e-9)
        assertEquals(1.0, Fsrs.retrievability(0.0, 5.0), 1e-9)
        assertTrue(Fsrs.retrievability(20.0, 10.0) < Fsrs.retrievability(10.0, 10.0))
        assertEquals(0.0, Fsrs.retrievability(5.0, 0.0), 0.0)
    }

    @Test
    fun intervalApproximatesStabilityAtDefaultRetention() {
        assertEquals(10, Fsrs.nextInterval(10.0))
        assertEquals(1, Fsrs.nextInterval(0.4))
        assertEquals(365, Fsrs.nextInterval(1_000_000.0))
    }

    @Test
    fun initDifficultyDecreasesWithRatingAndStaysBounded() {
        val d1 = Fsrs.initDifficulty(1)
        val d4 = Fsrs.initDifficulty(4)
        assertTrue(d1 > d4)
        assertTrue(d1 <= 10.0 && d4 >= 1.0)
    }

    @Test
    fun difficultyMeanReversionStaysBoundedUnderRepeatedAgain() {
        var d = Fsrs.initDifficulty(3)
        repeat(50) { d = Fsrs.nextDifficulty(d, Fsrs.RATING_AGAIN) }
        assertTrue(d in 1.0..10.0)
        var e = Fsrs.initDifficulty(3)
        repeat(50) { e = Fsrs.nextDifficulty(e, Fsrs.RATING_GOOD) }
        assertTrue(e in 1.0..10.0)
        assertTrue(d > e)
    }

    @Test
    fun newGoodEntersLearningAtTenMinutes() {
        val s = Fsrs.schedule(Fsrs.Memory(), Fsrs.RATING_GOOD, now)
        assertEquals(Fsrs.STATE_LEARNING, s.memory.state)
        assertEquals(now + 10 * Fsrs.MS_MINUTE, s.dueAt)
        assertTrue(s.memory.stability > 0)
    }

    @Test
    fun newAgainUsesFirstStep() {
        val s = Fsrs.schedule(Fsrs.Memory(), Fsrs.RATING_AGAIN, now)
        assertEquals(Fsrs.STATE_LEARNING, s.memory.state)
        assertEquals(now + Fsrs.MS_MINUTE, s.dueAt)
    }

    @Test
    fun learningGoodGraduatesToReview() {
        val first = Fsrs.schedule(Fsrs.Memory(), Fsrs.RATING_GOOD, now)
        val second = Fsrs.schedule(first.memory, Fsrs.RATING_GOOD, now + 10 * Fsrs.MS_MINUTE)
        assertEquals(Fsrs.STATE_REVIEW, second.memory.state)
        assertEquals(1, second.memory.reps)
        assertTrue(second.memory.intervalDays >= 1)
        assertEquals(second.dueAt, now + 10 * Fsrs.MS_MINUTE + second.memory.intervalDays * Fsrs.MS_DAY)
    }

    @Test
    fun reviewGoodGrowsStabilityAndInterval() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_REVIEW, stability = 10.0, difficulty = 5.0,
            intervalDays = 10, reps = 3, lastReviewAt = now - 10 * Fsrs.MS_DAY
        )
        val s = Fsrs.schedule(prev, Fsrs.RATING_GOOD, now)
        assertEquals(Fsrs.STATE_REVIEW, s.memory.state)
        assertTrue(s.memory.stability > prev.stability)
        assertTrue(s.memory.intervalDays > prev.intervalDays)
        assertEquals(4, s.memory.reps)
        assertEquals(0, s.memory.lapses)
    }

    @Test
    fun hardGrowsLessThanGood() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_REVIEW, stability = 10.0, difficulty = 5.0,
            intervalDays = 10, reps = 3, lastReviewAt = now - 10 * Fsrs.MS_DAY
        )
        val hard = Fsrs.schedule(prev, Fsrs.RATING_HARD, now)
        val good = Fsrs.schedule(prev, Fsrs.RATING_GOOD, now)
        assertTrue(hard.memory.stability < good.memory.stability)
    }

    @Test
    fun reviewAgainLapsesIntoRelearning() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_REVIEW, stability = 10.0, difficulty = 5.0,
            intervalDays = 10, reps = 3, lapses = 1, lastReviewAt = now - 10 * Fsrs.MS_DAY
        )
        val s = Fsrs.schedule(prev, Fsrs.RATING_AGAIN, now)
        assertEquals(Fsrs.STATE_LEARNING, s.memory.state)
        assertEquals(now + 10 * Fsrs.MS_MINUTE, s.dueAt)
        assertEquals(2, s.memory.lapses)
        assertTrue(s.memory.stability < prev.stability)
    }

    @Test
    fun shortTermStabilityMonotonicInRating() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_LEARNING, stability = 3.0, difficulty = 5.0,
            lastReviewAt = now - Fsrs.MS_MINUTE
        )
        val again = Fsrs.schedule(prev, Fsrs.RATING_AGAIN, now)
        val hard = Fsrs.schedule(prev, Fsrs.RATING_HARD, now)
        val good = Fsrs.schedule(prev, Fsrs.RATING_GOOD, now)
        assertTrue(again.memory.stability < hard.memory.stability)
        assertTrue(hard.memory.stability < good.memory.stability)
    }

    @Test
    fun scheduleDoesNotMutateInput() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_REVIEW, stability = 10.0, difficulty = 5.0,
            intervalDays = 10, reps = 3, lastReviewAt = now - 10 * Fsrs.MS_DAY
        )
        val copy = prev.copy()
        Fsrs.schedule(prev, Fsrs.RATING_GOOD, now)
        assertEquals(copy, prev)
    }

    @Test
    fun overdueReviewStillSchedulesForward() {
        val prev = Fsrs.Memory(
            state = Fsrs.STATE_REVIEW, stability = 5.0, difficulty = 6.0,
            intervalDays = 5, reps = 2, lastReviewAt = now - 100 * Fsrs.MS_DAY
        )
        val s = Fsrs.schedule(prev, Fsrs.RATING_GOOD, now)
        assertTrue(s.dueAt > now)
        assertTrue(s.memory.stability > 0)
    }
}