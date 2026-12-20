package com.ciyi.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class RestoreSuccessFeedbackWiringTest {
    @Test fun viewModelExposesPersistentRestoreSuccessState() {
        assertTrue(viewModel.contains("var restoreSuccess by mutableStateOf<String?>(null); private set"))
        val mutant = viewModel.replaceFirst(
            "var restoreSuccess by mutableStateOf<String?>(null); private set",
            "var restoreSuccess by mutableStateOf<String?>(null)"
        )
        assertFalse(mutant.contains("var restoreSuccess by mutableStateOf<String?>(null); private set"))
    }

    @Test fun committedRestorePublishesSameSummaryToMessageAndRestoreSuccess() {
        val section = finishCommittedRestore
        assertTrue(publishesSharedSummary(section))
        assertFalse(publishesSharedSummary(section.replaceFirst("restoreSuccess = summary", "restoreSuccess = null")))
        assertFalse(publishesSharedSummary(section.replaceFirst("message = summary", "message = \"已恢复\"")))
        assertFalse(publishesSharedSummary(section.replaceFirst("val summary = buildString {", "val summary = \"\"")))
    }

    @Test fun settingsBackupCardReceivesAndRendersPersistentSuccessSlot() {
        val source = settingsScreen
        assertTrue(settingsBackupSuccessIsWired(source))
        val dangling = source.replaceFirst("restoreSuccess = vm.restoreSuccess,", "restoreSuccess = null,")
        assertFalse(settingsBackupSuccessIsWired(dangling))
        val card = backupCard(source)
        assertTrue(card.contains("restoreSuccess: String?"))
        assertTrue(card.contains("restoreSuccess?.let {"))
        assertTrue(successSlotRendersAccent(card))
        assertTrue(card.contains("restoreError?.let {"))
        assertTrue(card.contains("Text(it, color = CiyiWarn, fontSize = 12.sp)"))
        assertFalse(card.contains("delay("))
        assertFalse(card.contains("vm.message"))
        val silent = source.replaceFirst("restoreSuccess?.let {", "restoreSuccess?.hashCode()?.let {")
        assertFalse(backupCard(silent).contains("restoreSuccess?.let {"))
    }

    @Test fun transientFeedTimerAndClearMessageDoNotClearRestoreSuccess() {
        val clear = viewModel.substringAfter("fun clearMessage() {").substringBefore("fun showMessage(")
        assertTrue(clear.contains("message = null"))
        assertFalse(clear.contains("restoreSuccess"))
        assertFalse(feed.contains("restoreSuccess"))
    }

    @Test fun cancelRestoreClearsPersistentSuccess() {
        val section = cancelRestore
        assertTrue(cancelClearsSuccess(section))
        val mutant = section.replaceFirst("restoreSuccess = null", "")
        assertFalse(cancelClearsSuccess(mutant))
    }

    @Test fun pickRestoreClearsPreviousFeedbackBeforeBackgroundParsing() {
        val head = pickRestore.substringBefore("withContext(Dispatchers.IO)")
        assertTrue(head.contains("restoreError = null"))
        assertTrue(head.contains("restoreSuccess = null"))
        val staleError = pickRestore.replaceFirst("restoreError = null", "")
        assertFalse(staleError.substringBefore("withContext(Dispatchers.IO)").contains("restoreError = null"))
        val staleSuccess = pickRestore.replaceFirst("restoreSuccess = null", "")
        assertFalse(staleSuccess.substringBefore("withContext(Dispatchers.IO)").contains("restoreSuccess = null"))
        assertTrue(
            Regex("""\.onFailure\s*\{\s*val reason = it\.message \?: "无法读取备份"\s*restoreError = reason\s*message = reason\s*\}""")
                .containsMatchIn(pickRestore)
        )
        assertTrue(pickRestore.contains("restoreError = null\n                restorePreview = preview"))
    }

    @Test fun confirmAndSyncRetryClearPreviousSuccessBeforeRunning() {
        val confirmHead = confirmRestore.substringBefore("viewModelScope.launch")
        assertTrue(confirmHead.contains("restoreError = null"))
        assertTrue(confirmHead.contains("restoreSuccess = null"))
        val confirmMutant = confirmRestore.replaceFirst("restoreSuccess = null", "")
        assertFalse(confirmMutant.substringBefore("viewModelScope.launch").contains("restoreSuccess = null"))
        val retryHead = retryRestoreSync.substringBefore("viewModelScope.launch")
        assertTrue(retryHead.contains("restoreError = null"))
        assertTrue(retryHead.contains("restoreSuccess = null"))
        val retryMutant = retryRestoreSync.replaceFirst("restoreSuccess = null", "")
        assertFalse(retryMutant.substringBefore("viewModelScope.launch").contains("restoreSuccess = null"))
    }

    private fun publishesSharedSummary(source: String): Boolean =
        source.contains("val summary = buildString {") &&
            source.contains("append(\"已恢复：新增 \${r.words} 词 · \${r.progress} 条进度\")") &&
            source.contains("if (r.logs > 0) append(\" · \${r.logs} 条复习记录\")") &&
            source.contains("if (r.bookmarks > 0) append(\" · \${r.bookmarks} 条卡片夹\")") &&
            source.contains("if (!settingsApplied) append(\" · 设置将在下次启动重试\")") &&
            Regex("""\}\s*message = summary\s*restoreSuccess = summary""").containsMatchIn(source)

    private fun settingsBackupSuccessIsWired(source: String): Boolean =
        Regex(
            """if \(match\.group\.id == "backup"\) \{\s*SettingsBackupCard\(\s*onExportBackup = onExportBackup,\s*onRestoreBackup = onRestoreBackup,\s*restoreError = vm\.restoreError,\s*restoreSuccess = vm\.restoreSuccess,\s*\)"""
        ).containsMatchIn(source) &&
            backupCard(source).contains("restoreSuccess?.let {") &&
            successSlotRendersAccent(backupCard(source))

    private fun successSlotRendersAccent(card: String): Boolean =
        Regex(
            """restoreSuccess\?\.let \{\s*Spacer\(Modifier\.height\(CiyiTokens\.Spacing\.sm\)\)\s*Text\(it, color = CiyiAccent, fontSize = 12\.sp\)\s*\}"""
        ).containsMatchIn(card)

    private fun cancelClearsSuccess(section: String): Boolean =
        Regex("""if \(!restoring && committedRestore == null\) \{\s*restorePreview = null\s*restoreSuccess = null\s*\}""")
            .containsMatchIn(section)

    private fun backupCard(source: String): String =
        source.substringAfter("private fun SettingsBackupCard(").substringBefore("@Composable\nprivate fun SettingsGroupBlock(")

    private val finishCommittedRestore: String by lazy {
        viewModel.substringAfter("private suspend fun finishCommittedRestore(")
            .substringBefore("private suspend fun synchronizeRestoredUi(")
    }
    private val cancelRestore: String by lazy {
        viewModel.substringAfter("fun cancelRestore()").substringBefore("fun confirmRestore(")
    }
    private val pickRestore: String by lazy {
        viewModel.substringAfter("fun pickRestore(uri: Uri)").substringBefore("fun cancelRestore()")
    }
    private val confirmRestore: String by lazy {
        viewModel.substringAfter("fun confirmRestore(").substringBefore("private fun retryRestoreSync()")
    }
    private val retryRestoreSync: String by lazy {
        viewModel.substringAfter("private fun retryRestoreSync()").substringBefore("private suspend fun finishCommittedRestore(")
    }
    private val viewModel: String by lazy { source("src/main/java/com/ciyi/app/ui/MainViewModel.kt") }
    private val settingsScreen: String by lazy { source("src/main/java/com/ciyi/app/ui/SettingsScreen.kt") }
    private val feed: String by lazy { source("src/main/java/com/ciyi/app/ui/FeedScreen.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
