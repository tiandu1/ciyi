package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementTest {

    @Test
    fun catalogIdsAreStableUniqueAndHavePositiveTargets() {
        assertEquals(
            listOf(
                "words.first", "words.10", "words.50", "words.100", "words.500", "words.1000",
                "streak.3", "streak.7", "streak.30", "streak.100",
                "review.100", "review.500", "practice.50",
                "spelling.first", "spelling.100", "mastery.10", "mastery.100", "challenge.first",
            ),
            AchievementCatalog.all.map { it.id },
        )
        assertEquals(AchievementCatalog.all.size, AchievementCatalog.all.map { it.id }.toSet().size)
        assertTrue(AchievementCatalog.all.all { it.target > 0 && it.title.isNotBlank() && it.description.isNotBlank() })
    }

    @Test
    fun wordSummaryUsesLifetimeUnionAndRealConsecutiveLearningDays() {
        val summary = AchievementRules.summarizeWordIdsByDay(
            mapOf(
                5L to setOf(4L),
                1L to setOf(1L, 2L),
                4L to setOf(4L),
                2L to setOf(2L, 3L),
                3L to emptySet(),
                10L to setOf(9L),
            )
        )
        assertEquals(5, summary.lifetimeWords)
        assertEquals(2, summary.longestLearningStreak)
    }

    @Test
    fun emptyHistoryHasNoProgress() {
        val summary = AchievementRules.summarizeWordIdsByDay(emptyMap())
        assertEquals(0, summary.lifetimeWords)
        assertEquals(0, summary.longestLearningStreak)
        val states = AchievementRules.evaluate(AchievementFacts(), now = 100L)
        assertTrue(states.all { !it.unlocked && it.current == 0 && it.remaining == it.target && it.fraction == 0f })
    }

    @Test
    fun thresholdsAreInclusiveAndFractionNeverExceedsOne() {
        val states = AchievementRules.evaluate(
            AchievementFacts(
                lifetimeWords = 10,
                longestLearningStreak = 3,
                reviewAttempts = 100,
                practiceAttempts = 50,
                spellingCorrect = 100,
                masteredWords = 10,
                challengeMet = true,
            ),
            now = 1234L,
        ).associateBy { it.definition.id }
        assertTrue(states.getValue("words.10").unlocked)
        assertTrue(states.getValue("streak.3").unlocked)
        assertTrue(states.getValue("review.100").unlocked)
        assertTrue(states.getValue("practice.50").unlocked)
        assertTrue(states.getValue("spelling.100").unlocked)
        assertTrue(states.getValue("mastery.10").unlocked)
        assertTrue(states.getValue("challenge.first").unlocked)
        assertEquals(1234L, states.getValue("words.10").unlock?.unlockedAt)
        assertEquals(1f, states.getValue("words.10").fraction)
    }

    @Test
    fun existingUnlockSurvivesProgressDecreaseAndKeepsOriginalTimeAndSource() {
        val original = AchievementUnlock("words.first", 50L, AchievementSource.LEARNING_HISTORY)
        val state = AchievementRules.evaluate(
            AchievementFacts(),
            now = 999L,
            previous = mapOf("words.first" to original),
        ).single { it.definition.id == "words.first" }
        assertTrue(state.unlocked)
        assertEquals(original, state.unlock)
    }

    @Test
    fun mismatchedOrInvalidPreviousUnlockCannotCreatePhantomBadge() {
        val states = AchievementRules.evaluate(
            AchievementFacts(lifetimeWords = 1),
            now = 20L,
            previous = mapOf(
                "words.first" to AchievementUnlock("other.id", 10L, AchievementSource.LEARNING_HISTORY),
                "words.10" to AchievementUnlock("words.10", -1L, AchievementSource.LEARNING_HISTORY),
                "future.badge" to AchievementUnlock("future.badge", 5L, AchievementSource.LEARNING_HISTORY),
            ),
        )
        val first = states.single { it.definition.id == "words.first" }
        assertEquals(20L, first.unlock?.unlockedAt)
        assertEquals("words.first", first.unlock?.badgeId)
        assertFalse(states.any { it.definition.id == "future.badge" })
        assertFalse(states.single { it.definition.id == "words.10" }.unlocked)
    }

    @Test
    fun negativeCountsAreClampedAndCannotUnlock() {
        val state = AchievementRules.evaluate(
            AchievementFacts(
                lifetimeWords = -10,
                longestLearningStreak = -3,
                reviewAttempts = -100,
                practiceAttempts = -50,
                spellingCorrect = -1,
                masteredWords = -10,
            ),
            now = 10L,
        ).single { it.definition.id == "words.first" }
        assertEquals(0, state.current)
        assertEquals(1, state.remaining)
        assertNull(state.unlock)
    }

    @Test
    fun challengeBadgeUsesChallengeSourceWithoutUnlockingOtherCategories() {
        val unlocked = AchievementRules.evaluate(AchievementFacts(challengeMet = true), now = 77L)
            .filter { it.unlocked }
        assertEquals(listOf("challenge.first"), unlocked.map { it.definition.id })
        assertEquals(AchievementSource.PERSONAL_CHALLENGE, unlocked.single().unlock?.source)
    }

    @Test
    fun negativeClockIsClampedForNewUnlock() {
        val state = AchievementRules.evaluate(AchievementFacts(lifetimeWords = 1), now = -5L)
            .single { it.definition.id == "words.first" }
        assertEquals(0L, state.unlock?.unlockedAt)
    }
}
