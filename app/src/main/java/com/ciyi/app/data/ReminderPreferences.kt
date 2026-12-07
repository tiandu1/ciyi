package com.ciyi.app.data

import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderRule
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

object ReminderPreferences {
    const val PREFS_KEY = "reminders"
    private const val VERSION = 1

    fun encode(plan: ReminderPlan): String = toJson(plan, includeSwitches = true).toString()

    fun decode(raw: String?): ReminderPlan {
        if (raw.isNullOrBlank()) return ReminderPlan()
        val parsed = runCatching {
            val tokener = JSONTokener(raw)
            val value = tokener.nextValue()
            if (value !is JSONObject || tokener.nextClean() != '\u0000') null else value
        }.getOrNull() ?: return ReminderPlan()
        return fromJson(parsed)
    }

    fun backupJson(plan: ReminderPlan): JSONObject = toJson(plan, includeSwitches = false)

    fun fromJson(
        value: JSONObject?,
        fallback: ReminderPlan = ReminderPlan(),
        preserveSwitches: Boolean = false,
    ): ReminderPlan {
        if (value == null || value.length() == 0) return fallback.normalized()
        val current = fallback.normalized()
        val rulesJson = value.optJSONArray("rules")
        val rules = current.rules.map { rule ->
            val imported = rulesJson?.let { array ->
                (0 until array.length()).mapNotNull { index ->
                    runCatching { array.getJSONObject(index) }.getOrNull()
                }.lastOrNull {
                    runCatching { ReminderKind.valueOf(it.getString("kind")) }.getOrNull() == rule.kind
                }
            }
            if (imported == null) rule else rule.copy(
                enabled = if (preserveSwitches || !imported.has("enabled")) {
                    rule.enabled
                } else {
                    imported.optBoolean("enabled", rule.enabled)
                },
                minuteOfDay = if (imported.has("minute")) {
                    imported.optInt("minute", rule.minuteOfDay)
                } else {
                    rule.minuteOfDay
                },
                days = parseDays(imported.optJSONArray("days"), rule.days),
            )
        }
        return ReminderPlan(
            enabled = if (preserveSwitches || !value.has("enabled")) {
                current.enabled
            } else {
                value.optBoolean("enabled", current.enabled)
            },
            rules = rules,
            quietStartMinute = value.optInt("quietStart", current.quietStartMinute),
            quietEndMinute = value.optInt("quietEnd", current.quietEndMinute),
            dailyLimit = value.optInt("dailyLimit", current.dailyLimit),
            snoozeMinutes = value.optInt("snoozeMinutes", current.snoozeMinutes),
            sound = value.optBoolean("sound", current.sound),
            vibrate = value.optBoolean("vibrate", current.vibrate),
            pop = value.optBoolean("pop", current.pop),
        ).normalized()
    }

    fun fromLegacy(
        masterEnabled: Boolean,
        channelEnabled: Boolean,
        hour: Int,
        minute: Int,
        sound: Boolean,
        vibrate: Boolean,
        pop: Boolean,
    ): ReminderPlan {
        val due = ReminderRule(
            kind = ReminderKind.DUE,
            enabled = channelEnabled,
            minuteOfDay = hour.coerceIn(0, 23) * 60 + minute.coerceIn(0, 59),
        )
        return ReminderPlan(
            enabled = masterEnabled && channelEnabled,
            rules = ReminderPlan.defaultRules().map { if (it.kind == ReminderKind.DUE) due else it },
            sound = sound,
            vibrate = vibrate,
            pop = pop,
        ).normalized()
    }

    fun mergeLegacyBackup(
        current: ReminderPlan,
        hour: Int?,
        minute: Int?,
        sound: Boolean?,
        vibrate: Boolean?,
        pop: Boolean?,
    ): ReminderPlan {
        if (hour == null && minute == null && sound == null && vibrate == null && pop == null) {
            return current.normalized()
        }
        val normalized = current.normalized()
        val due = normalized.ruleFor(ReminderKind.DUE)
        val mergedMinute = if (hour != null || minute != null) {
            (hour?.coerceIn(0, 23) ?: due.minuteOfDay / 60) * 60 +
                (minute?.coerceIn(0, 59) ?: due.minuteOfDay % 60)
        } else {
            due.minuteOfDay
        }
        return normalized.copy(
            rules = normalized.rules.map { if (it.kind == ReminderKind.DUE) it.copy(minuteOfDay = mergedMinute) else it },
            sound = sound ?: normalized.sound,
            vibrate = vibrate ?: normalized.vibrate,
            pop = pop ?: normalized.pop,
        ).normalized()
    }

    private fun toJson(plan: ReminderPlan, includeSwitches: Boolean): JSONObject {
        val normalized = plan.normalized()
        return JSONObject().put("version", VERSION).apply {
            if (includeSwitches) put("enabled", normalized.enabled)
            put(
                "rules",
                JSONArray().apply {
                    normalized.rules.forEach { rule ->
                        put(
                            JSONObject()
                                .put("kind", rule.kind.name)
                                .apply { if (includeSwitches) put("enabled", rule.enabled) }
                                .put("minute", rule.minuteOfDay)
                                .put("days", JSONArray(rule.days.sorted()))
                        )
                    }
                }
            )
            put("quietStart", normalized.quietStartMinute)
            put("quietEnd", normalized.quietEndMinute)
            put("dailyLimit", normalized.dailyLimit)
            put("snoozeMinutes", normalized.snoozeMinutes)
            put("sound", normalized.sound)
            put("vibrate", normalized.vibrate)
            put("pop", normalized.pop)
        }
    }

    private fun parseDays(value: JSONArray?, fallback: Set<Int>): Set<Int> {
        if (value == null) return fallback
        return (0 until value.length()).mapNotNull { index ->
            runCatching { value.getInt(index) }.getOrNull()?.takeIf { it in 1..7 }
        }.toSet()
    }
}
