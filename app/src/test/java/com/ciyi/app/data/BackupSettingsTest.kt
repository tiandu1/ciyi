package com.ciyi.app.data

import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.RepeatMode
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSettingsTest {
    private val settings = Settings(
        showPhonetic = false,
        showPos = false,
        showMeaning = false,
        showExample = false,
        showMnemonic = false,
        showPersonalNote = false,
        hideMeaningFirst = false,
        autoInsertReview = false,
        repeatMode = RepeatMode.MINUTES,
        coreOnly = true,
        ttsRate = 0.7f,
        dailyNewLimit = 17,
        dailyReviewLimit = 29,
        newReviewMix = MixStep.NEW_HEAVY,
        dailyGoalWords = 42,
        dailyGoalMinutes = 36,
        dailyGoalMode = GoalMode.BOTH,
        dayBoundaryHour = 3,
        makeupQuota = 2,
        backlogIntensity = 4,
        strictMakeup = true,
        challengeEnabled = true,
        challengeDays = 14,
        challengeTargetWords = 321,
        reminders = ReminderPlan(
            rules = ReminderPlan.defaultRules().map {
                if (it.kind == ReminderKind.DUE) it.copy(minuteOfDay = 7 * 60 + 11) else it
            },
            sound = false,
            vibrate = true,
            pop = true,
        ),
        algoMode = AlgoMode.FSRS,
        spellShowLength = false,
        spellShowFirst = true,
        spellAutoAdvance = false,
        spellRequireRetry = false,
        spellUseSystemKeyboard = true,
        spellAutoSpeak = false,
        statistics = StatisticsPreferences(
            order = listOf(StatisticsModule.QUALITY, StatisticsModule.CALENDAR, StatisticsModule.TODAY,
                StatisticsModule.STREAK, StatisticsModule.COVERAGE, StatisticsModule.MILESTONES),
            hidden = setOf(StatisticsModule.COVERAGE),
            todayNew = false,
            calendarWeeks = 26,
            calendarMetric = CalendarMetric.TIME,
            weekStartsMonday = false,
            coverageAllBanks = true,
            coveragePreset = CoveragePreset.LONG_TERM,
            qualityDays = 90,
            qualitySpelling = false
        ),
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

    @Test fun backupProjectionContainsEveryMigratableSetting() {
        val json = settings.backupSettingsJson()
        val expected = setOf(
            "showPhonetic", "showPos", "showMeaning", "showExample", "showMnemonic", "showSenses", "showPersonalNote",
            "hideMeaningFirst", "autoInsertReview", "repeatMode", "coreOnly", "ttsRate", "dailyNewLimit",
            "dailyReviewLimit", "newReviewMix", "dailyGoalWords", "dailyGoalMinutes", "dailyGoalMode",
            "adaptiveSuggestionsEnabled", "recallDirection",
            "dayBoundaryHour", "makeupQuota", "backlogIntensity", "strictMakeup", "challengeEnabled",
            "challengeDays", "challengeTargetWords", "algoMode", "spellShowLength", "spellShowFirst",
            "spellAutoAdvance", "spellRequireRetry", "spellUseSystemKeyboard", "spellAutoSpeak",
            "reminders",
            "statistics", "cardDisplay", "autoBackup", "activityGoal"
        )
        assertEquals(expected, json.keys().asSequence().toSet())
        assertFalse(json.has("reminderMasterEnabled"))
        assertFalse(json.has("reminderEnabled"))
        assertFalse(json.has("reminderHour"))
        assertFalse(json.has("reminderMinute"))
        assertFalse(json.getJSONObject("reminders").has("enabled"))
        assertFalse(json.has("themeMode"))
        assertFalse(json.has("accentMode"))
    }

    @Test fun backupProjectionRoundTripsWithoutLosingSettings() {
        val json = settings.backupSettingsJson()
        assertEquals(settings, ImportedSettings.merge(Settings(), json))
        assertEquals(17, json.getInt("dailyNewLimit"))
        assertEquals(29, json.getInt("dailyReviewLimit"))
        assertEquals(0.7, json.getDouble("ttsRate"), 0.001)
        assertEquals(settings.statistics, StatisticsPreferences.fromJson(json.getJSONObject("statistics")))
        assertEquals(settings.cardDisplay.normalized(), CardDisplayPreferences.fromJson(json.getJSONObject("cardDisplay")))
        assertEquals(settings.autoBackup, AutoBackupPreferences.fromJson(json.getJSONObject("autoBackup")))
        assertEquals(settings.activityGoal, ActivityGoalPreferences.fromJson(json.getJSONObject("activityGoal")))
        assertFalse(json.has(ActivityGoalTimeline.PREFS_KEY))
    }

    @Test fun snapshotCanUseTheDatabaseAlgorithmAsTheAuthority() {
        val json = settings.backupSettingsJson(AlgoMode.SM2.name)
        assertEquals(AlgoMode.SM2.name, json.getString("algoMode"))
        assertEquals(AlgoMode.SM2, ImportedSettings.algorithm(json, AlgoMode.FSRS))
        assertTrue(json.getJSONObject("cardDisplay").getBoolean("autoSpeak"))
    }
}
