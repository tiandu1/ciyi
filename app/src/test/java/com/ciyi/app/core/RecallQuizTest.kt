package com.ciyi.app.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallQuizTest {
    private fun prompt(id: Long): QuizPrompt = QuizPrompt(id, "word$id", "n.", "释义$id")

    @Test
    fun startRejectsEmptyCandidates() {
        assertNull(QuizRound.start(emptyList()))
    }

    @Test
    fun startRejectsBlankHeadwordOrMeaning() {
        for (blank in listOf("", " ", "\t\r\n", "\u3000\u00a0")) {
            assertNull(QuizRound.start(listOf(prompt(1).copy(headword = blank))))
            assertNull(QuizRound.start(listOf(prompt(1).copy(meaning = blank))))
        }
    }

    @Test
    fun startRejectsNonPositiveIds() {
        assertNull(QuizRound.start(listOf(prompt(0), prompt(-1), prompt(Long.MIN_VALUE))))
    }

    @Test
    fun startFiltersInvalidCandidatesBeforeDeduplication() {
        val valid = prompt(1).copy(pos = "")
        val candidates = listOf(
            prompt(0),
            valid.copy(headword = " "),
            valid.copy(meaning = "\n"),
            valid,
            prompt(-2)
        )

        assertEquals(listOf(valid), QuizRound.start(candidates)!!.prompts)
    }

    @Test
    fun startKeepsFirstValidPromptPerIdInInputOrder() {
        val first = prompt(9)
        val second = prompt(2)
        val third = prompt(7)
        val round = QuizRound.start(
            listOf(first, second, first.copy(meaning = "另一释义"), third, second)
        )!!

        assertEquals(listOf(first, second, third), round.prompts)
        assertSame(first, round.prompts.first())
    }

    @Test
    fun startCapsTwentyOneCandidatesAtTwenty() {
        val candidates = (1L..21L).reversed().map { prompt(it) }
        val round = QuizRound.start(candidates)!!

        assertEquals(20, QuizRound.MAX_WORDS)
        assertEquals(20, round.prompts.size)
        assertEquals(candidates.take(20), round.prompts)
    }

    @Test
    fun startAppliesLimitAfterFilteringAndDeduplication() {
        val candidates = (1L..21L).flatMap {
            listOf(prompt(it).copy(meaning = " "), prompt(it), prompt(it))
        }

        assertEquals((1L..20L).map { prompt(it) }, QuizRound.start(candidates)!!.prompts)
    }

    @Test
    fun personalMeaningBytesRemainUnchangedThroughoutRoundAndRetry() {
        val personal = QuizPrompt(
            42L,
            "  café\t",
            " n. / 自用\n",
            " \t我的释义：第一行\r\n第二行 e\u0301 / café\u00a0\u3000 "
        )
        val expectedBytes = personal.meaning.toByteArray(Charsets.UTF_8)
        val selection = QuizSelection.toggle(emptyList(), personal)
        val round = QuizRound.start(selection)!!
        val revealed = round.reveal()
        val completed = revealed.respond(personal.id, QuizRecall.PRACTICE)
        val retry = completed.retry()!!

        for (snapshot in listOf(
            selection.single(),
            round.current!!,
            revealed.current!!,
            completed.answers.single().prompt,
            completed.practice.single(),
            retry.current!!
        )) {
            assertSame(personal, snapshot)
            assertEquals(personal.headword, snapshot.headword)
            assertEquals(personal.pos, snapshot.pos)
            assertArrayEquals(expectedBytes, snapshot.meaning.toByteArray(Charsets.UTF_8))
        }
    }

    @Test
    fun startTakesSnapshotAndBeginsUnrevealedAtFirstPrompt() {
        val first = prompt(1)
        val second = prompt(2)
        val candidates = mutableListOf(first, second)
        val round = QuizRound.start(candidates)!!
        candidates.clear()

        assertEquals(listOf(first, second), round.prompts)
        assertSame(first, round.current)
        assertTrue(round.answers.isEmpty())
        assertTrue(round.practice.isEmpty())
        assertFalse(round.revealed)
        assertFalse(round.finished)
    }

    @Test
    fun revealIsIdempotentAndDoesNotMutateOriginalRound() {
        val original = QuizRound.start(listOf(prompt(1)))!!
        val revealed = original.reveal()

        assertNotSame(original, revealed)
        assertFalse(original.revealed)
        assertTrue(revealed.revealed)
        assertSame(revealed, revealed.reveal())
        assertEquals(original.prompts, revealed.prompts)
        assertEquals(original.answers, revealed.answers)
        assertSame(original.current, revealed.current)
    }

    @Test
    fun respondRejectsSelfAssessmentBeforeReveal() {
        val round = QuizRound.start(listOf(prompt(1)))!!

        assertSame(round, round.respond(1, QuizRecall.RECALLED))
        assertSame(round, round.respond(1, QuizRecall.PRACTICE))
        assertTrue(round.answers.isEmpty())
    }

    @Test
    fun skipWorksBeforeAndAfterReveal() {
        val first = prompt(1)
        val initial = QuizRound.start(listOf(first))!!

        for (round in listOf(initial, initial.reveal())) {
            val completed = round.respond(first.id, QuizRecall.SKIPPED)
            assertEquals(listOf(QuizAnswer(first, QuizRecall.SKIPPED)), completed.answers)
            assertEquals(listOf(first), completed.practice)
            assertFalse(completed.revealed)
            assertTrue(completed.finished)
            assertTrue(round.answers.isEmpty())
        }
    }

    @Test
    fun respondRejectsNonCurrentIdsBeforeAndAfterReveal() {
        val initial = QuizRound.start(listOf(prompt(1), prompt(2)))!!

        for (round in listOf(initial, initial.reveal())) {
            for (id in listOf(-1L, 0L, 2L, 99L)) {
                for (recall in QuizRecall.values()) {
                    assertSame(round, round.respond(id, recall))
                }
            }
        }
    }

    @Test
    fun doubleClickCannotAppendAnotherAnswerForPreviousId() {
        val first = prompt(1)
        val second = prompt(2)
        for (recall in QuizRecall.values()) {
            val initial = QuizRound.start(listOf(first, second))!!.reveal()
            val answered = initial.respond(first.id, recall)
            val nextRevealed = answered.reveal()

            for (duplicate in QuizRecall.values()) {
                assertSame(answered, answered.respond(first.id, duplicate))
                assertSame(nextRevealed, nextRevealed.respond(first.id, duplicate))
            }
            assertEquals(listOf(QuizAnswer(first, recall)), answered.answers)
            assertSame(second, answered.current)
            assertTrue(initial.answers.isEmpty())
        }
    }

    @Test
    fun everyNextPromptRequiresANewReveal() {
        val first = prompt(1)
        val second = prompt(2)
        for (recall in QuizRecall.values()) {
            val answered = QuizRound.start(listOf(first, second))!!
                .reveal()
                .respond(first.id, recall)

            assertFalse(answered.revealed)
            assertSame(answered, answered.respond(second.id, QuizRecall.RECALLED))
            assertSame(answered, answered.respond(second.id, QuizRecall.PRACTICE))
            val completed = answered.reveal().respond(second.id, QuizRecall.RECALLED)
            assertTrue(completed.finished)
            assertFalse(completed.revealed)
            assertEquals(2, completed.answers.size)
            assertEquals(1, answered.answers.size)
        }
    }

    @Test
    fun practiceContainsOnlyAnsweredPracticeAndSkippedInAnswerOrder() {
        val prompts = listOf(prompt(8), prompt(2), prompt(9), prompt(1))
        val round = QuizRound.start(prompts)!!
            .reveal().respond(8, QuizRecall.RECALLED)
            .respond(2, QuizRecall.SKIPPED)
            .reveal().respond(9, QuizRecall.PRACTICE)

        assertEquals(listOf(prompts[1], prompts[2]), round.practice)
        assertEquals(
            listOf(
                QuizAnswer(prompts[0], QuizRecall.RECALLED),
                QuizAnswer(prompts[1], QuizRecall.SKIPPED),
                QuizAnswer(prompts[2], QuizRecall.PRACTICE)
            ),
            round.answers
        )
        assertSame(prompts[3], round.current)
        assertFalse(round.finished)
        val completed = round.reveal().respond(1, QuizRecall.RECALLED)
        assertEquals(round.practice, completed.practice)
        assertTrue(completed.finished)
    }

    @Test
    fun completedRoundHasNoCurrentAndIgnoresFurtherActions() {
        val completed = QuizRound.start(listOf(prompt(1)))!!
            .reveal().respond(1, QuizRecall.RECALLED)

        assertTrue(completed.finished)
        assertNull(completed.current)
        assertFalse(completed.revealed)
        assertSame(completed, completed.reveal())
        for (id in listOf(1L, 2L)) {
            for (recall in QuizRecall.values()) {
                assertSame(completed, completed.respond(id, recall))
            }
        }
        assertEquals(1, completed.answers.size)
    }

    @Test
    fun retryRejectsUnfinishedRoundsEvenWithPracticeAnswers() {
        val initial = QuizRound.start(listOf(prompt(1), prompt(2)))!!
        val answered = initial.reveal().respond(1, QuizRecall.PRACTICE)

        assertNull(initial.retry())
        assertNull(initial.reveal().retry())
        assertNull(answered.retry())
        assertFalse(answered.finished)
        assertEquals(listOf(prompt(1)), answered.practice)
    }

    @Test
    fun retryReturnsNullWhenAllAnswersAreRecalled() {
        val completed = QuizRound.start(listOf(prompt(1), prompt(2)))!!
            .reveal().respond(1, QuizRecall.RECALLED)
            .reveal().respond(2, QuizRecall.RECALLED)

        assertTrue(completed.finished)
        assertTrue(completed.practice.isEmpty())
        assertNull(completed.retry())
    }

    @Test
    fun retryStartsFreshWithOnlyPracticeAndSkippedInOrder() {
        val prompts = listOf(prompt(8), prompt(2), prompt(9))
        val completed = QuizRound.start(prompts)!!
            .reveal().respond(8, QuizRecall.RECALLED)
            .respond(2, QuizRecall.SKIPPED)
            .reveal().respond(9, QuizRecall.PRACTICE)
        val retry = completed.retry()!!

        assertNotSame(completed, retry)
        assertEquals(listOf(prompts[1], prompts[2]), retry.prompts)
        assertSame(prompts[1], retry.current)
        assertTrue(retry.answers.isEmpty())
        assertTrue(retry.practice.isEmpty())
        assertFalse(retry.revealed)
        assertFalse(retry.finished)
        assertSame(retry, retry.respond(2, QuizRecall.RECALLED))
        assertTrue(completed.finished)
        assertEquals(3, completed.answers.size)
        val retried = retry.reveal().respond(2, QuizRecall.RECALLED)
            .reveal().respond(9, QuizRecall.RECALLED)
        assertNull(retried.retry())
        assertTrue(retry.answers.isEmpty())
    }

    @Test
    fun selectionAddsValidPromptSnapshotsInInputOrder() {
        val first = prompt(8).copy(pos = "")
        val second = prompt(2)
        val selected = QuizSelection.toggle(QuizSelection.toggle(emptyList(), first), second)

        assertEquals(listOf(first, second), selected)
        assertSame(first, selected[0])
        assertSame(second, selected[1])
        assertEquals(selected, QuizRound.start(selected)!!.prompts)
    }

    @Test
    fun selectionRemovesAllMatchingIdsRegardlessOfChangedFields() {
        val first = prompt(1)
        val second = prompt(2)
        val selected = listOf(first, second, first.copy(meaning = "另一个快照"))
        val removed = QuizSelection.toggle(selected, first.copy(headword = "", meaning = " "))

        assertEquals(listOf(second), removed)
        assertEquals(3, selected.size)
        assertEquals(listOf(first), QuizSelection.toggle(emptyList(), first))
        assertTrue(QuizSelection.toggle(listOf(first), first).isEmpty())
        assertEquals(listOf(second, first), QuizSelection.toggle(removed, first))
    }

    @Test
    fun selectionRejectsInvalidPrompts() {
        val selected = listOf(prompt(7))
        val invalid = listOf(
            prompt(0),
            prompt(-1),
            prompt(1).copy(headword = ""),
            prompt(1).copy(headword = "\t\r\n\u3000"),
            prompt(1).copy(meaning = ""),
            prompt(1).copy(meaning = "\t\r\n\u00a0")
        )

        for (candidate in invalid) {
            assertSame(selected, QuizSelection.toggle(selected, candidate))
            assertTrue(QuizSelection.toggle(emptyList(), candidate).isEmpty())
        }
    }

    @Test
    fun selectionCapsAtTwentyButStillAllowsRemovalAndReplacement() {
        val full = (1L..20L).fold(emptyList<QuizPrompt>()) { selected, id ->
            QuizSelection.toggle(selected, prompt(id))
        }
        assertEquals(20, full.size)
        assertSame(full, QuizSelection.toggle(full, prompt(21)))

        val removed = QuizSelection.toggle(full, prompt(10).copy(meaning = "更新释义"))
        assertEquals(19, removed.size)
        assertFalse(removed.any { it.id == 10L })
        val replaced = QuizSelection.toggle(removed, prompt(21))
        assertEquals(removed + prompt(21), replaced)
        assertEquals(20, replaced.size)
        assertEquals(20, full.size)
    }

    @Test
    fun selectionChangesDoNotMutateOrAliasInputList() {
        val first = prompt(1)
        val second = prompt(2)
        val original = mutableListOf(first)
        val added = QuizSelection.toggle(original, second)
        assertEquals(listOf(first), original)
        val removed = QuizSelection.toggle(added, first)
        original.clear()

        assertEquals(listOf(first, second), added)
        assertEquals(listOf(second), removed)
    }
}
