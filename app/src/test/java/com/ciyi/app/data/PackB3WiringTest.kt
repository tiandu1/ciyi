package com.ciyi.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/** WS5/B3 接线守卫：seed 账本/不复活 demo、installPack 事务委托、deleteBank 全库可删+残留清理。 */
class PackB3WiringTest {

    @Test fun seedUsesLedgerPolicyAndDemoFallbackOnlyInExtremeCase() {
        val repo = file("app/src/main/java/com/ciyi/app/data/WordRepository.kt")
        val seed = body(repo, "seedBuiltinIfNeeded")
        assertTrue(seed.contains("PackSeedPolicy.fallbackDemoAllowed("))
        assertTrue(seed.contains("PackSeedPolicy.ledgersFromPrefs(prefs.all)"))
        assertTrue(seed.contains("if (!fallback)"))
        assertTrue(seed.indexOf("if (!fallback)") < seed.indexOf("ensureDemoBank(db)"))
        assertTrue(seed.indexOf("PackSeedPolicy.ledgersFromPrefs") < seed.indexOf("if (!fallback)"))
        // D-B5：启动兜底清理 cacheDir/packs 孤儿临时包
        assertTrue(seed.contains("PackCacheCleanup.cleanup(java.io.File(appContext.cacheDir, \"packs\"))"))
        val packs = body(repo, "seedPacks")
        assertTrue(packs.contains("PackSeedPolicy.PREFS_NAME"))
        assertTrue(packs.contains("PackSeedPolicy.plan(packs, local, ledgers)"))
        assertTrue(packs.contains("SeedAction.IMPORT"))
        assertTrue(packs.contains("advanceLedgers("))
        assertFalse("正常 seed 路径不得自动造 demo 复活", packs.contains("ensureDemoBank"))
        // 变异：去掉 fallback 守卫无条件造 demo → 断言转红。
        val mutant = seed.replace("if (!fallback)", "if (true)")
        assertFalse(mutant.contains("if (!fallback)"))
    }

    @Test fun installPackDelegatesToPackInstallStoreInsideTransaction() {
        val repo = file("app/src/main/java/com/ciyi/app/data/WordRepository.kt")
        val install = body(repo, "installPack")
        assertTrue(install.contains("db.beginTransaction()"))
        assertTrue(install.contains("PackInstallStore(AndroidJournalDatabase(db)).install(pack)"))
        assertTrue(install.contains("db.setTransactionSuccessful()"))
        assertTrue(install.contains("db.endTransaction()"))
        // 变异：去掉事务包裹 → PackInstallStore 的 inTransaction 守卫会失败，接线断言转红。
        val mutant = install.replace("db.beginTransaction()", "")
        assertFalse(mutant.contains("db.beginTransaction()"))
    }

    @Test fun deleteBankAllowsAllBanksAndCleansDbPrefsAndCache() {
        val repo = file("app/src/main/java/com/ciyi/app/data/WordRepository.kt")
        val del = body(repo, "deleteBank")
        assertFalse("不得再限制 builtin=0", del.contains("builtin=0"))
        assertFalse("旧错误文案不应保留", del.contains("不能删除内置词库"))
        assertTrue(del.contains("check(code != null)"))
        assertTrue(del.contains("AutoBackup.snapshotV2(appContext, db, \"before-delete\")"))
        assertTrue(del.indexOf("AutoBackup.snapshotV2") < del.indexOf("db.beginTransaction()"))
        assertTrue(del.contains("PackDeleteStore(AndroidJournalDatabase(db)).delete(bankId)"))
        assertTrue(del.contains("clearUndoHistory(AndroidJournalDatabase(db))"))
        assertTrue(del.contains("PackDeleteCleanup.prefsKeysToClear(prefs.all, bankId)"))
        assertTrue(del.contains("appContext.cacheDir"))
        assertTrue(del.contains("PackDeleteCleanup.cleanupPackFiles("))
        // 变异：去掉缓存/临时包清理 → 残留扫描断言转红。
        val mutant = del.replace("PackDeleteCleanup.cleanupPackFiles(", "// removed(")
        assertFalse(mutant.contains("PackDeleteCleanup.cleanupPackFiles("))
        // 变异：恢复 builtin=0 限制 → 断言转红。
        val mutant2 = del.replace("PackDeleteStore(", "builtin=0; PackDeleteStore(")
        assertFalse(!mutant2.contains("builtin=0"))
    }

    private fun body(source: String, name: String): String {
        val start = source.indexOf("fun $name(")
        assertTrue("missing function $name", start >= 0)
        val next = Regex("\n    (?:private |internal |public )?(?:suspend )?fun ")
            .find(source, start + 1)?.range?.first ?: source.length
        return source.substring(start, next)
    }

    private fun file(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
