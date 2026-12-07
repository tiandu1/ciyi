package com.ciyi.app.data

import com.ciyi.app.core.AchievementFacts
import com.ciyi.app.core.AchievementRules
import com.ciyi.app.core.AchievementSource
import com.ciyi.app.core.AchievementUnlock
import com.ciyi.app.ui.AchievementPresentation
import com.ciyi.app.ui.AchievementWallFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementPresentationTest {
    private val empty = AchievementRules.evaluate(AchievementFacts(), now = 100L)
    private val partial = AchievementRules.evaluate(
        AchievementFacts(
            lifetimeWords = 12,
            longestLearningStreak = 4,
            reviewAttempts = 150,
            practiceAttempts = 25,
            spellingCorrect = 1,
            masteredWords = 10,
            challengeMet = true,
        ),
        now = 200L,
    )

    @Test fun emptyWallHasZeroCountsAndNoSections() {
        val presentation = AchievementPresentation.present(empty)
        assertEquals(18, presentation.summary.total)
        assertEquals(0, presentation.summary.unlocked)
        assertEquals(0, presentation.summary.inProgress)
        assertEquals(18, presentation.summary.untouched)
        assertEquals(7, presentation.sections.size)
        assertTrue(presentation.sections.all { section -> section.items.all { !it.unlocked } })
    }

    @Test fun summarySeparatesUnlockedPartialAndUntouchedBadges() {
        val summary = AchievementPresentation.present(partial).summary
        assertEquals(18, summary.total)
        assertEquals(7, summary.unlocked)
        assertEquals(11, summary.inProgress)
        assertEquals(0, summary.untouched)
    }

    @Test fun filtersKeepCatalogOrderAndReturnOnlyRequestedStates() {
        val unlocked = AchievementPresentation.present(partial, AchievementWallFilter.UNLOCKED)
        val locked = AchievementPresentation.present(partial, AchievementWallFilter.LOCKED)
        assertEquals(7, unlocked.sections.sumOf { it.items.size })
        assertEquals(11, locked.sections.sumOf { it.items.size })
        assertTrue(unlocked.sections.flatMap { it.items }.all { it.unlocked })
        assertTrue(locked.sections.flatMap { it.items }.none { it.unlocked })
        val words = unlocked.sections.first { it.category.name == "WORDS" }.items.map { it.definition.id }
        assertEquals(listOf("words.first", "words.10"), words)
    }

    @Test fun unlockIdentitySurvivesCurrentProgressDecreaseAndKeepsSource() {
        val previous = mapOf(
            "words.first" to AchievementUnlock("words.first", 0L, AchievementSource.LEARNING_HISTORY)
        )
        val progress = AchievementRules.evaluate(AchievementFacts(), now = 999L, previous).first()
        assertTrue(progress.unlocked)
        assertEquals(0, progress.current)
        assertEquals(0L, progress.unlock?.unlockedAt)
        assertEquals("已解锁", AchievementPresentation.statusLabel(progress))
        assertTrue(AchievementPresentation.unlockLabel(progress)?.contains("学习记录") == true)
    }

    @Test fun challengeUsesBooleanWordingAndPersonalChallengeSource() {
        val challenge = partial.single { it.definition.id == "challenge.first" }
        assertEquals("已达成", AchievementPresentation.progressLabel(challenge))
        assertEquals("个人挑战", AchievementPresentation.sourceLabel(AchievementSource.PERSONAL_CHALLENGE))
        assertTrue(AchievementPresentation.unlockLabel(challenge)?.contains("个人挑战") == true)
        val lockedChallenge = empty.single { it.definition.id == "challenge.first" }
        assertEquals("未达成", AchievementPresentation.progressLabel(lockedChallenge))
        assertEquals("完成一份个人挑战", AchievementPresentation.remainingLabel(lockedChallenge))
    }

    @Test fun filterLabelsAndAccessibleDescriptionsExposeStateAndProgress() {
        val summary = AchievementPresentation.present(partial).summary
        assertEquals("全部 18", AchievementPresentation.filterLabel(AchievementWallFilter.ALL, summary))
        assertEquals("已解锁 7", AchievementPresentation.filterLabel(AchievementWallFilter.UNLOCKED, summary))
        assertEquals("未解锁 11", AchievementPresentation.filterLabel(AchievementWallFilter.LOCKED, summary))
        val badge = partial.single { it.definition.id == "review.100" }
        val description = AchievementPresentation.accessibleDescription(badge)
        assertTrue(description.contains(badge.definition.title))
        assertTrue(description.contains("复习"))
        assertTrue(description.contains("150 / 100"))
        assertTrue(description.contains("已解锁"))
        assertTrue(description.contains("学习记录"))
        assertFalse(description.contains("还差"))
    }
}
