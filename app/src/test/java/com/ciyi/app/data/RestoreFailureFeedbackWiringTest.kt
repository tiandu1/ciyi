package com.ciyi.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

class RestoreFailureFeedbackWiringTest {
    @Test fun pickRestorePassesDeclaredSizeIntoBoundedReader() {
        val source = pickRestore
        assertTrue(pickRestoreReadsDeclaredSize(source))
        val mutant = viewModel.replaceFirst(
            "?.use { BackupReading.read(it, declaredSize = declaredFileSize(uri)) }",
            "?.use { BackupReading.read(it) }"
        )
        assertFalse(pickRestoreReadsDeclaredSize(mutant))
    }

    @Test fun pickRestoreFailureKeepsReasonInPersistentRestoreError() {
        val source = pickRestore
        assertTrue(pickRestoreFailureIsSurfaced(source))
        val mutant = source.replaceFirst("restoreError = reason", "restoreError = null")
        assertFalse(pickRestoreFailureIsSurfaced(mutant))
        assertTrue(source.contains("restoreError = null\n                restorePreview = preview"))
    }

    @Test fun declaredFileSizeUsesProviderSizeWithDescriptorFallback() {
        val helper = viewModel
            .substringAfter("private fun declaredFileSize(uri: Uri): Long?")
            .substringBefore("// ------------------------------------------------------------------ 词库包交换")
        assertTrue(helper.contains("resultUnlessCancelled {"))
        assertTrue(helper.contains("query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)"))
        assertTrue(helper.contains("if (c.moveToFirst() && !c.isNull(0)) size = c.getLong(0)"))
        assertTrue(helper.contains("openAssetFileDescriptor(uri, \"r\")?.use { size = it.length }"))
        assertTrue(helper.contains("size?.takeIf { it >= 0L }"))
        assertTrue(helper.contains("}.getOrNull()"))
        val mutant = viewModel.replaceFirst("openAssetFileDescriptor(uri, \"r\")", "openInputStream(uri)")
        assertFalse(mutant.contains("openAssetFileDescriptor(uri, \"r\")?.use { size = it.length }"))
    }

    @Test fun settingsBackupCardReceivesAndRendersPersistentRestoreError() {
        val source = settingsScreen
        assertTrue(settingsBackupErrorIsWired(source))
        val danglingCall = source.replaceFirst("restoreError = vm.restoreError,", "restoreError = null,")
        assertFalse(settingsBackupErrorIsWired(danglingCall))
        val card = backupCard(source)
        assertTrue(card.contains("restoreError: String?"))
        assertTrue(card.contains("restoreError?.let {"))
        assertTrue(card.contains("Text(it, color = CiyiWarn, fontSize = 12.sp)"))
        assertFalse(card.contains("delay("))
        assertFalse(card.contains("vm.message"))
        val silentCard = source.replaceFirst("restoreError?.let {", "restoreError?.hashCode()?.let {")
        assertFalse(backupCard(silentCard).contains("restoreError?.let {"))
    }

    @Test fun transientFeedMessageTimerDoesNotClearRestoreError() {
        val clear = viewModel.substringAfter("fun clearMessage() {").substringBefore("fun showMessage(")
        assertTrue(clear.contains("message = null"))
        assertFalse(clear.contains("restoreError"))
        assertTrue(viewModel.contains("var restoreError by mutableStateOf<String?>(null); private set"))
        assertFalse(feed.contains("restoreError"))
    }

    private fun pickRestoreReadsDeclaredSize(source: String): Boolean =
        source.contains("?.use { BackupReading.read(it, declaredSize = declaredFileSize(uri)) }")

    private fun pickRestoreFailureIsSurfaced(source: String): Boolean =
        Regex(
            """\.onFailure\s*\{\s*val reason = it\.message \?: "无法读取备份"\s*restoreError = reason\s*message = reason\s*\}"""
        ).containsMatchIn(source)

    private fun settingsBackupErrorIsWired(source: String): Boolean =
        Regex(
            """if \(match\.group\.id == "backup"\) \{\s*SettingsBackupCard\(\s*onExportBackup = onExportBackup,\s*onRestoreBackup = onRestoreBackup,\s*restoreError = vm\.restoreError,\s*restoreSuccess = vm\.restoreSuccess,\s*\)"""
        ).containsMatchIn(source) &&
            backupCard(source).contains("restoreError?.let {")

    private fun backupCard(source: String): String =
        source.substringAfter("private fun SettingsBackupCard(").substringBefore("@Composable\nprivate fun SettingsGroupBlock(")

    private val pickRestore: String by lazy {
        viewModel.substringAfter("fun pickRestore(uri: Uri)").substringBefore("fun cancelRestore()")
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
