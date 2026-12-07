package com.ciyi.app.data

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalSettingsSnapshotTest {
    private val changed = Settings(
        showPhonetic = false,
        showPos = false,
        showMeaning = false,
        showExample = false,
        showMnemonic = false,
        showSenses = false,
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
        backlogIntensity = Backlog.MAX_INTENSITY,
        strictMakeup = true,
        challengeEnabled = true,
        challengeDays = 14,
        challengeTargetWords = 321,
        reminders = ReminderPlan(
            enabled = true,
            rules = ReminderPlan.defaultRules().map {
                if (it.kind == ReminderKind.DUE) it.copy(enabled = true, minuteOfDay = 7 * 60 + 11) else it
            },
            quietStartMinute = 23 * 60,
            quietEndMinute = 6 * 60,
            dailyLimit = 2,
            snoozeMinutes = 15,
            sound = false,
            vibrate = true,
            pop = true,
        ),
        themeMode = ThemeMode.DARK,
        accentMode = AccentMode.PLUM,
        algoMode = AlgoMode.FSRS,
        spellShowLength = false,
        spellShowFirst = true,
        spellAutoAdvance = false,
        spellRequireRetry = false,
        spellUseSystemKeyboard = true,
        spellAutoSpeak = false,
        statistics = StatisticsPreferences(
            order = listOf(
                StatisticsModule.QUALITY, StatisticsModule.CALENDAR, StatisticsModule.TODAY,
                StatisticsModule.STREAK, StatisticsModule.COVERAGE, StatisticsModule.MILESTONES,
            ),
            hidden = setOf(StatisticsModule.COVERAGE, StatisticsModule.MILESTONES),
            todayNew = false,
            calendarWeeks = 26,
            calendarMetric = CalendarMetric.TIME,
            weekStartsMonday = false,
            coverageAllBanks = true,
            coveragePreset = CoveragePreset.LONG_TERM,
            qualityDays = 90,
            qualitySpelling = false,
        ),
        cardDisplay = CardDisplayPreferences(
            order = listOf(
                CardField.MNEMONIC, CardField.MEANING, CardField.PHONETIC,
                CardField.PART_OF_SPEECH, CardField.EXAMPLE, CardField.PERSONAL_NOTE,
            ),
            density = CardDensity.ROOMY,
            autoSpeak = true,
        ),
        autoBackup = AutoBackupPreferences(enabled = false, keepCount = 8),
        activityGoal = ActivityGoalPreferences(
            enabled = true,
            newWordWeight = 2,
            reviewWeight = 3,
            practiceWeight = 4,
            includeSpelling = true,
            spellingWeight = 5,
        ),
    )

    @Test fun legacyFlatSettingsDecodeWithoutLosingValues() {
        val values = LocalSettingsSnapshot.encode(changed) - LocalSettingsSnapshot.VERSION_KEY
        val decoded = LocalSettingsSnapshot.decode(values)
        assertEquals(changed, decoded)
        assertFalse(decoded.showPhonetic)
        assertEquals(17, decoded.dailyNewLimit)
        assertEquals(29, decoded.dailyReviewLimit)
        assertEquals(3, decoded.dayBoundaryHour)
        assertEquals(321, decoded.challengeTargetWords)
        assertEquals(8, decoded.autoBackup.keepCount)
        assertEquals(5, decoded.activityGoal.spellingWeight)
    }

    @Test fun legacyReminderKeysMigrateAndStructuredJsonTakesPrecedence() {
        val legacy = mapOf(
            "reminder_master_enabled" to true,
            "reminder_enabled" to true,
            "reminder_hour" to 21,
            "reminder_minute" to 34,
            "reminder_sound" to false,
            "reminder_vibrate" to true,
            "reminder_pop" to true,
        )
        val migrated = LocalSettingsSnapshot.decode(legacy).reminders
        assertTrue(migrated.enabled)
        assertTrue(migrated.ruleFor(ReminderKind.DUE).enabled)
        assertEquals(21 * 60 + 34, migrated.ruleFor(ReminderKind.DUE).minuteOfDay)
        assertFalse(migrated.sound)
        assertTrue(migrated.vibrate)
        assertTrue(migrated.pop)
        assertTrue(migrated.rules.filter { it.kind != ReminderKind.DUE }.none { it.enabled })

        val structured = legacy + (ReminderPreferences.PREFS_KEY to ReminderPreferences.encode(changed.reminders))
        assertEquals(changed.reminders, LocalSettingsSnapshot.decode(structured).reminders)
    }

    @Test fun legacyMasterAbsenceFollowsChannelButExplicitFalseWins() {
        val channelOnly = mapOf("reminder_enabled" to true)
        assertTrue(LocalSettingsSnapshot.decode(channelOnly).reminders.enabled)
        val explicitOff = channelOnly + ("reminder_master_enabled" to false)
        assertFalse(LocalSettingsSnapshot.decode(explicitOff).reminders.enabled)
    }

    @Test fun wrongTypesInvalidNamesAndBrokenJsonFallBackSafely() {
        val values = mapOf(
            "show_phonetic" to "false",
            "repeat_mode" to "NOT_A_MODE",
            "theme_mode" to "NOT_A_THEME",
            "accent_mode" to "NOT_AN_ACCENT",
            "algo_mode" to "NOT_AN_ALGORITHM",
            "daily_goal_mode" to "NOT_A_GOAL",
            "study_mix" to "NOT_A_MIX",
            "tts_rate" to Double.NaN,
            "statistics" to "{broken",
            "card_display" to "[]",
            "auto_backup" to "{broken",
            "activity_goal" to "[]",
            ReminderPreferences.PREFS_KEY to "{broken",
        )
        val decoded = LocalSettingsSnapshot.decode(values)
        val defaults = Settings()
        assertEquals(defaults.showPhonetic, decoded.showPhonetic)
        assertEquals(defaults.repeatMode, decoded.repeatMode)
        assertEquals(defaults.themeMode, decoded.themeMode)
        assertEquals(defaults.accentMode, decoded.accentMode)
        assertEquals(defaults.algoMode, decoded.algoMode)
        assertEquals(defaults.dailyGoalMode, decoded.dailyGoalMode)
        assertEquals(defaults.newReviewMix, decoded.newReviewMix)
        assertEquals(defaults.ttsRate, decoded.ttsRate, 0.0f)
        assertEquals(defaults.statistics, decoded.statistics)
        assertEquals(defaults.cardDisplay, decoded.cardDisplay)
        assertEquals(defaults.autoBackup, decoded.autoBackup)
        assertEquals(defaults.activityGoal, decoded.activityGoal)
        assertEquals(defaults.reminders, decoded.reminders)
    }

    @Test fun numericSettingsUseTheirExistingRanges() {
        val decoded = LocalSettingsSnapshot.decode(
            mapOf(
                "daily_goal_words" to -5,
                "daily_goal_minutes" to 999,
                "day_boundary_hour" to 30,
                "makeup_quota" to -1,
                "backlog_intensity" to 99,
                "challenge_days" to 0,
                "challenge_target_words" to 200000,
            )
        )
        assertEquals(0, decoded.dailyGoalWords)
        assertEquals(600, decoded.dailyGoalMinutes)
        assertEquals(23, decoded.dayBoundaryHour)
        assertEquals(0, decoded.makeupQuota)
        assertEquals(Backlog.MAX_INTENSITY, decoded.backlogIntensity)
        assertEquals(1, decoded.challengeDays)
        assertEquals(100000, decoded.challengeTargetWords)
    }

    @Test fun encodeDecodeRoundTripsEverySetting() {
        assertEquals(changed, LocalSettingsSnapshot.decode(LocalSettingsSnapshot.encode(changed)))
    }

    @Test fun migrationCanonicalizesLegacyValuesPreservesUnknownKeysAndIsIdempotent() {
        val unknownKey = "__CIYI_LOCAL_SETTING_NEVER_EXISTS__"
        val original = mapOf(
            "show_phonetic" to false,
            "daily_goal_words" to 42,
            "reminder_enabled" to true,
            unknownKey to "keep-me",
        )
        val migration = LocalSettingsSnapshot.migrate(original)
        assertNotNull(migration)
        val migrated = original + migration!!.values
        assertEquals("keep-me", migrated[unknownKey])
        assertEquals(LocalSettingsSnapshot.VERSION, migrated[LocalSettingsSnapshot.VERSION_KEY])
        assertEquals(42, LocalSettingsSnapshot.decode(migrated).dailyGoalWords)
        assertTrue(LocalSettingsSnapshot.decode(migrated).reminders.enabled)
        assertNull(LocalSettingsSnapshot.migrate(migrated))
    }

    @Test fun pristineInstallAndUnrelatedKeysDoNotTriggerMigration() {
        assertNull(LocalSettingsSnapshot.migrate(emptyMap()))
        assertNull(LocalSettingsSnapshot.migrate(mapOf(SetupGuidePolicy.SEEN_KEY to true)))
        assertNull(LocalSettingsSnapshot.migrate(mapOf(ActivityGoalTimeline.PREFS_KEY to "[]")))
        assertNull(LocalSettingsSnapshot.migrate(mapOf("__CIYI_LOCAL_SETTING_NEVER_EXISTS__" to true)))
    }

    @Test fun futureSnapshotVersionIsNeverDowngraded() {
        val future = mapOf(
            LocalSettingsSnapshot.VERSION_KEY to LocalSettingsSnapshot.VERSION + 1,
            "show_phonetic" to false,
        )
        assertNull(LocalSettingsSnapshot.migrate(future))
        assertFalse(LocalSettingsSnapshot.decode(future).showPhonetic)
        val farFuture = future + (LocalSettingsSnapshot.VERSION_KEY to Long.MAX_VALUE)
        assertNull(LocalSettingsSnapshot.migrate(farFuture))
    }

    @Test fun presetSwitchAfterMigrationKeepsLocalAndNonLearningPreferences() {
        val migrated = LocalSettingsSnapshot.decode(
            LocalSettingsSnapshot.migrate(
                LocalSettingsSnapshot.encode(changed) - LocalSettingsSnapshot.VERSION_KEY
            )!!.values
        )
        val applied = SettingsPresets.apply("light", migrated)
        assertEquals(migrated.algoMode, applied.algoMode)
        assertEquals(migrated.reminders, applied.reminders)
        assertEquals(migrated.themeMode, applied.themeMode)
        assertEquals(migrated.accentMode, applied.accentMode)
        assertEquals(migrated.statistics, applied.statistics)
        assertEquals(migrated.cardDisplay, applied.cardDisplay)
        assertEquals(migrated.autoBackup, applied.autoBackup)
        assertEquals(migrated.activityGoal, applied.activityGoal)
    }
}
