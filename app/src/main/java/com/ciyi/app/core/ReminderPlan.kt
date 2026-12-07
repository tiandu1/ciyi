package com.ciyi.app.core

enum class ReminderKind { DUE, DAILY_GOAL, NEW_WORDS, CUSTOM }

data class ReminderRule(
    val kind: ReminderKind,
    val enabled: Boolean = false,
    val minuteOfDay: Int = ReminderPlan.defaultMinute(kind),
    val days: Set<Int> = ReminderPlan.ALL_DAYS,
)

data class ReminderPlan(
    val enabled: Boolean = false,
    val rules: List<ReminderRule> = ReminderPlan.defaultRules(),
    val quietStartMinute: Int = 22 * 60,
    val quietEndMinute: Int = 8 * 60,
    val dailyLimit: Int = 4,
    val snoozeMinutes: Int = 10,
    val sound: Boolean = true,
    val vibrate: Boolean = false,
    val pop: Boolean = false,
) {
    val activeRules: List<ReminderRule> get() = if (enabled) normalized().rules.filter { it.enabled } else emptyList()

    fun normalized(): ReminderPlan = copy(
        rules = ReminderKind.entries.associateWith { kind ->
            rules.lastOrNull { it.kind == kind }?.let { rule ->
                rule.copy(
                    minuteOfDay = rule.minuteOfDay.coerceIn(0, 1439),
                    days = rule.days.filter { it in 1..7 }.toSet(),
                )
            } ?: ReminderRule(kind)
        }.values.toList(),
        quietStartMinute = quietStartMinute.coerceIn(0, 1439),
        quietEndMinute = quietEndMinute.coerceIn(0, 1439),
        dailyLimit = dailyLimit.coerceIn(1, 10),
        snoozeMinutes = snoozeMinutes.coerceIn(5, 120),
    )

    fun ruleFor(kind: ReminderKind): ReminderRule = normalized().rules.first { it.kind == kind }

    fun withRule(rule: ReminderRule): ReminderPlan = copy(
        rules = normalized().rules.map { if (it.kind == rule.kind) rule else it },
    )

    fun isQuietAt(nowMillis: Long, zoneOffsetMillis: Long): Boolean {
        val minuteOfDay = ReminderSchedule.minuteOfDay(nowMillis, zoneOffsetMillis)
        return if (quietStartMinute == quietEndMinute) false
        else if (quietStartMinute < quietEndMinute) {
            minuteOfDay >= quietStartMinute && minuteOfDay < quietEndMinute
        } else {
            minuteOfDay >= quietStartMinute || minuteOfDay < quietEndMinute
        }
    }

    companion object {
        val ALL_DAYS = (1..7).toSet()

        fun defaultMinute(kind: ReminderKind): Int = when (kind) {
            ReminderKind.DUE -> 20 * 60
            ReminderKind.DAILY_GOAL -> 20 * 60 + 30
            ReminderKind.NEW_WORDS -> 8 * 60 + 30
            ReminderKind.CUSTOM -> 21 * 60
        }

        fun defaultRules(): List<ReminderRule> = ReminderKind.entries.map { ReminderRule(it) }

        fun condition(
            kind: ReminderKind,
            dueCount: Int = 0,
            goalPending: Boolean = false,
            newWordCount: Int = 0,
        ): ReminderCondition = when (kind) {
            ReminderKind.DUE -> ReminderCondition(dueCount > 0, dueCount.coerceAtLeast(0))
            ReminderKind.DAILY_GOAL -> ReminderCondition(goalPending)
            ReminderKind.NEW_WORDS -> ReminderCondition(newWordCount > 0, newWordCount.coerceAtLeast(0))
            ReminderKind.CUSTOM -> ReminderCondition(true)
        }
    }
}

data class ReminderOccurrence(val rule: ReminderRule, val atMillis: Long)

data class ReminderDelivery(
    val kind: ReminderKind,
    val occurrenceAtMillis: Long,
    val deliveredAtMillis: Long,
    val snoozed: Boolean = false,
)

data class ReminderCondition(val available: Boolean, val count: Int = 0)

object ReminderSchedule {
    const val DELIVERY_WINDOW_MILLIS = 2 * 60 * 60 * 1000L
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000
    private const val MINUTE_MILLIS = 60L * 1000

    fun minuteOfDay(nowMillis: Long, zoneOffsetMillis: Long): Int =
        (Math.floorMod(nowMillis + zoneOffsetMillis, DAY_MILLIS) / MINUTE_MILLIS).toInt()

    fun dayOfWeek(localDay: Long): Int = Math.floorMod(localDay + 3, 7L).toInt() + 1

