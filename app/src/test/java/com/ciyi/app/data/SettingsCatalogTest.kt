package com.ciyi.app.data

import com.ciyi.app.data.RecallDirection

import com.ciyi.app.core.Backlog
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.MixStep
import com.ciyi.app.core.ReminderKind
import com.ciyi.app.core.ReminderPlan
import com.ciyi.app.core.ReminderRule
import com.ciyi.app.core.RepeatMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class SettingsCatalogTest {
    private val reminderIds = listOf(
        "reminderMaster",
        "reminderDue", "reminderDueTime", "reminderDueDays",
        "reminderGoal", "reminderGoalTime", "reminderGoalDays",
        "reminderNewWords", "reminderNewWordsTime", "reminderNewWordsDays",
        "reminderCustom", "reminderCustomTime", "reminderCustomDays",
        "reminderQuietStart", "reminderQuietEnd", "reminderDailyLimit", "reminderSnooze",
        "reminderSound", "reminderVibrate", "reminderPop",
    )
    private val defaults = Settings()
    private val changed = Settings(
        showPhonetic = false,
        showPos = false,
        showMeaning = false,
        showExample = false,
        showMnemonic = false,
        showSenses = false,
        hideMeaningFirst = false,
        autoInsertReview = false,
        repeatMode = RepeatMode.MINUTES,
        coreOnly = true,
        ttsRate = 1.2f,
        dailyNewLimit = 50,
        dailyReviewLimit = 100,
        adaptiveSuggestionsEnabled = false,
        recallDirection = RecallDirection.REVERSE,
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
            rules = ReminderPlan.defaultRules().mapIndexed { index, rule ->
                rule.copy(
                    enabled = true,
                    minuteOfDay = (rule.minuteOfDay + 37 + index) % 1440,
                    days = setOf(index % 7 + 1, (index + 2) % 7 + 1),
                )
            },
            quietStartMinute = 23 * 60 + 30,
            quietEndMinute = 7 * 60 + 15,
            dailyLimit = 9,
            snoozeMinutes = 75,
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
            qualityExpanded = true
        ),
        showPersonalNote = false,
        cardDisplay = CardDisplayPreferences(
            order = listOf(
                CardField.MNEMONIC, CardField.MEANING, CardField.PHONETIC,
                CardField.PART_OF_SPEECH, CardField.EXAMPLE, CardField.PERSONAL_NOTE
            ),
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

    @Test fun catalogIdsAreUniqueAndEveryItemHasAGroup() {
        assertEquals(11, SettingsCatalog.GROUPS.size)
        assertEquals(SettingsCatalog.GROUPS.size, SettingsCatalog.GROUPS.map { it.id }.distinct().size)
        assertEquals(62, SettingsCatalog.ITEMS.size)
        assertEquals(SettingsCatalog.ITEMS.size, SettingsCatalog.ITEMS.map { it.id }.distinct().size)
        assertEquals(reminderIds, SettingsCatalog.ITEMS.filter { it.groupId == "reminders" }.map { it.id })
        assertFalse(SettingsCatalog.ITEMS.any { it.id == "reminderDaily" || it.id == "reminderTime" })
        val groups = SettingsCatalog.GROUPS.map { it.id }.toSet()
        assertTrue(SettingsCatalog.ITEMS.all { it.groupId in groups })
        assertTrue(SettingsCatalog.GROUPS.all { group -> SettingsCatalog.ITEMS.any { it.groupId == group.id } })
    }

    @Test fun blankSearchReturnsEveryGroupAndItemInCatalogOrder() {
        val result = SettingsCatalog.search("  \n ")
        assertEquals(SettingsCatalog.GROUPS.map { it.id }, result.map { it.group.id })
        assertEquals(SettingsCatalog.ITEMS.map { it.id }, result.flatMap { match -> match.items.map { it.id } })
    }

    @Test fun searchNormalizesWhitespaceAndIgnoresEnglishCase() {
        val result = SettingsCatalog.search("  DAILY   goal ")
        assertEquals(listOf("goals", "reminders"), result.map { it.group.id })
        assertTrue(result.flatMap { it.items }.all { it.groupId == "goals" || it.id == "reminderGoal" })
        assertTrue(result.flatMap { it.items }.any { it.id == "reminderGoal" })
    }

    @Test fun searchMatchesKeywordsAcrossItemsAndGroups() {
        val algorithm = SettingsCatalog.search("FSRS")
        assertEquals(listOf("algorithm"), algorithm.map { it.group.id })
        assertEquals(listOf("algorithm"), algorithm.single().items.map { it.id })

        val sound = SettingsCatalog.search("提醒声音")
        assertEquals(listOf("reminderSound"), sound.flatMap { it.items }.map { it.id })

        val speech = SettingsCatalog.search("发音")
        assertTrue(speech.any { it.group.id == "speech" })
        assertTrue(speech.any { match -> match.items.any { it.id == "spellSpeak" } })
    }

    @Test fun searchFindsCardOrderingAndBackupPolicy() {
        val order = SettingsCatalog.search("字段顺序")
        assertEquals(listOf("cards"), order.map { it.group.id })
        assertEquals(listOf("cardOrder"), order.single().items.map { it.id })
        val snapshots = SettingsCatalog.search("快照")
        assertEquals(listOf("backup"), snapshots.map { it.group.id })
        assertEquals(listOf("autoBackupEnabled", "autoBackupKeep"), snapshots.single().items.map { it.id })
    }

    @Test fun searchFindsActivityGoalWeightsAndSpellingOptIn() {
        val result = SettingsCatalog.search("活动")
        assertEquals(listOf("activityGoal"), result.flatMap { it.items }.map { it.id })
    }

    @Test fun reminderSearchCoversChineseAndEnglishTerms() {
        assertEquals(
            setOf("reminderQuietStart", "reminderQuietEnd"),
            SettingsCatalog.search("quiet hours").flatMap { it.items }.map { it.id }.toSet(),
        )
        assertEquals(listOf("reminderSnooze"), SettingsCatalog.search("snooze").flatMap { it.items }.map { it.id })
        assertEquals(
            setOf("reminderDueDays", "reminderGoalDays", "reminderNewWordsDays", "reminderCustomDays"),
            SettingsCatalog.search("星期").flatMap { it.items }.map { it.id }.toSet(),
        )
        assertTrue(SettingsCatalog.search("new words").flatMap { it.items }.any { it.id == "reminderNewWords" })
        assertTrue(SettingsCatalog.search("离线").flatMap { it.items }.any { it.id == "reminderMaster" })
    }

    @Test fun reminderDefaultsAreSilentAndUseTheDocumentedTimes() {
        val plan = defaults.reminders
        assertFalse(plan.enabled)
        assertTrue(plan.rules.none { it.enabled })
        assertEquals(listOf(20 * 60, 20 * 60 + 30, 8 * 60 + 30, 21 * 60), plan.rules.map { it.minuteOfDay })
        assertTrue(plan.rules.all { it.days == (1..7).toSet() })
    }

    @Test fun searchWithNoMatchReturnsEmpty() {
        assertTrue(SettingsCatalog.search("根本不存在的设置").isEmpty())
        assertTrue(SettingsCatalog.search("___").isEmpty())
    }

    @Test fun everyItemCanResetANonDefaultValue() {
        SettingsCatalog.ITEMS.forEach { item ->
            assertTrue("${item.id} 应能恢复默认", SettingsCatalog.isModified(item, changed))
            val reset = SettingsCatalog.resetItem(item.id, changed)
            assertTrue("${item.id} 应改变非默认值", reset != changed)
            assertEquals("${item.id} 重置应幂等", reset, SettingsCatalog.resetItem(item.id, reset))
            assertFalse("${item.id} 重置后应为默认", SettingsCatalog.isModified(item, reset))
        }
    }

    @Test fun singleItemResetLeavesEveryOtherSettingUntouched() {
        val reset = SettingsCatalog.resetItem("phonetic", changed)
        assertEquals(changed.copy(showPhonetic = defaults.showPhonetic), reset)
        assertEquals(defaults.showPhonetic, reset.showPhonetic)
        assertEquals(changed.algoMode, reset.algoMode)
        assertEquals(changed.statistics, reset.statistics)
    }

    @Test fun reminderRuleResetsChangeOnlyTheirOwnField() {
        data class Case(val id: String, val kind: ReminderKind, val transform: (ReminderRule) -> ReminderRule)
        val cases = listOf(
            Case("reminderDue", ReminderKind.DUE) { it.copy(enabled = defaults.reminders.ruleFor(it.kind).enabled) },
            Case("reminderDueTime", ReminderKind.DUE) { it.copy(minuteOfDay = defaults.reminders.ruleFor(it.kind).minuteOfDay) },
            Case("reminderDueDays", ReminderKind.DUE) { it.copy(days = defaults.reminders.ruleFor(it.kind).days) },
            Case("reminderGoal", ReminderKind.DAILY_GOAL) { it.copy(enabled = defaults.reminders.ruleFor(it.kind).enabled) },
            Case("reminderGoalTime", ReminderKind.DAILY_GOAL) { it.copy(minuteOfDay = defaults.reminders.ruleFor(it.kind).minuteOfDay) },
            Case("reminderGoalDays", ReminderKind.DAILY_GOAL) { it.copy(days = defaults.reminders.ruleFor(it.kind).days) },
            Case("reminderNewWords", ReminderKind.NEW_WORDS) { it.copy(enabled = defaults.reminders.ruleFor(it.kind).enabled) },
            Case("reminderNewWordsTime", ReminderKind.NEW_WORDS) { it.copy(minuteOfDay = defaults.reminders.ruleFor(it.kind).minuteOfDay) },
            Case("reminderNewWordsDays", ReminderKind.NEW_WORDS) { it.copy(days = defaults.reminders.ruleFor(it.kind).days) },
            Case("reminderCustom", ReminderKind.CUSTOM) { it.copy(enabled = defaults.reminders.ruleFor(it.kind).enabled) },
            Case("reminderCustomTime", ReminderKind.CUSTOM) { it.copy(minuteOfDay = defaults.reminders.ruleFor(it.kind).minuteOfDay) },
            Case("reminderCustomDays", ReminderKind.CUSTOM) { it.copy(days = defaults.reminders.ruleFor(it.kind).days) },
        )
        cases.forEach { case ->
            val expectedRule = case.transform(changed.reminders.ruleFor(case.kind))
            assertEquals(
                case.id,
                changed.copy(reminders = changed.reminders.withRule(expectedRule)),
                SettingsCatalog.resetItem(case.id, changed),
            )
        }
    }

    @Test fun reminderGlobalResetsChangeOnlyTheirOwnField() {
        val cases: List<Pair<String, (ReminderPlan) -> ReminderPlan>> = listOf(
            "reminderMaster" to { it.copy(enabled = defaults.reminders.enabled) },
            "reminderQuietStart" to { it.copy(quietStartMinute = defaults.reminders.quietStartMinute) },
            "reminderQuietEnd" to { it.copy(quietEndMinute = defaults.reminders.quietEndMinute) },
            "reminderDailyLimit" to { it.copy(dailyLimit = defaults.reminders.dailyLimit) },
            "reminderSnooze" to { it.copy(snoozeMinutes = defaults.reminders.snoozeMinutes) },
            "reminderSound" to { it.copy(sound = defaults.reminders.sound) },
            "reminderVibrate" to { it.copy(vibrate = defaults.reminders.vibrate) },
            "reminderPop" to { it.copy(pop = defaults.reminders.pop) },
        )
        cases.forEach { (id, transform) ->
            assertEquals(
                id,
                changed.copy(reminders = transform(changed.reminders)),
                SettingsCatalog.resetItem(id, changed),
            )
        }
    }

    @Test fun groupResetRestoresOnlyThatGroupsFields() {
        val expected = mapOf(
            "appearance" to changed.copy(themeMode = defaults.themeMode, accentMode = defaults.accentMode),
            "cards" to changed.copy(
                showPhonetic = defaults.showPhonetic,
                showPos = defaults.showPos,
                showMeaning = defaults.showMeaning,
                showExample = defaults.showExample,
                showMnemonic = defaults.showMnemonic,
                showSenses = defaults.showSenses,
                showPersonalNote = defaults.showPersonalNote,
                cardDisplay = defaults.cardDisplay
            ),
            "study" to changed.copy(
                hideMeaningFirst = defaults.hideMeaningFirst,
                autoInsertReview = defaults.autoInsertReview,
                repeatMode = defaults.repeatMode,
                coreOnly = defaults.coreOnly,
                newReviewMix = defaults.newReviewMix,
                dailyNewLimit = defaults.dailyNewLimit,
                dailyReviewLimit = defaults.dailyReviewLimit,
                adaptiveSuggestionsEnabled = defaults.adaptiveSuggestionsEnabled,
                recallDirection = defaults.recallDirection
            ),
            "algorithm" to changed.copy(algoMode = defaults.algoMode),
            "spelling" to changed.copy(
                spellShowLength = defaults.spellShowLength,
                spellShowFirst = defaults.spellShowFirst,
                spellAutoSpeak = defaults.spellAutoSpeak,
                spellAutoAdvance = defaults.spellAutoAdvance,
                spellRequireRetry = defaults.spellRequireRetry,
                spellUseSystemKeyboard = defaults.spellUseSystemKeyboard
            ),
            "goals" to changed.copy(
                dailyGoalMode = defaults.dailyGoalMode,
                dailyGoalWords = defaults.dailyGoalWords,
                dailyGoalMinutes = defaults.dailyGoalMinutes,
                dayBoundaryHour = defaults.dayBoundaryHour,
                makeupQuota = defaults.makeupQuota,
                backlogIntensity = defaults.backlogIntensity,
                strictMakeup = defaults.strictMakeup,
                activityGoal = defaults.activityGoal
            ),
            "challenge" to changed.copy(
                challengeEnabled = defaults.challengeEnabled,
                challengeDays = defaults.challengeDays,
                challengeTargetWords = defaults.challengeTargetWords
            ),
            "reminders" to changed.copy(reminders = defaults.reminders),
            "speech" to changed.copy(ttsRate = defaults.ttsRate),
            "backup" to changed.copy(autoBackup = defaults.autoBackup),
            "statistics" to changed.copy(statistics = defaults.statistics)
        )
        assertEquals(expected.keys, SettingsCatalog.GROUPS.map { it.id }.toSet())
        expected.forEach { (groupId, value) ->
            assertEquals(groupId, value, SettingsCatalog.resetGroup(groupId, changed))
        }
    }

    @Test fun unknownIdsAndAlreadyDefaultSettingsAreNoOps() {
        assertEquals(changed, SettingsCatalog.resetItem("missing", changed))
        assertEquals(changed, SettingsCatalog.resetGroup("missing", changed))
        SettingsCatalog.ITEMS.forEach { item ->
            assertEquals(item.id, defaults, SettingsCatalog.resetItem(item.id, defaults))
            assertFalse(SettingsCatalog.isModified(item, defaults))
        }
        SettingsCatalog.GROUPS.forEach { group ->
            assertEquals(group.id, defaults, SettingsCatalog.resetGroup(group.id, defaults))
        }
        assertNull(SettingsCatalog.search("missing").firstOrNull())
    }

    @Test fun settingsScreenRendersEveryCatalogItemExactlyOnce() {
        val controls = settingsControlIds(settingsScreenSource)
        assertEquals(SettingsCatalog.ITEMS.map { it.id }, controls)
        assertEquals(controls.size, controls.distinct().size)
    }

    @Test fun controlCoverageCheckRejectsAnIdThatNeverExisted() {
        val missing = "__CIYI_SETTINGS_CONTROL_NEVER_EXISTS__"
        val mutant = settingsScreenSource.replaceFirst("\"phonetic\" ->", "\"$missing\" ->")
        val controls = settingsControlIds(mutant)
        assertTrue(missing in controls)
        assertTrue(missing !in SettingsCatalog.ITEMS.map { it.id })
        assertTrue(SettingsCatalog.ITEMS.any { it.id !in controls })
    }

    @Test fun reminderControlsKeepPermissionAwareCallbacks() {
        val master = settingsControlBranch(settingsScreenSource, "reminderMaster")
        val rules = listOf(
            "reminderDue" to ReminderKind.DUE,
            "reminderGoal" to ReminderKind.DAILY_GOAL,
            "reminderNewWords" to ReminderKind.NEW_WORDS,
            "reminderCustom" to ReminderKind.CUSTOM,
        )
        assertTrue(master.contains("onChange = onRemindersMasterToggle"))
        assertFalse(master.contains("vm.updateSettings"))
        rules.forEach { (id, kind) ->
            val branch = settingsControlBranch(settingsScreenSource, id)
            assertTrue(id, branch.contains("masterEnabled = settings.reminders.enabled"))
            assertTrue(id, branch.contains("onReminderToggle(ReminderKind.$kind, enabled)"))
            assertFalse(id, branch.contains("vm.updateSettings"))
        }
        val root = source("src/main/java/com/ciyi/app/ui/AppRoot.kt")
        assertTrue(root.contains("pendingReminderKind = kind.name"))
        assertTrue(root.contains("pendingReminderMaster = true"))
        assertTrue(root.contains("if (granted && master)"))
        assertTrue(root.contains("settings.reminders.withRule(current.copy(enabled = true))"))
        assertTrue(root.contains("setReminderRuleEnabled(kind, enabled)"))
        assertEquals(2, Regex("onRemindersMasterToggle = setRemindersMasterEnabled").findAll(root).count())
        assertFalse(root.contains("onRemindersMasterToggle = { enabled ->"))
    }

    @Test fun reminderPickersUseBottomSheetsAndViewModelUpdates() {
        val helper = source("src/main/java/com/ciyi/app/ui/SettingsReminderControls.kt")
        assertEquals(2, Regex("ModalBottomSheet\\(").findAll(helper).count())
        assertTrue(helper.contains("TimePicker("))
        assertTrue(helper.contains("rememberTimePickerState("))
        assertFalse(helper.contains("AlertDialog("))
        assertTrue(helper.contains(".heightIn(min = CiyiTokens.Size.touchTarget)"))
        assertTrue(helper.contains("ReminderSheetChip("))
        assertTrue(helper.contains("role = Role.Checkbox"))
        val components = source("src/main/java/com/ciyi/app/ui/CiyiComponents.kt")
        assertTrue(components.contains("LocalDensity.current.fontScale.coerceAtLeast(1f)"))
        assertTrue(components.contains("CiyiValueRow("))
        assertTrue(helper.contains(".verticalScroll(rememberScrollState())"))
        assertTrue(settingsScreenSource.contains("s.reminders.withRule(rule.copy(minuteOfDay = minute))"))
        assertTrue(settingsScreenSource.contains("s.reminders.withRule(rule.copy(days = days))"))
        assertTrue(settingsScreenSource.contains("s.reminders.copy(quietStartMinute = minute)"))
        assertTrue(settingsScreenSource.contains("s.reminders.copy(quietEndMinute = minute)"))
        assertFalse(settingsScreenSource.contains("ReminderPreferences"))
    }

    @Test fun reminderRuleDetailsAreProgressivelyDisclosedAndDisabled() {
        assertTrue(settingsScreenSource.contains("val detailKind = reminderDetailKind(item.id)"))
        assertTrue(settingsScreenSource.contains("!settings.reminders.ruleFor(detailKind).enabled"))
        val helper = source("src/main/java/com/ciyi/app/ui/SettingsReminderControls.kt")
        assertTrue(helper.contains("enabled = masterEnabled,"))
        assertTrue(helper.contains("enabled = masterEnabled && rule.enabled"))
        assertTrue(helper.contains("条件不满足时不发送"))
        assertTrue(helper.contains("不联网"))
    }

    private val settingsScreenSource = source("src/main/java/com/ciyi/app/ui/SettingsScreen.kt")

    private fun settingsControlBody(source: String): String {
        val start = source.indexOf("when (item.id) {")
        assertTrue("missing settings control dispatch", start >= 0)
        val end = source.indexOf("else -> error(\"Missing settings control", start)
        assertTrue("missing settings control guard", end > start)
        return source.substring(start, end)
    }

    private fun settingsControlIds(source: String): List<String> =
        Regex("""(?m)^\s*"([^"]+)"\s*->""")
            .findAll(settingsControlBody(source))
            .map { it.groupValues[1] }
            .toList()

    private fun settingsControlBranch(source: String, id: String): String {
        val body = settingsControlBody(source)
        return Regex(
            """(?ms)^\s*"${Regex.escape(id)}"\s*->(.*?)(?=^\s*"[^"]+"\s*->|^\s*else\s*->)"""
        ).find(body)?.value ?: error("Missing settings control: $id")
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
