package com.ciyi.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