    fun nextOccurrence(plan: ReminderPlan, rule: ReminderRule, nowMillis: Long, zoneOffsetMillis: Long): Long? {
        if (!plan.enabled || !rule.enabled || rule.days.isEmpty()) return null
        val normalized = plan.normalized()
        val currentDay = Math.floorDiv(nowMillis + zoneOffsetMillis, DAY_MILLIS)
        repeat(14) { offset ->
            val localDay = currentDay + offset
            if (rule.days.contains(dayOfWeek(localDay))) {
                val candidate = localDay * DAY_MILLIS + rule.minuteOfDay * MINUTE_MILLIS - zoneOffsetMillis
                if (candidate > nowMillis && !normalized.isQuietAt(candidate, zoneOffsetMillis)) return candidate
            }
        }
        return null
    }

    fun nextTriggerAt(plan: ReminderPlan, nowMillis: Long, zoneOffsetMillis: Long): Long? =
        plan.activeRules.mapNotNull { nextOccurrence(plan, it, nowMillis, zoneOffsetMillis) }.minOrNull()

    fun dueOccurrences(
        plan: ReminderPlan,
        scheduledAtMillis: Long,
        nowMillis: Long,
        zoneOffsetMillis: Long,
    ): List<ReminderOccurrence> = plan.activeRules
        .mapNotNull { rule -> nextOccurrence(plan, rule, scheduledAtMillis - 1, zoneOffsetMillis)?.let { ReminderOccurrence(rule, it) } }
        .filter { it.atMillis <= nowMillis && nowMillis - it.atMillis <= DELIVERY_WINDOW_MILLIS }
        .sortedWith(compareBy<ReminderOccurrence> { priority(it.rule.kind) }.thenBy { it.atMillis })

    fun inDeliveryWindow(atMillis: Long, nowMillis: Long): Boolean =
        atMillis > 0L && atMillis <= nowMillis && nowMillis - atMillis <= DELIVERY_WINDOW_MILLIS

    fun canSnooze(
        history: List<ReminderDelivery>,
        kind: ReminderKind,
        occurrenceAtMillis: Long,
        nowMillis: Long,
    ): Boolean = history.any {
        it.kind == kind && it.occurrenceAtMillis == occurrenceAtMillis &&
            inDeliveryWindow(it.deliveredAtMillis, nowMillis)
    }

    fun canDeliver(
        plan: ReminderPlan,
        history: List<ReminderDelivery>,
        occurrence: ReminderOccurrence,
        nowMillis: Long,
        zoneOffsetMillis: Long,
        snoozed: Boolean = false,
    ): Boolean {
        val normalized = plan.normalized()
        if (!normalized.enabled || !occurrence.rule.enabled || normalized.isQuietAt(nowMillis, zoneOffsetMillis)) return false
        val today = Math.floorDiv(nowMillis + zoneOffsetMillis, DAY_MILLIS)
        val deliveredToday = history.count {
            Math.floorDiv(it.deliveredAtMillis + zoneOffsetMillis, DAY_MILLIS) == today
        }
        if (deliveredToday >= normalized.dailyLimit) return false
        return snoozed || history.none {
            !it.snoozed && it.kind == occurrence.rule.kind && it.occurrenceAtMillis == occurrence.atMillis
        }
    }

    fun deliverableOccurrences(
        plan: ReminderPlan,
        history: List<ReminderDelivery>,
        scheduledAtMillis: Long,
        nowMillis: Long,
        zoneOffsetMillis: Long,
        conditions: Map<ReminderKind, ReminderCondition>,
    ): List<ReminderOccurrence> {
        var updatedHistory = history
        return dueOccurrences(plan, scheduledAtMillis, nowMillis, zoneOffsetMillis)
            .filter { conditions[it.rule.kind]?.available != false }
            .mapNotNull { occurrence ->
                if (!canDeliver(plan, updatedHistory, occurrence, nowMillis, zoneOffsetMillis)) {
                    null
                } else {
                    updatedHistory = recordDelivery(updatedHistory, occurrence, nowMillis)
                    occurrence
                }
            }
    }

    fun snoozeAt(plan: ReminderPlan, nowMillis: Long, zoneOffsetMillis: Long): Long {
        val normalized = plan.normalized()
        var candidate = nowMillis + normalized.snoozeMinutes * MINUTE_MILLIS
        repeat(1440) {
            if (!normalized.isQuietAt(candidate, zoneOffsetMillis)) return candidate
            candidate += MINUTE_MILLIS
        }
        return candidate
    }

    fun recordDelivery(
        history: List<ReminderDelivery>,
        occurrence: ReminderOccurrence,
        nowMillis: Long,
        snoozed: Boolean = false,
    ): List<ReminderDelivery> = (history + ReminderDelivery(
        kind = occurrence.rule.kind,
        occurrenceAtMillis = occurrence.atMillis,
        deliveredAtMillis = nowMillis,
        snoozed = snoozed,
    )).filter { it.deliveredAtMillis >= nowMillis - 8 * DAY_MILLIS }.sortedBy { it.deliveredAtMillis }

    private fun priority(kind: ReminderKind): Int = when (kind) {
        ReminderKind.DUE -> 0
        ReminderKind.DAILY_GOAL -> 1
        ReminderKind.NEW_WORDS -> 2
        ReminderKind.CUSTOM -> 3
    }
}
