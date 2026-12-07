package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class SettingsSetupWiringTest {
    @Test fun presetApplicationUsesTheSettingsViewModelOnly() {
        val source = setupScreen
        assertTrue(presetApplicationUsesViewModel(source))
        val mutant = source.replaceFirst(
            "vm.updateSettings { SettingsPresets.apply",
            "vm.showMessage { SettingsPresets.apply"
        )
        assertFalse(presetApplicationUsesViewModel(mutant))
        assertFalse(source.contains("settingsEditor("))
        assertFalse(source.contains("ciyi_prefs"))
    }

    @Test fun guideCompletionAndSkipUseDistinctViewModelCallbacks() {
        val source = setupScreen
        assertTrue(guideCompletionIsWired(source))
        assertTrue(guideSkipIsWired(source))
        val mutant = source.replaceFirst("vm.completeSetupGuide", "__CIYI_GUIDE_COMPLETE_NEVER_EXISTS__")
        assertFalse(guideCompletionIsWired(mutant))
        val missingSkip = source.replaceFirst("vm.skipSetupGuide", "__CIYI_GUIDE_SKIP_NEVER_EXISTS__")
        assertFalse(guideSkipIsWired(missingSkip))
    }

    @Test fun quickSetupRoutesBothActionsIntoTheSettingsScreen() {
        val source = settingsScreen
        assertTrue(quickSetupIsWired(source))
        val mutant = source.replaceFirst("onOpenPresets = onOpenPresets", "onOpenPresets = __CIYI_QUICK_SETUP_NEVER_EXISTS__")
        assertFalse(quickSetupIsWired(mutant))
    }

    @Test fun advancedCustomizationSavesEveryChangeThroughViewModel() {
        val source = setupScreen
        val customize = source.substringAfter("fun SettingsCustomizeScreen(").substringBefore("fun SettingsGuideScreen(")
        assertTrue(customize.contains("vm.updateSettings"))
        assertFalse(customize.contains("settingsEditor("))
        assertFalse(customize.contains("ciyi_prefs"))
    }

    @Test fun advancedCustomizationIncludesActivityWeightsThroughViewModel() {
        val customize = setupScreen.substringAfter("fun SettingsCustomizeScreen(").substringBefore("fun SettingsGuideScreen(")
        assertTrue(customize.contains("ActivityGoalControl(settings.activityGoal)"))
        assertTrue(customize.contains("s.copy(activityGoal = value)"))
        assertTrue(customize.contains("activityGoalEnabled = settings.activityGoal.enabled"))
        assertFalse(customize.contains("settingsEditor("))
        assertFalse(customize.contains("ciyi_prefs"))
    }

    @Test fun setupRoutesAndSystemBackStayInsideSettings() {
        val source = appRoot
        assertTrue(setupRoutesAreWired(source))
        val mutant = source.replaceFirst(
            "setOf(\"settings-presets\", \"settings-custom\", \"settings-guide\")",
            "setOf(\"__CIYI_SETTINGS_ROUTE_NEVER_EXISTS__\")"
        )
        assertFalse(setupRoutesAreWired(mutant))
    }

    @Test fun automaticGuideBlocksFeedInteractionAndLearningTime() {
        val source = appRoot
        assertTrue(automaticGuideBlocksInteraction(source))
        val mutant = source.replace("vm.setupGuideVisible", "false")
        assertFalse(automaticGuideBlocksInteraction(mutant))
    }

    @Test fun eligibleAutomaticGuideIsNotMarkedSeenBeforeCompletion() {
        val source = viewModel
        assertTrue(eligibleGuideRemainsUnseen(source))
        val mutant = source.replaceFirst(
            "if (!guideSeen && !setupGuideVisible) markSetupGuideSeen()",
            "if (!guideSeen && setupGuideVisible) markSetupGuideSeen()"
        )
        assertFalse(eligibleGuideRemainsUnseen(mutant))
    }

    @Test fun settingsUpdateReportsAlgorithmSwitchContention() {
        val source = viewModel
        assertTrue(settingsUpdateRejectsContention(source))
        val mutant = source.replaceFirst("if (changingAlgorithm) return false", "if (false) return false")
        assertFalse(settingsUpdateRejectsContention(mutant))
    }

    @Test fun presetConfirmationUsesSheetAndClosesOnlyAfterAcceptance() {
        val pending = setupScreen.substringAfter("pending?.let")
        assertTrue(presetSheetWaitsForAcceptance(pending))
        assertFalse(pending.contains("ConfirmDialog("))
        val mutant = pending.replaceFirst("if (applied)", "if (true)")
        assertFalse(presetSheetWaitsForAcceptance(mutant))
    }

    @Test fun setupPanelsAndTouchTargetsUseTheSharedDesignContract() {
        val source = setupScreen
        assertEquals(3, Regex("CiyiPanel\\(").findAll(source).count())
        assertTrue(source.contains("modifier = modifier, contentPadding = 14.dp"))
        assertTrue(source.contains("background = if (selected) CiyiAccent.copy(alpha = 0.12f) else CiyiSurface"))
        assertTrue(source.contains("contentPadding = 12.dp"))
        assertFalse(source.contains(".height(48.dp)"))
        assertFalse(source.contains(".heightIn(min = 48.dp)"))
        assertTrue(source.contains("CiyiTokens.Size.touchTarget"))
        assertFalse(source.contains(".height(CiyiTokens.Size.touchTarget)"))
        assertTrue(source.contains(".verticalScroll(rememberScrollState())"))
        val mutant = source.replaceFirst("CiyiPanel(modifier = modifier, contentPadding = 14.dp)", "Column(Modifier.padding(14.dp))")
        assertEquals(2, Regex("CiyiPanel\\(").findAll(mutant).count())
        assertFalse(mutant.replace(".verticalScroll(rememberScrollState())", "").contains(".verticalScroll(rememberScrollState())"))
    }

    @Test fun backupExplanationUsesDocumentCallbacksWithoutWritingSettingsDirectly() {
        val source = settingsScreen
        val card = source.substringAfter("private fun SettingsBackupCard(").substringBefore("private fun SettingsGroupBlock(")
        assertTrue(source.contains("if (match.group.id == \"backup\")"))
        assertTrue(source.contains("onExportBackup = onExportBackup"))
        assertTrue(source.contains("onRestoreBackup = onRestoreBackup"))
        assertTrue(card.contains("系统云备份与换机"))
        assertTrue(card.contains("私有自动快照目录不在其中"))
        assertTrue(card.contains("SHA-256 只校验完整性，不代表来源认证"))
        assertFalse(card.contains("settingsEditor("))
        assertFalse(card.contains("ciyi_prefs"))
    }

    @Test fun settingsBackupActionsReachTheExistingDocumentLaunchers() {
        val call = appRoot.substringAfter("SettingsScreen(").substringBefore("screen == \"settings-presets\"")
        assertTrue(settingsBackupActionsAreWired(call))
        val missingExport = call.replaceFirst("onExportBackup = {", "onExportBackup = __CIYI_EXPORT_NEVER_EXISTS__ {")
        assertFalse(settingsBackupActionsAreWired(missingExport))
        val missingRestore = call.replaceFirst("onRestoreBackup = {", "onRestoreBackup = __CIYI_RESTORE_NEVER_EXISTS__ {")
        assertFalse(settingsBackupActionsAreWired(missingRestore))
    }

    @Test fun guideCompletionKeepsDraftWhenSettingsUpdateIsRejected() {
        val complete = viewModel
            .substringAfter("fun completeSetupGuide(")
            .substringBefore("fun skipSetupGuide(")
        assertTrue(guideCommitWaitsForAcceptance(complete))
        val mutant = complete.replaceFirst("if (!updateSettings", "if (false && !updateSettings")
        assertFalse(guideCommitWaitsForAcceptance(mutant))
        assertTrue(guideClosesOnlyAfterAcceptance(setupScreen))
        val prematureClose = setupScreen.replaceFirst(
            "if (vm.completeSetupGuide(draft, strictMakeup)) onDone()",
            "vm.completeSetupGuide(draft, strictMakeup); onDone()"
        )
        assertFalse(guideClosesOnlyAfterAcceptance(prematureClose))
    }

    @Test fun guideBacklogUsesEstimateInsteadOfPermanentLoading() {
        val setup = setupScreen
        val drawer = drawer
        assertTrue(guideBacklogPreviewIsWired(setup, drawer))
        val mutant = setup.replaceFirst("preview = true", "preview = false")
        assertFalse(guideBacklogPreviewIsWired(mutant, drawer))
        assertFalse(drawer.contains("plan == null -> \"正在读取学习记录…\""))
    }

    private fun settingsUpdateRejectsContention(source: String): Boolean =
        source.contains("fun updateSettings(transform: (Settings) -> Settings): Boolean") &&
            source.contains("if (changingAlgorithm) return false")

    private fun guideCommitWaitsForAcceptance(source: String): Boolean =
        Regex(
            """if \(!updateSettings[\s\S]*?message = "算法切换中，请稍后再保存"[\s\S]*?return false[\s\S]*?markSetupGuideSeen\(\)[\s\S]*?setupGuideVisible = false[\s\S]*?return true"""
        ).containsMatchIn(source)

    private fun guideClosesOnlyAfterAcceptance(source: String): Boolean =
        Regex("""if \(vm\.completeSetupGuide\(draft,\s*strictMakeup\)\)\s*onDone\(\)""")
            .containsMatchIn(source)

    private fun presetApplicationUsesViewModel(source: String): Boolean =
        Regex(
            """vm\.updateSettings\s*\{\s*SettingsPresets\.apply\(preset\.id,\s*it\)\s*\}""",
            RegexOption.DOT_MATCHES_ALL
        ).containsMatchIn(source)

    private fun presetSheetWaitsForAcceptance(source: String): Boolean {
        val sheet = source.substringAfter("ModalBottomSheet(")
        return sheet.contains("containerColor = CiyiBg") &&
            sheet.contains("tonalElevation = 0.dp") &&
            sheet.contains("val applied = vm.updateSettings { SettingsPresets.apply(preset.id, it) }") &&
            sheet.contains("if (applied) {") &&
            sheet.contains("vm.showMessage(\"已应用「\${preset.title}」预设\")") &&
            sheet.contains("pending = null") &&
            sheet.contains("} else {") &&
            sheet.contains("vm.showMessage(\"算法切换中，请稍后再试\")")
    }

    private fun settingsBackupActionsAreWired(source: String): Boolean =
        Regex(
            """onExportBackup\s*=\s*\{[\s\S]*?exportLauncher\.launch\("ciyi-backup-[^"]+\.json"\)""",
            RegexOption.DOT_MATCHES_ALL
        ).containsMatchIn(source) &&
            Regex(
                """onRestoreBackup\s*=\s*\{\s*restoreLauncher\.launch\(arrayOf\("\*/\*"\)\)"""
            ).containsMatchIn(source)

    private fun guideCompletionIsWired(source: String): Boolean =
        Regex("""vm\.completeSetupGuide\(draft,\s*strictMakeup\)""").containsMatchIn(source)

    private fun guideSkipIsWired(source: String): Boolean =
        Regex("""vm\.skipSetupGuide\(\)""").findAll(source).count() == 1

    private fun quickSetupIsWired(source: String): Boolean =
        Regex(
            """SettingsQuickSetupCard\([\s\S]*?onOpenPresets\s*=\s*onOpenPresets,[\s\S]*?onOpenGuide\s*=\s*onOpenGuide,"""
        ).containsMatchIn(source)

    private fun setupRoutesAreWired(source: String): Boolean {
        val routes = setOf("settings-presets", "settings-custom", "settings-guide")
        val rendered = Regex("""screen\s*==\s*"([^"]+)"\s*->""")
            .findAll(source).map { it.groupValues[1] }.toSet()
        val backTargets = Regex("""setOf\(([^)]*)\)\s*->\s*screen\s*=\s*"settings"""")
            .findAll(source).map { it.groupValues[1] }.toList()
        return routes.all { it in rendered && backTargets.any { target -> "\"$it\"" in target } }
    }

    private fun automaticGuideBlocksInteraction(source: String): Boolean {
        val blocking = source.substringAfter("otherBlockingUi =").substringBefore("\n                )")
        return "vm.setupGuideVisible" in blocking &&
            Regex("""gesturesEnabled\s*=\s*screen\s*!=\s*"quiz"\s*&&\s*!vm\.setupGuideVisible""").containsMatchIn(source) &&
            "if (!vm.loading && vm.setupGuideVisible)" in source &&
            "onClick = {}" in source
    }

    private fun eligibleGuideRemainsUnseen(source: String): Boolean =
        Regex(
            """setupGuideVisible\s*=\s*SetupGuidePolicy\.shouldShow\(guideSeen,\s*hasUserData,\s*settings\)[\s\S]*?if\s*\(!guideSeen\s*&&\s*!setupGuideVisible\)\s*markSetupGuideSeen\(\)"""
        ).containsMatchIn(source)

    private fun guideBacklogPreviewIsWired(setup: String, drawer: String): Boolean =
        Regex(
            """BacklogRow\([\s\S]*?plan\s*=\s*null,\s*preview\s*=\s*true,"""
        ).containsMatchIn(setup) &&
            drawer.contains("plan == null && !preview -> \"正在读取学习记录…\"") &&
            drawer.contains("val unit = if (activityGoalEnabled) \"单位\" else \"个\"") &&
            drawer.contains("plan == null -> \"按当前目标估算：每天多学 \$add \$unit，保存后按记录校准\"")

    private val setupScreen: String by lazy { source("src/main/java/com/ciyi/app/ui/SettingsSetupScreen.kt") }
    private val settingsScreen: String by lazy { source("src/main/java/com/ciyi/app/ui/SettingsScreen.kt") }
    private val drawer: String by lazy { source("src/main/java/com/ciyi/app/ui/CiyiDrawer.kt") }
    private val appRoot: String by lazy { source("src/main/java/com/ciyi/app/ui/AppRoot.kt") }
    private val viewModel: String by lazy { source("src/main/java/com/ciyi/app/ui/MainViewModel.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
