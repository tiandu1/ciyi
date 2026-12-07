package com.ciyi.app.data

import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.RepeatMode
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ImportedSettingsTest {
    private val current = Settings(
        showPhonetic = false,
        showPos = true,
        repeatMode = RepeatMode.MINUTES,
        ttsRate = 0.7f,
        dailyGoalWords = 42,
        dayBoundaryHour = 3,
        reminders = ReminderPlan(
            enabled = true,
            rules = ReminderPlan.defaultRules().map {
                if (it.kind == ReminderKind.DUE) it.copy(minuteOfDay = 7 * 60 + 11) else it
            },
            sound = false,
        ),
        themeMode = ThemeMode.DARK,
        accentMode = AccentMode.PLUM,
        algoMode = AlgoMode.FSRS,
        statistics = StatisticsPreferences(todayNew = false, todayReview = false, calendarWeeks = 26),
        cardDisplay = CardDisplayPreferences(
            order = listOf(CardField.MNEMONIC, CardField.MEANING, CardField.PHONETIC,
                CardField.PART_OF_SPEECH, CardField.EXAMPLE, CardField.PERSONAL_NOTE),
            density = CardDensity.ROOMY,
            autoSpeak = true
        ),
        autoBackup = AutoBackupPreferences(enabled = false, keepCount = 8),
        activityGoal = ActivityGoalPreferences(
            enabled = true,
            newWordWeight = 2,
            reviewWeight = 3,
            practiceWeight = 4,
            includeSpelling = true,
            spellingWeight = 5,
        )
    )

    @Test fun missingKeysKeepCurrentValuesAndEmptySettingsAreNoOp() {
        assertSame(current, ImportedSettings.merge(current, JSONObject()))
        val merged = ImportedSettings.merge(current, JSONObject().put("showPos", false))
        assertFalse(merged.showPhonetic)
        assertFalse(merged.showPos)
        assertEquals(42, merged.dailyGoalWords)
        assertEquals(current.statistics, merged.statistics)
        assertEquals(current.cardDisplay, merged.cardDisplay)
        assertEquals(current.autoBackup, merged.autoBackup)
        assertEquals(current.activityGoal, merged.activityGoal)
    }

    @Test fun displayAndBackupPreferencesMergeAndNormalizeImportedValues() {
        val imported = CardDisplayPreferences(
            order = listOf(CardField.EXAMPLE, CardField.EXAMPLE),
            density = CardDensity.COMPACT,
            autoSpeak = false
        )
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("cardDisplay", imported.toJson())
            .put("autoBackup", JSONObject().put("enabled", true).put("keepCount", 999)))
        assertEquals(imported.normalized(), merged.cardDisplay)
        assertEquals(AutoBackupPreferences(enabled = true, keepCount = 20), merged.autoBackup)
        assertEquals(AlgoMode.FSRS, merged.algoMode)
    }

    @Test fun localReminderSwitchesThemeAndAccentAreNeverImported() {
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("reminderMasterEnabled", false)
            .put("reminderEnabled", true)
            .put("reminderHour", 21)
            .put("reminderMinute", 34)
            .put("reminderSound", true)
            .put("themeMode", "LIGHT")
            .put("accentMode", "SAGE")
        )
        assertTrue(merged.reminders.enabled)
        assertTrue(merged.reminders.rules.none { it.enabled })
        assertEquals(21 * 60 + 34, merged.reminders.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertTrue(merged.reminders.sound)
        assertEquals(ThemeMode.DARK, merged.themeMode)
        assertEquals(AccentMode.PLUM, merged.accentMode)
    }

    @Test fun structuredReminderBackupAlsoKeepsLocalSwitches() {
        val imported = ReminderPlan(
            enabled = true,
            rules = ReminderPlan.defaultRules().map { it.copy(enabled = true, minuteOfDay = 9 * 60) },
            vibrate = true,
        )
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("reminders", ReminderPreferences.backupJson(imported))
        )
        assertTrue(merged.reminders.enabled)
        assertTrue(merged.reminders.rules.none { it.enabled })
        assertEquals(9 * 60, merged.reminders.ruleFor(ReminderKind.NEW_WORDS).minuteOfDay)
        assertTrue(merged.reminders.vibrate)
    }

    @Test fun recoveryKeepsTheDatabaseAlgorithmWhileApplyingOtherSettings() {
        val merged = ImportedSettings.mergeRecovery(current, JSONObject()
            .put("algoMode", AlgoMode.SM2.name)
            .put("showPos", false)
        )
        assertEquals(AlgoMode.FSRS, merged.algoMode)
        assertFalse(merged.showPos)
    }

    @Test fun invalidEnumsFallBackInsteadOfAbortingRecovery() {
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("repeatMode", "NOT_A_MODE")
            .put("algoMode", "NOT_AN_ALGORITHM")
            .put("dailyGoalMode", "NOT_A_GOAL")
        )
        assertEquals(RepeatMode.MINUTES, merged.repeatMode)
        assertEquals(AlgoMode.FSRS, merged.algoMode)
        assertEquals(current.dailyGoalMode, merged.dailyGoalMode)
        assertEquals(AlgoMode.FSRS, ImportedSettings.algorithm(JSONObject().put("algoMode", "bad"), AlgoMode.FSRS))
    }

    @Test fun importedNumbersAreClampedToTheirExistingRanges() {
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("ttsRate", 9.0)
            .put("dailyGoalWords", -5)
            .put("dailyGoalMinutes", 999)
            .put("dayBoundaryHour", 30)
            .put("makeupQuota", -1)
            .put("challengeDays", 0)
            .put("challengeTargetWords", 200000)
            .put("reminderHour", 40)
            .put("reminderMinute", -2)
        )
        assertEquals(1.2f, merged.ttsRate, 0.001f)
        assertEquals(0, merged.dailyGoalWords)
        assertEquals(600, merged.dailyGoalMinutes)
        assertEquals(23, merged.dayBoundaryHour)
        assertEquals(0, merged.makeupQuota)
        assertEquals(1, merged.challengeDays)
        assertEquals(100000, merged.challengeTargetWords)
        assertEquals(23 * 60, merged.reminders.ruleFor(ReminderKind.DUE).minuteOfDay)
    }

    @Test fun partialLegacyStatisticsKeepUnmentionedCurrentChoices() {
        val merged = ImportedSettings.merge(current, JSONObject()
            .put("statistics", JSONObject().put("todayNew", true).put("calendarWeeks", 99))
        )
        assertTrue(merged.statistics.todayNew)
        assertEquals(26, merged.statistics.calendarWeeks)
        assertFalse(merged.statistics.todayReview)
    }

    @Test fun challengeStartDayUsesImportedBoundaryOnlyOnOffToOn() {
        val imported = current.copy(challengeEnabled = true, dayBoundaryHour = 5)
        val boundaries = mutableListOf<Int>()
        val day = ImportedSettings.challengeStartDay(current, imported) { boundary ->
            boundaries += boundary
            1234L
        }
        assertEquals(1234L, day)
        assertEquals(listOf(5), boundaries)
        assertEquals(-1L, ImportedSettings.challengeStartDay(imported, imported) { error("already enabled") })
    }
}
