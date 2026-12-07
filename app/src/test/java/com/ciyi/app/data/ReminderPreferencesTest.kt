package com.ciyi.app.data

import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderRule
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderPreferencesTest {
    private val enabledPlan = ReminderPlan(
        enabled = true,
        rules = ReminderPlan.defaultRules().mapIndexed { index, rule ->
            rule.copy(enabled = true, minuteOfDay = 60 + index)
        },
        quietStartMinute = 23 * 60,
        quietEndMinute = 7 * 60,
        dailyLimit = 6,
        snoozeMinutes = 15,
        sound = false,
        vibrate = true,
        pop = true,
    )

    @Test fun missingOrMalformedLocalJsonStartsSilent() {
        listOf(null, "", "{", "{} trailing", "[]").forEach { raw ->
            assertEquals(ReminderPlan(), ReminderPreferences.decode(raw))
        }
    }

    @Test fun localRoundTripKeepsEverySwitchAndParameter() {
        assertEquals(enabledPlan.normalized(), ReminderPreferences.decode(ReminderPreferences.encode(enabledPlan)))
    }

    @Test fun unknownKindsAndFieldsAreIgnoredAndNumbersAreClamped() {
        val value = JSONObject(ReminderPreferences.encode(enabledPlan)).apply {
            put("futureField", "ignored")
            put("quietStart", -10)
            put("quietEnd", 9999)
            put("dailyLimit", 0)
            put("snoozeMinutes", 999)
            put(
                "rules",
                org.json.JSONArray().apply {
                    put(JSONObject().put("kind", "NOT_A_KIND").put("enabled", true).put("minute", 10))
                    put(JSONObject().put("kind", "DUE").put("minute", 2000).put("days", org.json.JSONArray().put(9).put(2)))
                }
            )
        }
        val decoded = ReminderPreferences.fromJson(value, enabledPlan)
        assertEquals(0, decoded.quietStartMinute)
        assertEquals(1439, decoded.quietEndMinute)
        assertEquals(1, decoded.dailyLimit)
        assertEquals(120, decoded.snoozeMinutes)
        assertEquals(1439, decoded.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertEquals(setOf(2), decoded.ruleFor(ReminderKind.DUE).days)
        assertTrue(decoded.ruleFor(ReminderKind.DAILY_GOAL).enabled)
    }

    @Test fun backupContainsParametersButNoMasterOrRuleSwitches() {
        val json = ReminderPreferences.backupJson(enabledPlan)
        assertFalse(json.has("enabled"))
        val rules = json.getJSONArray("rules")
        assertEquals(4, rules.length())
        (0 until rules.length()).forEach { index ->
            assertFalse(rules.getJSONObject(index).has("enabled"))
            assertTrue(rules.getJSONObject(index).has("kind"))
            assertTrue(rules.getJSONObject(index).has("minute"))
            assertTrue(rules.getJSONObject(index).has("days"))
        }
    }

    @Test fun importingBackupNeverTurnsOnASilentDevice() {
        val imported = ReminderPreferences.fromJson(
            ReminderPreferences.backupJson(enabledPlan),
            fallback = ReminderPlan(),
            preserveSwitches = true,
        )
        assertFalse(imported.enabled)
        assertTrue(imported.activeRules.isEmpty())
        assertTrue(imported.rules.none { it.enabled })
        assertEquals(enabledPlan.quietStartMinute, imported.quietStartMinute)
        assertEquals(enabledPlan.ruleFor(ReminderKind.NEW_WORDS).minuteOfDay, imported.ruleFor(ReminderKind.NEW_WORDS).minuteOfDay)
    }

    @Test fun importingBackupKeepsEachExistingRuleSwitch() {
        val current = ReminderPlan(
            enabled = true,
            rules = ReminderPlan.defaultRules().map { it.copy(enabled = it.kind == ReminderKind.DUE) },
        )
        val imported = ReminderPreferences.fromJson(
            ReminderPreferences.backupJson(enabledPlan),
            fallback = current,
            preserveSwitches = true,
        )
        assertTrue(imported.enabled)
        assertEquals(setOf(ReminderKind.DUE), imported.rules.filter { it.enabled }.map { it.kind }.toSet())
    }

    @Test fun legacyDailyPreferenceMigratesOnlyTheDueRule() {
        val migrated = ReminderPreferences.fromLegacy(
            masterEnabled = true,
            channelEnabled = true,
            hour = 7,
            minute = 11,
            sound = false,
            vibrate = true,
            pop = true,
        )
        assertTrue(migrated.enabled)
        assertEquals(listOf(ReminderKind.DUE), migrated.rules.filter { it.enabled }.map { it.kind })
        assertEquals(7 * 60 + 11, migrated.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertFalse(migrated.sound)
        assertTrue(migrated.vibrate)
        assertTrue(migrated.pop)
        assertEquals(ReminderPlan.defaultMinute(ReminderKind.CUSTOM), migrated.ruleFor(ReminderKind.CUSTOM).minuteOfDay)
    }

    @Test fun legacyBackupMergeUpdatesParametersWithoutChangingSwitches() {
        val current = enabledPlan.copy(
            rules = enabledPlan.rules.map { it.copy(enabled = it.kind == ReminderKind.DAILY_GOAL) },
        )
        val merged = ReminderPreferences.mergeLegacyBackup(
            current = current,
            hour = 40,
            minute = -2,
            sound = true,
            vibrate = null,
            pop = false,
        )
        assertTrue(merged.enabled)
        assertEquals(setOf(ReminderKind.DAILY_GOAL), merged.rules.filter { it.enabled }.map { it.kind }.toSet())
        assertEquals(23 * 60, merged.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertTrue(merged.sound)
        assertTrue(merged.vibrate)
        assertFalse(merged.pop)
    }

    @Test fun emptyImportedObjectIsANoOp() {
        val current = enabledPlan.copy(rules = listOf(ReminderRule(ReminderKind.DUE, enabled = true)))
        assertEquals(current.normalized(), ReminderPreferences.fromJson(JSONObject(), current, preserveSwitches = true))
    }
}
