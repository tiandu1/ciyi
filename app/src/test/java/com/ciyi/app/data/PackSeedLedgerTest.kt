package com.ciyi.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** WS5/B3：首次引导/升级 seed 账本决策（不复活用户已删内置/demo；老用户 85→90 不重导仅记账本）。 */
class PackSeedLedgerTest {

    private fun info(code: String, version: Int = 3, name: String = code) =
        PackInfo(code, name, version, "$code.tsv", 100, 10)

    @Test fun freshInstallImportsOnlyWhenLedgerMissingAndNoBank() {
        val d = PackSeedPolicy.decide(assetVersion = 3, ledger = -1, local = null, code = "cet4")
        assertEquals("cet4", d.code)
        assertEquals(SeedAction.IMPORT, d.action)
        assertFalse(d.upgrade)
        assertEquals(3, d.nextLedger)
        assertEquals("asset_seed_cet4", PackSeedPolicy.ledgerKey("cet4"))
        assertEquals(-1, PackSeedPolicy.ledgerOf(emptyMap(), "cet4"))
    }

    @Test fun oldUserWithSameOrHigherBankVersionOnlyMarksLedger() {
        val same = PackSeedPolicy.decide(3, -1, LocalPackState("cet4", 3, true))
        assertEquals(SeedAction.MARK_LEDGER, same.action)
        assertFalse(same.upgrade)
        assertEquals(3, same.nextLedger)
        val higher = PackSeedPolicy.decide(3, -1, LocalPackState("cet4", 5, true))
        assertEquals(SeedAction.MARK_LEDGER, higher.action)
        assertEquals(3, higher.nextLedger)
    }

    @Test fun existingLowerVersionTriggersUpgradeImport() {
        val d = PackSeedPolicy.decide(3, -1, LocalPackState("cet4", 2, true))
        assertEquals(SeedAction.IMPORT, d.action)
        assertTrue(d.upgrade)
        assertEquals(3, d.nextLedger)
        val d2 = PackSeedPolicy.decide(4, 3, LocalPackState("cet4", 3, true))
        assertEquals(SeedAction.IMPORT, d2.action)
        assertTrue(d2.upgrade)
        assertEquals(4, d2.nextLedger)
    }

    @Test fun userDeletedBankNeverRevived() {
        // 账本已有记录但库不存在 = 用户删过 → NO_REVIVE，只推进账本，不导入
        val d = PackSeedPolicy.decide(3, 2, null, code = "cet6")
        assertEquals(SeedAction.NO_REVIVE, d.action)
        assertFalse(d.upgrade)
        assertEquals(3, d.nextLedger)
        // 即使资产版本升级也不复活
        val d2 = PackSeedPolicy.decide(5, 3, null, code = "cet6")
        assertEquals(SeedAction.NO_REVIVE, d2.action)
        assertEquals(5, d2.nextLedger)
    }

    @Test fun ledgerUpToDateSkips() {
        val d = PackSeedPolicy.decide(3, 3, null, code = "cet4")
        assertEquals(SeedAction.SKIP, d.action)
        assertEquals(3, d.nextLedger)
        val d2 = PackSeedPolicy.decide(3, 4, LocalPackState("cet4", 1, true))
        assertEquals(SeedAction.SKIP, d2.action)
        assertEquals(4, d2.nextLedger)
    }

    @Test fun planProcessesAssetPacksInOrderAndKeepsNonAssetBanksLocal() {
        val assets = listOf(info("cet4", 3, "四级"))
        val local = listOf(
            LocalPackState("cet6", 3, true), // 老用户非资产包（90 资产裁剪后仅 cet4 在 assets）
            LocalPackState("kaoyan", 3, true),
            LocalPackState("ielts", 3, true),
            LocalPackState("demo", 1, true),
        )
        val plan = PackSeedPolicy.plan(assets, local, ledgers = emptyMap())
        assertEquals(1, plan.size)
        assertEquals("cet4", plan[0].code)
        assertEquals(SeedAction.IMPORT, plan[0].action)
        // 老用户已有 cet4 → MARK_LEDGER
        val plan2 = PackSeedPolicy.plan(assets, local + LocalPackState("cet4", 3, true), ledgers = emptyMap())
        assertEquals(SeedAction.MARK_LEDGER, plan2.single().action)
        // 用户删了 cet4（账本 3）→ SKIP 不复活
        val plan3 = PackSeedPolicy.plan(assets, local, ledgers = mapOf("cet4" to 3))
        assertEquals(SeedAction.SKIP, plan3.single().action)
    }

    @Test fun demoFallbackAllowedOnlyWhenManifestUnreadableLedgerEmptyAndZeroBanks() {
        assertTrue(PackSeedPolicy.fallbackDemoAllowed(manifestReadable = false, ledgerEmpty = true, bankCount = 0))
        assertFalse(PackSeedPolicy.fallbackDemoAllowed(manifestReadable = true, ledgerEmpty = true, bankCount = 0))
        assertFalse(PackSeedPolicy.fallbackDemoAllowed(manifestReadable = false, ledgerEmpty = false, bankCount = 0))
        assertFalse(PackSeedPolicy.fallbackDemoAllowed(manifestReadable = false, ledgerEmpty = true, bankCount = 1))
    }

    @Test fun ledgerExtractionFromCiyiPacksPrefsIgnoresForeignAndInvalidEntries() {
        val prefs = mapOf<String, Any?>(
            "asset_seed_cet4" to 3,
            "asset_seed_cet6" to 2L,
            "asset_seed_bad" to "x",
            "other_key" to 9,
        )
        val ledgers = PackSeedPolicy.ledgersFromPrefs(prefs)
        assertEquals(mapOf("cet4" to 3, "cet6" to 2), ledgers)
        assertEquals(-1, PackSeedPolicy.ledgerOf(ledgers, "ielts"))
    }
}
