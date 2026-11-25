package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChallengeTest {

    /** 每天的词 id 取互不重叠的区段，除非用例本身要考察跨天重复。 */
    private fun words(idBase: Long, count: Int): Set<Long> = (idBase until idBase + count).toSet()

    private fun prog(wordIdsByDay: Map<Long, Set<Long>>, enabled: Boolean = true, start: Long = 20000,
                    days: Int = 5, target: Int = 100, today: Long = 20002) =
        Challenge.progress(wordIdsByDay, enabled, start, days, target, today)

    @Test
    fun disabled_isInactiveAndZero() {
        val p = prog(mapOf(20000L to words(1, 50)), enabled = false)
        assertFalse(p.enabled)
        assertTrue(p.inactive)
        assertEquals(0, p.learned)
    }

    @Test
    fun learned_onlyCountsDaysInsideWindow() {
        // 窗口 = 20000..20004（start 20000, days 5）；20005 与 19999 不计。
        val p = prog(mapOf(19999L to words(1, 999), 20000L to words(1000, 30),
            20003L to words(2000, 40), 20004L to words(3000, 20), 20005L to words(4000, 999)))
        assertEquals(90, p.learned)
        assertEquals(10, p.remaining)
        assertFalse(p.met)
    }

    @Test
    fun learned_isUnionAcrossDaysNotSumOfCounts() {
        // 同一个词在窗口内两天都学过，只算一个「不同单词」：并集 3，不是逐日求和 4。
        // 求和会让挑战读数与同屏里程碑的跨天并集口径互相矛盾。
        val p = prog(mapOf(20000L to setOf(1L, 2L), 20001L to setOf(2L, 3L)), target = 3)
        assertEquals(3, p.learned)
        assertTrue(p.met)
    }

    @Test
    fun learned_ignoresWordsOnlyPresentOutsideWindow() {
        // 窗口外那天的 2L 不该被拉进来；窗口内只有 1L、3L。
        val p = prog(mapOf(19999L to setOf(1L, 2L), 20000L to setOf(1L, 3L)))
        assertEquals(2, p.learned)
    }

    @Test
    fun met_whenWindowUnionReachesTarget() {
        val p = prog(mapOf(20000L to words(1, 60), 20001L to words(100, 60)))
        assertTrue(p.met)
        assertEquals(0, p.remaining)
        assertFalse(p.expired)
    }

    @Test
    fun notExpired_withinWindowEvenIfBehind() {
        val p = prog(mapOf(20000L to words(1, 10)), today = 20002)
        assertFalse(p.met)
        assertFalse(p.expired)
    }

    @Test
    fun expired_whenPastDeadlineAndNotMet() {
        val p = prog(mapOf(20000L to words(1, 10)), today = 20005) // deadline 20004
        assertFalse(p.met)
        assertTrue(p.expired)
    }

    @Test
    fun deadlineDay_inclusiveOfWindow() {
        val p = prog(emptyMap(), days = 5, start = 20000)
        assertEquals(20004L, p.deadlineDay)
    }

    @Test
    fun todayEqualDeadline_isNotExpired() {
        val p = prog(mapOf(20000L to setOf(1L)), today = 20004)
        assertFalse(p.expired)
    }

    @Test
    fun nonPositiveDaysOrTarget_isInactive() {
        assertTrue(prog(emptyMap(), days = 0).inactive)
        assertTrue(prog(emptyMap(), target = 0).inactive)
        assertTrue(prog(emptyMap(), start = 0).inactive)
    }

    @Test
    fun presets_arePositiveAndSorted() {
        assertEquals(listOf(7, 14, 30, 60, 90), Challenge.DAY_PRESETS)
        assertEquals(listOf(100, 300, 500, 1000, 2000), Challenge.WORD_PRESETS)
        assertTrue(Challenge.DAY_PRESETS.all { it > 0 } && Challenge.WORD_PRESETS.all { it > 0 })
    }
}