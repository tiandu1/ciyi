package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class ReminderPlanTest {
    private val east8 = 8L * 60 * 60 * 1000
    private val monday = 1_794_758_400_000L
    private val day = 86_400_000L

    private fun at(dayOffset: Int, hour: Int, minute: Int = 0) =
        monday + dayOffset * day + hour * 3_600_000L + minute * 60_000L

    private fun plan(vararg enabled: ReminderKind) = ReminderPlan(
        enabled = true,
        rules = ReminderKind.entries.map { ReminderRule(it, enabled = it in enabled) },
    )

    @Test
    fun defaultsStayCompletelySilent() {
        val value = ReminderPlan()
        assertFalse(value.enabled)
        assertTrue(value.rules.none { it.enabled })
        assertTrue(value.activeRules.isEmpty())
        assertNull(ReminderSchedule.nextTriggerAt(value, at(0, 10), east8))
    }

    @Test
    fun normalizationClampsControlsAndRestoresMissingKinds() {
        val value = ReminderPlan(
            rules = listOf(
                ReminderRule(ReminderKind.DUE, true, 9999, setOf(1, 9)),
                ReminderRule(ReminderKind.DUE, true, 120, setOf(2)),
            ),
            quietStartMinute = 3000,
            quietEndMinute = -1,
            dailyLimit = 0,
            snoozeMinutes = 999,
        ).normalized()
        assertEquals(4, value.rules.size)
        assertEquals(120, value.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertEquals(setOf(2), value.ruleFor(ReminderKind.DUE).days)
        assertEquals(1439, value.quietStartMinute)
        assertEquals(0, value.quietEndMinute)
        assertEquals(1, value.dailyLimit)
        assertEquals(120, value.snoozeMinutes)
        assertEquals(ReminderPlan.defaultRules().filter { it.kind != ReminderKind.DUE }, value.rules.filter { it.kind != ReminderKind.DUE })
    }

    @Test
    fun exactDueMomentRollsToTheNextSelectedDay() {
        val base = plan(ReminderKind.DUE)
        val value = base.withRule(base.ruleFor(ReminderKind.DUE).copy(days = setOf(1)))
        val rule = value.ruleFor(ReminderKind.DUE)
        assertEquals(at(7, 20), ReminderSchedule.nextOccurrence(value, rule, at(0, 20), east8))
        assertEquals(at(0, 20), ReminderSchedule.nextOccurrence(value, rule, at(0, 19, 59), east8))
    }

    @Test
    fun weekdaysSkipUnselectedDays() {
        val value = plan(ReminderKind.CUSTOM).withRule(
            ReminderRule(ReminderKind.CUSTOM, true, 9 * 60, setOf(1, 3)),
        )
        val rule = value.ruleFor(ReminderKind.CUSTOM)
        assertEquals(at(2, 9), ReminderSchedule.nextOccurrence(value, rule, at(0, 10), east8))
        assertEquals(at(7, 9), ReminderSchedule.nextOccurrence(value, rule, at(2, 10), east8))
        assertNull(ReminderSchedule.nextOccurrence(
            value.withRule(rule.copy(days = emptySet())), rule.copy(days = emptySet()), at(0, 0), east8,
        ))
    }

    @Test
    fun quietHoursCrossMidnightAndSuppressOccurrences() {
        val value = plan(ReminderKind.CUSTOM).withRule(
            ReminderRule(ReminderKind.CUSTOM, true, 23 * 60, setOf(1)),
        )
        assertTrue(value.isQuietAt(at(0, 23, 30), east8))
        assertTrue(value.isQuietAt(at(1, 7, 59), east8))
        assertFalse(value.isQuietAt(at(1, 8), east8))
        assertNull(ReminderSchedule.nextOccurrence(
            value, value.ruleFor(ReminderKind.CUSTOM), at(0, 8), east8,
        ))
    }

    @Test
    fun snoozeMovesOutOfQuietHours() {
        val value = plan(ReminderKind.CUSTOM)
        assertEquals(at(0, 12, 10), ReminderSchedule.snoozeAt(value, at(0, 12), east8))
        assertEquals(at(1, 8), ReminderSchedule.snoozeAt(value, at(0, 23, 55), east8))
    }

    @Test
    fun nextTriggerUsesTheEarliestEnabledRule() {
        val value = plan(ReminderKind.DUE, ReminderKind.DAILY_GOAL, ReminderKind.NEW_WORDS, ReminderKind.CUSTOM)
        assertEquals(at(0, 8, 30), ReminderSchedule.nextTriggerAt(value, at(0, 0), east8))
        assertEquals(at(0, 20), ReminderSchedule.nextTriggerAt(value, at(0, 8, 30), east8))
        assertEquals(at(1, 8, 30), ReminderSchedule.nextTriggerAt(value, at(0, 21), east8))
    }

    @Test
    fun sameTimeRemindersHaveDeterministicPriority() {
        val base = plan(ReminderKind.DUE, ReminderKind.CUSTOM)
        val value = base.withRule(base.ruleFor(ReminderKind.CUSTOM).copy(minuteOfDay = 20 * 60))
        val due = ReminderSchedule.dueOccurrences(value, at(0, 20), at(0, 20, 5), east8)
        assertEquals(listOf(ReminderKind.DUE, ReminderKind.CUSTOM), due.map { it.rule.kind })
    }

    @Test
    fun dailyLimitAndDuplicateGuardApplyBeforeDelivery() {
        val base = plan(ReminderKind.DUE, ReminderKind.CUSTOM).copy(dailyLimit = 1)
        val value = base.withRule(base.ruleFor(ReminderKind.CUSTOM).copy(minuteOfDay = 20 * 60))
        val conditions = ReminderKind.entries.associateWith { ReminderCondition(true) }
        val first = ReminderSchedule.deliverableOccurrences(
            value, emptyList(), at(0, 20), at(0, 20, 5), east8, conditions,
        )
        assertEquals(listOf(ReminderKind.DUE), first.map { it.rule.kind })
        val history = ReminderSchedule.recordDelivery(emptyList(), first.single(), at(0, 20, 5))
        assertTrue(ReminderSchedule.deliverableOccurrences(
            value, history, at(0, 20), at(0, 20, 6), east8, conditions,
        ).isEmpty())
    }

    @Test
    fun snoozedDeliveryCountsTowardLimitButBypassesOriginalDuplicateGuard() {
        val value = plan(ReminderKind.DUE).copy(dailyLimit = 2)
        val occurrence = ReminderOccurrence(value.ruleFor(ReminderKind.DUE), at(0, 20))
        val history = ReminderSchedule.recordDelivery(emptyList(), occurrence, at(0, 20))
        assertFalse(ReminderSchedule.canDeliver(value, history, occurrence, at(0, 20, 10), east8))
        assertTrue(ReminderSchedule.canDeliver(value, history, occurrence, at(0, 20, 10), east8, snoozed = true))
        val second = ReminderSchedule.recordDelivery(history, occurrence, at(0, 20, 10), snoozed = true)
        assertFalse(ReminderSchedule.canDeliver(value, second, occurrence, at(0, 20, 20), east8, snoozed = true))
    }

    @Test
    fun catchUpAndSnoozeActionsExpireOutsideTheDeliveryWindow() {
        val occurrence = at(0, 20)
        assertTrue(ReminderSchedule.inDeliveryWindow(occurrence, occurrence))
        assertTrue(ReminderSchedule.inDeliveryWindow(occurrence, at(0, 21, 59)))
        assertTrue(ReminderSchedule.inDeliveryWindow(occurrence, at(0, 22)))
        assertFalse(ReminderSchedule.inDeliveryWindow(occurrence, at(0, 22, 1)))
        assertFalse(ReminderSchedule.inDeliveryWindow(at(0, 21), at(0, 20)))
        assertFalse(ReminderSchedule.inDeliveryWindow(0L, at(0, 20)))

        val history = ReminderSchedule.recordDelivery(
            emptyList(), ReminderOccurrence(plan(ReminderKind.DUE).ruleFor(ReminderKind.DUE), occurrence), occurrence,
        )
        assertTrue(ReminderSchedule.canSnooze(history, ReminderKind.DUE, occurrence, at(0, 20, 5)))
        assertFalse(ReminderSchedule.canSnooze(history, ReminderKind.DUE, occurrence, at(0, 22, 1)))
        assertFalse(ReminderSchedule.canSnooze(history, ReminderKind.CUSTOM, occurrence, at(0, 20, 5)))
        assertFalse(ReminderSchedule.canSnooze(history, ReminderKind.DUE, occurrence + 1, at(0, 20, 5)))
    }

    @Test
    fun unavailableConditionsSuppressOnlyTheirOwnReminder() {
        val base = plan(ReminderKind.DUE, ReminderKind.DAILY_GOAL, ReminderKind.NEW_WORDS)
        val value = base.withRule(base.ruleFor(ReminderKind.DAILY_GOAL).copy(minuteOfDay = 20 * 60))
            .withRule(base.ruleFor(ReminderKind.NEW_WORDS).copy(minuteOfDay = 20 * 60))
        val conditions = mapOf(
            ReminderKind.DUE to ReminderPlan.condition(ReminderKind.DUE, dueCount = 0),
            ReminderKind.DAILY_GOAL to ReminderPlan.condition(ReminderKind.DAILY_GOAL, goalPending = false),
            ReminderKind.NEW_WORDS to ReminderPlan.condition(ReminderKind.NEW_WORDS, newWordCount = 3),
        )
        val deliveries = ReminderSchedule.deliverableOccurrences(
            value, emptyList(), at(0, 20), at(0, 20, 5), east8, conditions,
        )
        assertEquals(listOf(ReminderKind.NEW_WORDS), deliveries.map { it.rule.kind })
    }

    @Test
    fun zoneOffsetChangesTheAbsoluteTrigger() {
        val value = plan(ReminderKind.DUE)
        val rule = value.ruleFor(ReminderKind.DUE)
        assertEquals(monday + east8 + 20 * 3_600_000L, ReminderSchedule.nextOccurrence(
            value, rule, monday + east8 + 10 * 3_600_000L, 0,
        ))
    }

    // ---- America/New_York 真实 DST 时区（DF-05）：2027 春跳 03-14 02:00 EST→03:00 EDT；秋拨 11-07 02:00 EDT→01:00 EST ----

    private val newYork = TimeZone.getTimeZone("America/New_York")
    private val nyOffsets: (Long) -> Long = { atMillis -> newYork.getOffset(atMillis).toLong() }
    private fun nyMinute(atMillis: Long): Int = ReminderSchedule.minuteOfDay(atMillis, nyOffsets(atMillis))

    private val springEveNow = 1_804_989_600_000L // 2027-03-13 21:00 EST
    private val springGoalAt = 1_805_070_600_000L // 2027-03-14 20:30 EDT
    private val springNextDayGoalAt = 1_805_157_000_000L // 2027-03-15 20:30 EDT
    private val fallEveNow = 1_825_549_200_000L // 2027-11-06 21:00 EDT
    private val fallGoalAt = 1_825_637_400_000L // 2027-11-07 20:30 EST
    private val fallNextDayGoalAt = 1_825_723_800_000L // 2027-11-08 20:30 EST

    @Test
    fun springForwardEveSchedulesLocalWallClockOnTransitionDay() {
        val value = plan(ReminderKind.DAILY_GOAL)
        val rule = value.ruleFor(ReminderKind.DAILY_GOAL)
        val next = ReminderSchedule.nextOccurrence(value, rule, springEveNow, nyOffsets)
        assertEquals(springGoalAt, next)
        assertEquals(-4L * 3_600_000L, newYork.getOffset(next!!).toLong())
        assertEquals(20 * 60 + 30, nyMinute(next))
        assertEquals(springGoalAt, ReminderSchedule.nextTriggerAt(value, springEveNow, nyOffsets))
    }

    @Test
    fun fallBackEveSchedulesLocalWallClockOnTransitionDay() {
        val value = plan(ReminderKind.DAILY_GOAL)
        val rule = value.ruleFor(ReminderKind.DAILY_GOAL)
        val next = ReminderSchedule.nextOccurrence(value, rule, fallEveNow, nyOffsets)
        assertEquals(fallGoalAt, next)
        assertEquals(-5L * 3_600_000L, newYork.getOffset(next!!).toLong())
        assertEquals(20 * 60 + 30, nyMinute(next))
        assertEquals(fallGoalAt, ReminderSchedule.nextTriggerAt(value, fallEveNow, nyOffsets))
    }

    @Test
    fun nextTriggerAtUsesEachRulesCandidateOffsetAcrossTransition() {
        val allSpring = plan(ReminderKind.DUE, ReminderKind.DAILY_GOAL, ReminderKind.NEW_WORDS, ReminderKind.CUSTOM)
        // 新词 08:30（切换日 EDT）最早
        assertEquals(1_805_027_400_000L, ReminderSchedule.nextTriggerAt(allSpring, springEveNow, nyOffsets))
        assertEquals(1_805_068_800_000L, ReminderSchedule.nextTriggerAt(plan(ReminderKind.DUE), springEveNow, nyOffsets))
        assertEquals(1_805_072_400_000L, ReminderSchedule.nextTriggerAt(plan(ReminderKind.CUSTOM), springEveNow, nyOffsets))
        val allFall = plan(ReminderKind.DUE, ReminderKind.DAILY_GOAL, ReminderKind.NEW_WORDS, ReminderKind.CUSTOM)
        // 新词 08:30（切换日 EST）最早
        assertEquals(1_825_594_200_000L, ReminderSchedule.nextTriggerAt(allFall, fallEveNow, nyOffsets))
    }

    @Test
    fun reschedulingAfterTransitionStaysOnLocalWallClock() {
        val value = plan(ReminderKind.DAILY_GOAL)
        val afterSpringTransition = 1_805_007_660_000L // 2027-03-14 03:01 EDT
        assertEquals(springGoalAt, ReminderSchedule.nextTriggerAt(value, afterSpringTransition, nyOffsets))
        assertEquals(springNextDayGoalAt, ReminderSchedule.nextTriggerAt(value, springGoalAt + 60_000L, nyOffsets))
        val afterFallTransition = 1_825_574_400_000L // 2027-11-07 03:00 EST
        assertEquals(fallGoalAt, ReminderSchedule.nextTriggerAt(value, afterFallTransition, nyOffsets))
        assertEquals(fallNextDayGoalAt, ReminderSchedule.nextTriggerAt(value, fallGoalAt + 60_000L, nyOffsets))
    }

    @Test
    fun deliveryMatchesTheDstAdjustedSchedule() {
        val value = plan(ReminderKind.DAILY_GOAL)
        val rule = value.ruleFor(ReminderKind.DAILY_GOAL)
        val conditions = mapOf(ReminderKind.DAILY_GOAL to ReminderCondition(true))
        val springAt = ReminderSchedule.nextTriggerAt(value, springEveNow, nyOffsets)!!
        assertEquals(
            listOf(ReminderOccurrence(rule, springAt)),
            ReminderSchedule.deliverableOccurrences(value, emptyList(), springAt, springAt + 3_000L, nyOffsets, conditions),
        )
        val fallAt = ReminderSchedule.nextTriggerAt(value, fallEveNow, nyOffsets)!!
        assertEquals(
            listOf(ReminderOccurrence(rule, fallAt)),
            ReminderSchedule.deliverableOccurrences(value, emptyList(), fallAt, fallAt + 3_000L, nyOffsets, conditions),
        )
    }

    @Test
    fun fallBackOverlapResolvesToTheEarlierInstant() {
        val value = plan(ReminderKind.CUSTOM)
            .withRule(ReminderRule(ReminderKind.CUSTOM, true, 1 * 60 + 30))
            .copy(quietStartMinute = 0, quietEndMinute = 0)
        val rule = value.ruleFor(ReminderKind.CUSTOM)
        val now = 1_825_561_800_000L // 2027-11-07 00:30 EDT
        val next = ReminderSchedule.nextOccurrence(value, rule, now, nyOffsets)
        assertEquals(1_825_565_400_000L, next) // 2027-11-07 01:30 EDT（当天出现两次，取较早一次）
        assertEquals(-4L * 3_600_000L, newYork.getOffset(next!!).toLong())
    }

    @Test
    fun springForwardMissingLocalTimeLandsAfterTheGap() {
        val value = plan(ReminderKind.CUSTOM)
            .withRule(ReminderRule(ReminderKind.CUSTOM, true, 2 * 60 + 30))
            .copy(quietStartMinute = 0, quietEndMinute = 0)
        val rule = value.ruleFor(ReminderKind.CUSTOM)
        val next = ReminderSchedule.nextOccurrence(value, rule, springEveNow, nyOffsets)
        assertEquals(1_805_009_400_000L, next) // 2027-03-14 03:30 EDT（02:30 不存在，向前顺延 1h）
        assertEquals(-4L * 3_600_000L, newYork.getOffset(next!!).toLong())
        assertEquals(3 * 60 + 30, nyMinute(next))
    }

    @Test
    fun quietWindowOnTransitionDayUsesTheCandidatesOwnOffset() {
        val value = plan(ReminderKind.DAILY_GOAL).copy(quietStartMinute = 20 * 60, quietEndMinute = 21 * 60)
        val rule = value.ruleFor(ReminderKind.DAILY_GOAL)
        assertNull(ReminderSchedule.nextOccurrence(value, rule, springEveNow, nyOffsets))
        assertNull(ReminderSchedule.nextOccurrence(value, rule, fallEveNow, nyOffsets))
        val open = value.copy(quietStartMinute = 22 * 60, quietEndMinute = 8 * 60)
        assertEquals(springGoalAt, ReminderSchedule.nextOccurrence(open, rule, springEveNow, nyOffsets))
        assertEquals(fallGoalAt, ReminderSchedule.nextOccurrence(open, rule, fallEveNow, nyOffsets))
    }

    @Test
    fun snoozeAcrossFallBackUsesTheCandidatesOwnOffset() {
        val value = plan(ReminderKind.DUE) // 默认免打扰 22:00–08:00，snooze 10 分钟
        val now = 1_825_566_600_000L // 2027-11-07 01:50 EDT（当天 02:00 EDT 回拨到 01:00 EST）
        val snoozed = ReminderSchedule.snoozeAt(value, now, nyOffsets)
        assertEquals(1_825_592_400_000L, snoozed) // 回拨后本地 08:00 EST，而非固定 offset 的 07:00 EST
        assertEquals(8 * 60, nyMinute(snoozed))
    }

    @Test
    fun fixedOffsetOverloadKeepsConstantOffsetSemantics() {
        val value = plan(ReminderKind.DAILY_GOAL)
        val rule = value.ruleFor(ReminderKind.DAILY_GOAL)
        // 固定 -5h 的旧重载语义不变（切换日按 EST 反推 → 21:30 EDT），时区感知重载给出 20:30 EDT
        assertEquals(1_805_074_200_000L, ReminderSchedule.nextOccurrence(value, rule, springEveNow, -5L * 3_600_000L))
        assertEquals(springGoalAt, ReminderSchedule.nextOccurrence(value, rule, springEveNow, nyOffsets))
    }
}
