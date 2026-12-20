package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * T9（K-07）：恢复成功后清理会话偏好的纯函数规则——只清 resume_* / last_ord_*，
 * 不动 current_bank / algo_mode 等其它键；并守护 MainViewModel 仍走该函数且 commit 结尾。
 */
class SessionPrefsClearingTest {

    @Test fun onlyResumeAndLastOrdKeysAreCleared() {
        val keys = listOf(
            "resume_1", "resume_2", "last_ord_1", "last_ord_2", "resume_", "last_ord_",
            "current_bank", "algo_mode", "spell_folder", "resume", "last_ord", "last_ord_x_extra", "drawer_sections"
        )
        assertEquals(
            listOf("resume_1", "resume_2", "last_ord_1", "last_ord_2", "resume_", "last_ord_", "last_ord_x_extra"),
            restoredSessionKeysToClear(keys)
        )
        assertTrue(restoredSessionKeysToClear(emptyList()).isEmpty())
        assertTrue(restoredSessionKeysToClear(listOf("current_bank", "algo_mode")).isEmpty())
    }

    @Test fun mainViewModelUsesThePureKeyFilterAndStillCommits() {
        val viewModel = source("src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val body = viewModel.substringAfter("private fun clearRestoredSessionPrefs()")
            .substringBefore("private fun decodeText(")
        assertTrue(body.contains("restoredSessionKeysToClear(prefs.all.keys).forEach { remove(it) }"))
        assertTrue(body.trim().endsWith(".commit()"))
        assertFalse("不得再内联过滤器", body.contains("startsWith(\"resume_\")"))
        val mutant = body.replaceFirst("restoredSessionKeysToClear(prefs.all.keys)", "prefs.all.keys")
        assertFalse(mutant.contains("restoredSessionKeysToClear(prefs.all.keys).forEach { remove(it) }"))
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
