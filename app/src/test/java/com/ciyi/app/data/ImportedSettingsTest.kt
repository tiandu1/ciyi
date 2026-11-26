package com.ciyi.app.data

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
        reminderMasterEnabled = true,
        reminderEnabled = false,
        reminderHour = 7,
        reminderMinute = 11,
        reminderSound = false,
        themeMode = ThemeMode.DARK,
        accentMode = AccentMode.PLUM,
        algoMode = AlgoMode.FSRS,
        statistics = StatisticsPreferences(todayNew = false, todayReview = false, calendarWeeks = 26)
    )

    @Test fun missingKeysKeepCurrentValuesAndEmptySettingsAreNoOp() {
        assertSame(current, ImportedSettings.merge(current, JSONObject()))
        val merged = ImportedSettings.merge(current, JSONObject().put("showPos", false))
        assertFalse(merged.showPhonetic)
        assertFalse(merged.showPos)
        assertEquals(42, merged.dailyGoalWords)
        assertEquals(current.statistics, merged.statistics)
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
        assertTrue(merged.reminderMasterEnabled)
        assertFalse(merged.reminderEnabled)
        assertEquals(21, merged.reminderHour)
        assertEquals(34, merged.reminderMinute)
        assertTrue(merged.reminderSound)
        assertEquals(ThemeMode.DARK, merged.themeMode)
        assertEquals(AccentMode.PLUM, merged.accentMode)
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
        assertEquals(23, merged.reminderHour)
        assertEquals(0, merged.reminderMinute)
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
