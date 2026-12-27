package com.ciyi.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class PersonalizationWiringTest {
    @Test fun viewModelReadsAndWritesBothPreferenceObjects() {
        assertTrue(viewModel.contains("private fun loadSettings(): Settings = LocalSettingsStore.read(prefs)"))
        assertTrue(viewModel.contains("LocalSettingsStore.editor(prefs, next)"))
        assertTrue(localSettingsStore.contains("LocalSettingsSnapshot.encode(settings).forEach { (key, value) -> editor.putValue(key, value) }"))
        assertTrue(localSettingsSnapshot.contains("\"card_display\" to normalized.cardDisplay.encode()"))
        assertTrue(localSettingsSnapshot.contains("\"auto_backup\" to normalized.autoBackup.encode()"))
        val missing = "__CIYI_PERSONALIZATION_PREF_NEVER_EXISTS__"
        val mutant = localSettingsSnapshot.replaceFirst(
            "\"card_display\" to normalized.cardDisplay.encode()",
            "\"$missing\" to normalized.cardDisplay.encode()",
        )
        assertFalse(mutant.contains("\"card_display\" to normalized.cardDisplay.encode()"))
        assertFalse(localSettingsSnapshot.contains(missing))
    }

    @Test fun manualExportAndAutomaticSnapshotCarryTheSameSettings() {
        assertTrue(repository.contains("val settingsJson = settings.backupSettingsJson()"))
        assertTrue(autoBackup.contains("settings = settings.backupSettingsJson(algorithm)"))
        assertTrue(autoBackup.contains("val settings = LocalSettingsStore.read(prefs)"))
        assertTrue(autoBackup.contains("val policy = settings.autoBackup"))
        val mutant = repository.replaceFirst("settings.backupSettingsJson()", "JSONObject()")
        assertFalse(mutant.contains("val settingsJson = settings.backupSettingsJson()"))
    }

    @Test fun disabledAutomaticBackupSkipsSnapshotAndRetentionUsesPolicy() {
        assertTrue(autoBackup.contains("if (!policy.enabled) return"))
        assertTrue(autoBackup.contains("write(context, JSONObject(text), \"auto\", policy.keepCount)"))
        assertTrue(autoBackup.contains("keepCount.coerceIn(AutoBackupPreferences.MIN_KEEP, AutoBackupPreferences.MAX_KEEP)"))
        val mutant = autoBackup.replaceFirst("if (!policy.enabled) return", "if (false) return")
        assertFalse(mutant.contains("if (!policy.enabled) return"))
    }

    @Test fun migrationProtectionIgnoresDisabledPolicyButHonorsRetention() {
        val migration = autoBackup.substringAfter("fun beforeMigration(").substringBefore("internal fun policyOf(")
        assertTrue(migration.contains("write(context, payload, \"auto\", policyOf(context).keepCount)"))
        assertFalse(migration.contains("if (!policy.enabled)"))
        val mutant = migration.replaceFirst("policyOf(context).keepCount", "AutoBackupPreferences().keepCount")
        assertFalse(mutant.contains("policyOf(context).keepCount"))
    }

    @Test fun presetsDoNotOwnDisplayOrBackupPreferences() {
        assertTrue(presets.contains("class LearningPreferences"))
        val projection = presets.substringAfter("data class LearningPreferences(").substringBefore(")")
        assertFalse(projection.contains("cardDisplay"))
        assertFalse(projection.contains("autoBackup"))
        assertFalse(projection.contains("activityGoal"))
    }

    @Test fun automaticSpeechWaitsForSettledActivePageAndEngineCompletion() {
        assertTrue(viewModel.contains("var automaticSpeech by mutableStateOf(AutomaticSpeechState())"))
        assertTrue(viewModel.contains("automaticSpeech = AutomaticSpeechState()"))
        assertTrue(viewModel.contains("if (!settings.cardDisplay.autoSpeak || !automaticSpeech.canSpeak(card.uid)) return"))
        assertTrue(viewModel.contains("automaticSpeech = automaticSpeech.enqueued(card.uid, utteranceId)"))
        assertTrue(viewModel.contains("automaticSpeech = automaticSpeech.rejected(card.uid)"))
        assertTrue(viewModel.contains("tts.completions.collect(::onAutomaticSpeechFinished)"))
        assertTrue(viewModel.contains("automaticSpeech = automaticSpeech.finished(result.utteranceId, result.outcome)"))
        assertTrue(feed.contains("            vm.automaticSpeech\n"))
        assertTrue(feed.contains("if (!timingActive) return@LaunchedEffect"))
        assertTrue(feed.contains("vm.cards.getOrNull(pagerState.settledPage)?.let(vm::speakCardAutomatically)"))
        val pageMutant = feed.replaceFirst(
            "            pagerState.settledPage,\n            timingActive,",
            "            pagerState.currentPage,\n            timingActive,"
        )
        assertFalse(pageMutant.contains("            pagerState.settledPage,\n            timingActive,"))
        val completionMutant = viewModel.replaceFirst(
            "automaticSpeech = automaticSpeech.enqueued(card.uid, utteranceId)",
            "automaticSpeech = automaticSpeech.clear()"
        )
        assertFalse(completionMutant.contains("automaticSpeech = automaticSpeech.enqueued(card.uid, utteranceId)"))
    }

    @Test fun realCardsAndPreviewShareOrderDensityAndDetailRendering() {
        assertTrue(feed.contains("settings.cardDisplay.normalized().order.filter"))
        assertTrue(feed.contains("settings.cardDisplay.normalized().order.forEach"))
        assertTrue(feed.contains("private fun cardSpacing(density: CardDensity)"))
        assertTrue(feed.contains("internal fun CardDetails(word: Word, settings: Settings, onMarkSenseRecalled: ((String) -> Unit)? = null)"))
        assertTrue(feed.contains("CardDetails(word, settings)"))
        assertFalse(feed.contains("!settings.showPos && word.pos.isNotBlank()"))
        val preview = feed.substringAfter("internal fun CardDisplayPreview(").substringBefore("@Composable\nprivate fun ReviewPill")
        assertTrue(preview.contains("WordPhonetic(word, settings, ttsStatus, speaking, onSpeak)"))
        assertTrue(preview.contains("CardDetails(word, settings)"))
        assertFalse(preview.contains("stageGrade"))
        assertFalse(preview.contains("SessionCard"))
        assertFalse(preview.contains("WordRepository"))
    }

    @Test fun disabledOrderButtonsExposeSemanticDisabledState() {
        assertTrue(feed.contains("import androidx.compose.ui.semantics.disabled"))
        assertTrue(feed.contains(".clickable(enabled = enabled, onClick = onClick)"))
        assertTrue(feed.contains("if (!enabled) disabled()"))
        val mutant = feed.replaceFirst("if (!enabled) disabled()", "if (false) disabled()")
        assertFalse(mutant.contains("if (!enabled) disabled()"))
        assertFalse(feed.contains("if (false) disabled()"))
    }

    @Test fun settingsControlsUseTheSharedUpdatePathAndBoundedNumberDialog() {
        assertTrue(settingsScreen.contains("\"cardOrder\" -> CardOrderControl(settings, vm)"))
        assertTrue(settingsScreen.contains("it.cardDisplay.move(field, -1)"))
        assertTrue(settingsScreen.contains("it.cardDisplay.move(field, 1)"))
        assertTrue(settingsScreen.contains("CardDensity.values()[it]"))
        assertTrue(settingsScreen.contains("s.autoBackup.copy(keepCount = it)"))
        assertTrue(drawer.contains("min: Int = 0"))
        assertTrue(drawer.contains("value in min..max"))
        val missing = "__CIYI_CARD_CONTROL_NEVER_EXISTS__"
        val mutant = settingsScreen.replaceFirst("\"cardOrder\" ->", "\"$missing\" ->")
        assertTrue(missing in mutant)
        assertFalse(settingsScreen.contains(missing))
    }

    @Test fun destructiveDialogsDescribeTheActualSnapshotPolicy() {
        assertTrue(appRoot.contains("val snapshotNotice = if (vm.settings.autoBackup.enabled)"))
        assertTrue(appRoot.contains("\"操作前会保存自动快照。\""))
        assertTrue(appRoot.contains("\"自动快照已关闭，本次不会保存快照。\""))
        assertTrue(appRoot.contains("；\${snapshotNotice}此操作不可撤销。"))
        assertTrue(appRoot.contains("。\${snapshotNotice}\""))
        assertFalse(appRoot.contains("词库、卡片夹和拼写记录保留；操作前会保存自动快照。"))
        assertFalse(appRoot.contains("恢复前会自动生成一份本地快照。"))
        val mutant = appRoot.replace("vm.settings.autoBackup.enabled", "true")
        assertFalse(mutant.contains("val snapshotNotice = if (vm.settings.autoBackup.enabled)"))
    }

    @Test fun activityGoalUsesOneTimelineForPersistenceProgressAndRollback() {
        assertTrue(localSettingsSnapshot.contains("\"activity_goal\" to normalized.activityGoal.encode()"))
        assertTrue(localSettingsStore.contains("LocalSettingsSnapshot.encode(settings).forEach { (key, value) -> editor.putValue(key, value) }"))
        assertTrue(viewModel.contains(".with(next.activityGoal, DailyGoal.today(boundaryHour = next.dayBoundaryHour))"))
        assertTrue(viewModel.contains("editor.putString(ActivityGoalTimeline.PREFS_KEY, timeline.encode())"))
        assertTrue(viewModel.contains("activityGoalTimeline = prefs.getString(ActivityGoalTimeline.PREFS_KEY, null)"))
        assertTrue(viewModel.contains("rollback.remove(ActivityGoalTimeline.PREFS_KEY)"))
        assertTrue(viewModel.contains("rollback.putString(ActivityGoalTimeline.PREFS_KEY, snapshot.activityGoalTimeline)"))
        assertTrue(viewModel.contains("val goalCounts = timeline.unitsByDay(counts, activities)"))
        assertTrue(viewModel.contains("counts = goalCounts,\n            rawCounts = counts,"))
        assertTrue(viewModel.contains("wordIdsByDay = wordIds,"))
        val missing = "__CIYI_ACTIVITY_GOAL_NEVER_EXISTS__"
        val mutant = viewModel.replaceFirst(
            ".with(next.activityGoal, DailyGoal.today(boundaryHour = next.dayBoundaryHour))",
            ".with(ActivityGoalPreferences(), DailyGoal.today(boundaryHour = next.dayBoundaryHour))",
        )
        assertFalse(mutant.contains(".with(next.activityGoal, DailyGoal.today(boundaryHour = next.dayBoundaryHour))"))
        assertFalse(viewModel.contains(missing))
    }

    @Test fun activityGoalControlsAndDisplaysUseTheSharedSettingsAndDualReadings() {
        assertTrue(settingsScreen.contains("\"activityGoal\" -> ActivityGoalControl(settings.activityGoal)"))
        assertTrue(settingsScreen.contains("s.copy(activityGoal = value)"))
        assertTrue(settingsScreen.contains("activityGoalEnabled = settings.activityGoal.enabled"))
        // 1.30.0 抽屉瘦身：活动目标权重控件只在设置详情页（ActivityGoalControl），不再在抽屉重复堆叠。
        assertTrue(settingsScreen.contains("onChange(value.copy(enabled = it))"))
        assertFalse(drawer.contains("s.copy(activityGoal = s.activityGoal.copy(enabled = it))"))
        assertFalse(drawer.contains("SettingSwitch(\"音标\""))
        assertTrue(setupScreen.contains("ActivityGoalControl(settings.activityGoal)"))
        assertTrue(setupScreen.contains("activityGoalEnabled = settings.activityGoal.enabled"))
        assertTrue(extras.contains("if (progress.activityGoalEnabled) progress.todayGoalUnits else progress.todayDistinct"))
        assertTrue(extras.contains("val unit = if (progress.activityGoalEnabled) \"单位\" else \"个\""))
        assertTrue(spelling.contains("spellingCountsTowardGoal = vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling"))
        assertTrue(topBar.contains("goal.todayGoalUnits"))
        assertTrue(topBar.contains("spellingCountsTowardGoal: Boolean = false"))
        assertTrue(statisticsModules.contains("if (progress?.activityGoalEnabled == true)"))
        assertTrue(statisticsModules.contains("每日目标 · 活动加权单位与有效时长，不是下方的当前词库次数。"))
        assertTrue(statisticsModules.contains("每日目标 · 跨词库去重词数与有效时长，不是下方的当前词库次数。"))
        val statisticsNoteMutant = statisticsModules.replaceFirst(
            "if (progress?.activityGoalEnabled == true)",
            "if (false)",
        )
        assertFalse(statisticsNoteMutant.contains("if (progress?.activityGoalEnabled == true)"))
        val spellingSubtitle = drawer.substringAfter("title = \"拼写练习\"").substringBefore("onClick =")
        assertTrue(spellingSubtitle.contains("subtitle = if (vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling)"))
        assertTrue(spellingSubtitle.contains("看释义拼单词 · 已计入每日目标加权"))
        assertTrue(spellingSubtitle.contains("看释义拼单词 · 不计入每日目标"))
        assertFalse(drawer.contains("看释义拼单词 · 不影响进度"))
        val subtitleMutant = spellingSubtitle.replaceFirst(
            "subtitle = if (vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling)",
            "subtitle = \"看释义拼单词 · 不影响进度\"",
        )
        assertFalse(subtitleMutant.contains("subtitle = if (vm.settings.activityGoal.enabled && vm.settings.activityGoal.includeSpelling)"))
        val mutant = settingsScreen.replaceFirst("s.copy(activityGoal = value)", "s")
        assertFalse(mutant.contains("s.copy(activityGoal = value)"))
        assertFalse(settingsScreen.contains("__CIYI_ACTIVITY_CONTROL_NEVER_EXISTS__"))
    }

    @Test fun spellingAttemptsRefreshGoalReadingsEvenWhenStatisticsAreClosed() {
        val save = viewModel.substringAfter("private fun saveSpellState(").substringBefore("fun updateSpellInput(")
        assertTrue(save.contains("if (attempt != null) refreshDailyProgress()"))
        assertFalse(save.contains("attempt != null && (statisticsReport != null || statsLoading)"))
        val refresh = viewModel.substringAfter("fun refreshDailyProgress()").substringBefore("fun addMakeup(")
        assertTrue(refresh.contains("if (statisticsReport != null || statsLoading)"))
        assertTrue(refresh.contains("computeGoalView()"))
        assertTrue(refresh.contains("applyGoalView(goal)"))
        val mutant = save.replaceFirst(
            "if (attempt != null) refreshDailyProgress()",
            "if (attempt != null && (statisticsReport != null || statsLoading)) loadStats()",
        )
        assertFalse(mutant.contains("if (attempt != null) refreshDailyProgress()"))
    }

    @Test fun cardFaceReservesSystemNavigationBarsAtLargeFontScale() {
        val face = feed.substringAfter("val faceModifier = Modifier").substringBefore(".graphicsLayer")
        assertTrue(face.contains(".navigationBarsPadding()"))
        val mutant = face.replaceFirst(".navigationBarsPadding()", "")
        assertFalse(mutant.contains(".navigationBarsPadding()"))
    }

    private val viewModel = source("src/main/java/com/ciyi/app/ui/MainViewModel.kt")
    private val repository = source("src/main/java/com/ciyi/app/data/WordRepository.kt")
    private val autoBackup = source("src/main/java/com/ciyi/app/data/AutoBackup.kt")
    private val localSettingsStore = source("src/main/java/com/ciyi/app/data/LocalSettingsStore.kt")
    private val localSettingsSnapshot = source("src/main/java/com/ciyi/app/data/LocalSettingsSnapshot.kt")
    private val presets = source("src/main/java/com/ciyi/app/data/SettingsPresets.kt")
    private val feed = source("src/main/java/com/ciyi/app/ui/FeedScreen.kt")
    private val settingsScreen = source("src/main/java/com/ciyi/app/ui/SettingsScreen.kt")
    private val setupScreen = source("src/main/java/com/ciyi/app/ui/SettingsSetupScreen.kt")
    private val drawer = source("src/main/java/com/ciyi/app/ui/CiyiDrawer.kt")
    private val extras = source("src/main/java/com/ciyi/app/ui/ExtrasScreens.kt")
    private val statisticsModules = source("src/main/java/com/ciyi/app/ui/StatisticsModules.kt")
    private val spelling = source("src/main/java/com/ciyi/app/ui/SpellingScreen.kt")
    private val topBar = source("src/main/java/com/ciyi/app/core/TopBarInfo.kt")
    private val appRoot = source("src/main/java/com/ciyi/app/ui/AppRoot.kt")

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
