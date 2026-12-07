package com.ciyi.app.data

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class SettingsPresetsTest {
    private val defaults = Settings()
    private val changed = Settings(
        showPhonetic = false,
        showPos = false,
        showMeaning = false,
        showExample = false,
        showMnemonic = false,
        hideMeaningFirst = false,
        autoInsertReview = false,
        repeatMode = RepeatMode.MINUTES,
        coreOnly = true,
        ttsRate = 1.2f,
        dailyNewLimit = 50,
        dailyReviewLimit = 100,
        newReviewMix = MixStep.NEW_ONLY,
        dailyGoalWords = 50,
        dailyGoalMinutes = 60,
        dailyGoalMode = GoalMode.BOTH,
        dayBoundaryHour = 4,
        makeupQuota = 0,
        backlogIntensity = Backlog.MAX_INTENSITY,
        strictMakeup = true,
        challengeEnabled = true,
        challengeDays = 7,
        challengeTargetWords = 1000,
        reminders = ReminderPlan(
            enabled = true,
            rules = ReminderPlan.defaultRules().map {
                if (it.kind == ReminderKind.DUE) it.copy(enabled = true, minuteOfDay = 8 * 60 + 15) else it
            },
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
            order = listOf(StatisticsModule.QUALITY, StatisticsModule.TODAY),
            hidden = setOf(StatisticsModule.TODAY),
            todayNew = false,
            calendarWeeks = 26,
            calendarMetric = CalendarMetric.TIME,
            weekStartsMonday = false,
            coverageAllBanks = true,
            coveragePreset = CoveragePreset.LONG_TERM,
            qualityDays = 90,
            qualitySpelling = false,
            qualityExpanded = true,
        ),
        showPersonalNote = false,
        cardDisplay = CardDisplayPreferences(
            order = listOf(CardField.MNEMONIC, CardField.MEANING),
            density = CardDensity.ROOMY,
            autoSpeak = true
        ),
        autoBackup = AutoBackupPreferences(enabled = false, keepCount = 8),
    )

    @Test fun presetIdsAreUniqueAndDefaultsMatchBalanced() {
        assertEquals(listOf("light", "balanced", "focus"), SettingsPresets.ALL.map { it.id })
        assertEquals(SettingsPresets.ALL.size, SettingsPresets.ALL.map { it.id }.distinct().size)
        assertEquals(SettingsPresets.find("balanced"), SettingsPresets.current(defaults))
    }

    @Test fun everyPresetChangesOnlyTheLearningWhitelist() {
        SettingsPresets.ALL.forEach { preset ->
            val p = preset.preferences
            val expected = changed.copy(
                dailyGoalMode = p.dailyGoalMode,
                dailyGoalWords = p.dailyGoalWords,
                dailyGoalMinutes = p.dailyGoalMinutes,
                dailyNewLimit = p.dailyNewLimit,
                dailyReviewLimit = p.dailyReviewLimit,
                newReviewMix = p.newReviewMix,
                hideMeaningFirst = p.hideMeaningFirst,
                autoInsertReview = p.autoInsertReview,
                repeatMode = p.repeatMode,
                spellShowLength = p.spellShowLength,
                spellShowFirst = p.spellShowFirst,
                spellAutoAdvance = p.spellAutoAdvance,
                spellRequireRetry = p.spellRequireRetry,
                backlogIntensity = p.backlogIntensity,
            )
            assertEquals(preset.id, expected, SettingsPresets.apply(preset.id, changed))
        }
    }

    @Test fun presetsKeepAlgorithmRemindersAppearanceChallengesAndStatistics() {
        SettingsPresets.ALL.forEach { preset ->
            val applied = SettingsPresets.apply(preset.id, changed)
            assertEquals(preset.id, changed.algoMode, applied.algoMode)
            assertEquals(preset.id, changed.reminders, applied.reminders)
            assertEquals(preset.id, changed.themeMode, applied.themeMode)
            assertEquals(preset.id, changed.accentMode, applied.accentMode)
            assertEquals(preset.id, changed.challengeEnabled, applied.challengeEnabled)
            assertEquals(preset.id, changed.challengeDays, applied.challengeDays)
            assertEquals(preset.id, changed.challengeTargetWords, applied.challengeTargetWords)
            assertEquals(preset.id, changed.statistics, applied.statistics)
            assertEquals(preset.id, changed.strictMakeup, applied.strictMakeup)
            assertEquals(preset.id, changed.dayBoundaryHour, applied.dayBoundaryHour)
            assertEquals(preset.id, changed.makeupQuota, applied.makeupQuota)
            assertEquals(preset.id, changed.coreOnly, applied.coreOnly)
            assertEquals(preset.id, changed.spellUseSystemKeyboard, applied.spellUseSystemKeyboard)
            assertEquals(preset.id, changed.spellAutoSpeak, applied.spellAutoSpeak)
            assertEquals(preset.id, changed.cardDisplay, applied.cardDisplay)
            assertEquals(preset.id, changed.autoBackup, applied.autoBackup)
        }
    }

    @Test fun currentPresetBecomesCustomAfterAnyWhitelistedFieldChanges() {
        SettingsPresets.ALL.forEach { preset ->
            val applied = SettingsPresets.apply(preset.id, defaults)
            assertEquals(preset.id, preset, SettingsPresets.current(applied))
            assertNull(SettingsPresets.current(applied.copy(spellShowFirst = !applied.spellShowFirst)))
        }
    }

    @Test fun applyingTheSamePresetIsIdempotent() {
        SettingsPresets.ALL.forEach { preset ->
            val once = SettingsPresets.apply(preset.id, changed)
            assertEquals(preset.id, once, SettingsPresets.apply(preset.id, once))
        }
    }

    @Test fun unknownPresetIdIsANoOpAndNegativeControlCannotResolve() {
        val missing = "__CIYI_SETTINGS_PRESET_NEVER_EXISTS__"
        assertSame(changed, SettingsPresets.apply(missing, changed))
        assertNull(SettingsPresets.find(missing))
        assertFalse(SettingsPresets.ALL.any { it.id == missing })
    }

    @Test fun guideDataCheckDetectsFoldersAndEveryUserActivityTable() {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { conn ->
            val activityTables = listOf(
                "progress", "review_log", "learning_events", "spell_log", "folder_items",
                "personal_word_content", "achievement_unlocks", "streak_makeups", "undo_stack"
            )
            conn.createStatement().use { st ->
                st.execute("CREATE TABLE banks(builtin INTEGER)")
                st.execute("CREATE TABLE card_folders(name TEXT, is_default INTEGER)")
                activityTables.forEach { st.execute("CREATE TABLE $it(value INTEGER)") }
                st.execute(
                    "INSERT INTO card_folders(name,is_default) VALUES('${MigrationV5.DEFAULT_FOLDER_NAME}',1)"
                )
                st.execute("INSERT INTO banks(builtin) VALUES(1)")
            }
            assertFalse(userDataExists(conn, USER_DATA_EXISTS_SQL))

            conn.createStatement().use { st ->
                st.execute("INSERT INTO banks(builtin) VALUES(0)")
            }
            assertTrue(userDataExists(conn, USER_DATA_EXISTS_SQL))
            conn.createStatement().use { it.execute("DELETE FROM banks WHERE builtin=0") }
            assertFalse(userDataExists(conn, USER_DATA_EXISTS_SQL))

            conn.createStatement().use { st ->
                st.execute("INSERT INTO card_folders(name,is_default) VALUES('空自定义夹',0)")
            }
            assertTrue(userDataExists(conn, USER_DATA_EXISTS_SQL))
            val withoutFolderCheck = USER_DATA_EXISTS_SQL.replace(
                "EXISTS(SELECT 1 FROM card_folders WHERE is_default=0 OR name != '${MigrationV5.DEFAULT_FOLDER_NAME}')",
                "0"
            )
            assertFalse(userDataExists(conn, withoutFolderCheck))
            conn.createStatement().use { it.execute("DELETE FROM card_folders WHERE is_default=0") }
            assertFalse(userDataExists(conn, USER_DATA_EXISTS_SQL))

            conn.createStatement().use {
                it.execute("UPDATE card_folders SET name='改名的默认夹' WHERE is_default=1")
            }
            assertTrue(userDataExists(conn, USER_DATA_EXISTS_SQL))
            conn.createStatement().use {
                it.execute("UPDATE card_folders SET name='${MigrationV5.DEFAULT_FOLDER_NAME}' WHERE is_default=1")
            }
            assertFalse(userDataExists(conn, USER_DATA_EXISTS_SQL))

            activityTables.forEach { table ->
                conn.createStatement().use { it.execute("INSERT INTO $table(value) VALUES(1)") }
                assertTrue(table, userDataExists(conn, USER_DATA_EXISTS_SQL))
                conn.createStatement().use { it.execute("DELETE FROM $table") }
                assertFalse(table, userDataExists(conn, USER_DATA_EXISTS_SQL))
            }
        }
    }

    @Test fun guideOnlyShowsForAnUnseenPristineInstallWithoutUserData() {
        assertTrue(SetupGuidePolicy.shouldShow(seen = false, hasUserData = false, settings = defaults))
        assertFalse(SetupGuidePolicy.shouldShow(seen = true, hasUserData = false, settings = defaults))
        assertFalse(SetupGuidePolicy.shouldShow(seen = false, hasUserData = true, settings = defaults))
        assertFalse(SetupGuidePolicy.shouldShow(seen = false, hasUserData = false, settings = changed))
        assertFalse(SetupGuidePolicy.shouldShow(seen = false, hasUserData = true, settings = changed))
    }

    @Test fun guideEligibilityRejectsEveryNonPristineCase() {
        val blocked = listOf(
            SetupGuidePolicy.shouldShow(seen = true, hasUserData = false, settings = defaults),
            SetupGuidePolicy.shouldShow(seen = false, hasUserData = true, settings = defaults),
            SetupGuidePolicy.shouldShow(seen = false, hasUserData = false, settings = changed),
        )
        assertTrue("every guard must be independently effective", blocked.none { it })
    }

    private fun userDataExists(conn: Connection, sql: String): Boolean =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs ->
                rs.next() && rs.getInt(1) != 0
            }
        }
}
