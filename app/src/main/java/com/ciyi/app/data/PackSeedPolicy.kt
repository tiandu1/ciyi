package com.ciyi.app.data

/** WS5/B3：首次引导/升级 seed 账本决策（纯函数；prefs 文件 ciyi_packs，键 asset_seed_<code>）。 */
enum class SeedAction { SKIP, NO_REVIVE, MARK_LEDGER, IMPORT }

data class SeedDecision(
    val code: String,
    val action: SeedAction,
    val upgrade: Boolean,
    val nextLedger: Int,
)

object PackSeedPolicy {
    /** 独立 prefs 文件（不进 Settings 快照/备份）；仅存引导账本键 asset_seed_<code>。 */
    const val PREFS_NAME = "ciyi_packs"
    const val LEDGER_KEY_PREFIX = "asset_seed_"

    fun ledgerKey(code: String): String = "$LEDGER_KEY_PREFIX$code"

    /** 读账本：缺省 -1（从未处理过该内置资产）。 */
    fun ledgerOf(ledgers: Map<String, Int>, code: String): Int = ledgers[code] ?: -1

    /**
     * §4.1 五步：
     * 1) ledger >= 资产版本 → SKIP；
     * 2) 库不存在且 ledger >= 0 → 用户已删除，NO_REVIVE（只推进账本，不导入）；
     * 3) 库存在且 version >= 资产版本 → MARK_LEDGER（85→90 老用户不重导，仅记账本）；
     * 4) 否则（全新装 ledger<0 && 无库，或未删且版本更低）→ IMPORT，库存在即 upgrade=true。
     */
    fun decide(assetVersion: Int, ledger: Int, local: LocalPackState?, code: String = local?.code ?: ""): SeedDecision {
        return when {
            ledger >= assetVersion -> SeedDecision(code, SeedAction.SKIP, false, ledger)
            local == null && ledger >= 0 -> SeedDecision(code, SeedAction.NO_REVIVE, false, assetVersion)
            local == null -> SeedDecision(code, SeedAction.IMPORT, false, assetVersion)
            local.version >= assetVersion -> SeedDecision(code, SeedAction.MARK_LEDGER, false, assetVersion)
            else -> SeedDecision(code, SeedAction.IMPORT, true, assetVersion)
        }
    }

    /** 批量计划：按 assets manifest 顺序；本地库按 code 匹配；返回每包的决策（code 填入决策）。 */
    fun plan(
        assetPacks: List<PackInfo>,
        localBanks: List<LocalPackState>,
        ledgers: Map<String, Int>,
    ): List<SeedDecision> {
        val byCode = localBanks.associateBy { it.code }
        return assetPacks.map { pack ->
            val local = byCode[pack.code]?.copy(code = pack.code)
            decide(pack.version, ledgerOf(ledgers, pack.code), local).copy(code = pack.code)
        }
    }

    /**
     * 示例词库 fallback 仅允许：assets manifest 不可读 && 账本为空 && 0 库；
     * 用户删光词库后不得复活 demo/内置（正常路径不调用 ensureDemoBank）。
     */
    fun fallbackDemoAllowed(manifestReadable: Boolean, ledgerEmpty: Boolean, bankCount: Int): Boolean =
        !manifestReadable && ledgerEmpty && bankCount == 0

    /** 由当前 prefs 中 ciyi_packs 的 entrySet 提取账本值（非 key 前缀/非数字忽略）。 */
    fun ledgersFromPrefs(prefs: Map<String, Any?>): Map<String, Int> {
        val out = HashMap<String, Int>()
        prefs.forEach { (key, value) ->
            if (!key.startsWith(LEDGER_KEY_PREFIX)) return@forEach
            val n = (value as? Number)?.toInt() ?: return@forEach
            out[key.removePrefix(LEDGER_KEY_PREFIX)] = n
        }
        return out
    }
}
