package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 挑战达成的一次性恭喜：达成才弹、同一份只弹一次、换目标算新挑战。 */
class CongratulationsTest {

    private fun progress(enabled: Boolean = true, startDay: Long = 20000, days: Int = 30,
                         target: Int = 300, learned: Int = 300, today: Long = 20029) =
        Challenge.progress(mapOf(startDay to (1L..learned).toSet()), enabled, startDay, days, target, today)

    @Test fun identityIsTheStartWindowAndTargetTriple() {
        assertEquals("20000/30/300", Congratulations.identity(progress()))
    }

    @Test fun disabledChallengeHasNoIdentity() {
        assertNull(Congratulations.identity(progress(enabled = false)))
        assertNull(Congratulations.identity(progress(days = 0)))
        assertNull(Congratulations.identity(progress(target = 0)))
    }

    @Test fun metChallengeShowsOncePerIdentity() {
        val p = progress()
        val id = Congratulations.identity(p)
        assertTrue(p.met)
        assertEquals(id, Congratulations.shouldShow(id, p.met, null))
        assertNull("同一份挑战恭喜过一次就不再弹", Congratulations.shouldShow(id, p.met, id))
    }

    @Test fun notMetNeverShows() {
        val p = progress(learned = 100, target = 300)
        assertFalse(p.met)
        assertNull(Congratulations.shouldShow(Congratulations.identity(p), p.met, null))
    }

    @Test fun changingTargetOrWindowIsANewChallenge() {
        val first = Congratulations.identity(progress(target = 300))
        val raised = Congratulations.identity(progress(target = 500))
        val longer = Congratulations.identity(progress(days = 60))
        assertEquals(first, Congratulations.shouldShow(first, met = true, acknowledged = null))
        assertEquals("换了目标算新挑战，可以再恭喜一次", raised,
            Congratulations.shouldShow(raised, met = true, acknowledged = first))
        assertEquals("换了窗口也算新挑战", longer,
            Congratulations.shouldShow(longer, met = true, acknowledged = raised))
    }

    @Test fun noIdentityMeansNoDialog() {
        assertNull(Congratulations.shouldShow(null, met = true, acknowledged = null))
    }
}
