package com.ciyi.app.data

/** WS5/B：词库包整包安装/更新的 JVM seam（接收 JournalDatabase，Android 侧仅事务壳） */
data class PackInstallResult(
    val bankId: Long,
    val bankName: String,
    val created: Boolean,
    val added: Int,
    val enriched: Int,
    val linked: Int,
)

/**
 * 按 §4.2：不存在→建库(builtin=0, version=pack 版本)；已存在→整包重建 bank_words（新顺序），
 * lexicon 按小写 headword upsert（只补空字段，不覆盖已有内容），保留原 bank 名称/内置标志与 progress 等共享进度；
 * 重复安装幂等（link 重建但结果行数/ord 一致）。
 */
internal class PackInstallStore(
    private val db: JournalDatabase,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    fun installed(): List<LocalPackState> =
        db.query("SELECT code, version, builtin FROM banks ORDER BY id")
            .mapNotNull { row ->
                val code = row["code"] as? String ?: return@mapNotNull null
                val version = (row["version"] as? Number)?.toInt() ?: 1
                val builtin = ((row["builtin"] as? Number)?.toInt() ?: 0) == 1
                LocalPackState(code, version, builtin)
            }

    fun install(pack: PackExchange.Pack): PackInstallResult {
        check(db.inTransaction) { "installPack 需要事务" }
        val info = pack.info
        val rows = pack.rows.distinctBy { it.headword.lowercase() }
        val existing = db.query(
            "SELECT id, name, builtin, version FROM banks WHERE code=?",
            listOf(info.code)
        ).firstOrNull()
        val created = existing == null
        val bankId: Long
        val bankName: String
        if (existing == null) {
            bankId = db.insert(
                "banks",
                linkedMapOf(
                    "code" to info.code,
                    "name" to info.name,
                    "builtin" to 0,
                    "version" to info.version,
                    "created_at" to now(),
                )
            )
            bankName = info.name
        } else {
            bankId = (existing["id"] as Number).toLong()
            bankName = (existing["name"] as? String)?.takeIf { it.isNotBlank() } ?: info.name
            // 保留 builtin 标志与既有名称（不覆盖用户重命名）；仅推进包版本。
            db.execute("UPDATE banks SET version=? WHERE id=?", listOf(info.version, bankId))
        }
        db.execute("DELETE FROM bank_words WHERE bank_id=?", listOf(bankId))
        val known = HashMap<String, Long>()
        for (row in db.query("SELECT id, headword FROM lexicon")) {
            val word = parseHeadword(row["headword"]) ?: continue
            val id = (row["id"] as? Number)?.toLong() ?: continue
            known[word] = id
        }
        var added = 0
        var enriched = 0
        var linked = 0
        rows.forEachIndexed { index, row ->
            val key = row.headword.lowercase()
            val existingId = known[key]
            val lexiconId: Long
            if (existingId == null) {
                lexiconId = db.insert(
                    "lexicon",
                    linkedMapOf(
                        "headword" to row.headword,
                        "phonetic" to row.phonetic,
                        "pos" to row.pos,
                        "meaning" to row.meaning,
                        "example" to row.example,
                        "example_zh" to row.exampleZh,
                        "mnemonic" to row.mnemonic,
                        "tier" to row.tier,
                    )
                )
                known[key] = lexiconId
                added++
            } else {
                lexiconId = existingId
                if (enrichIfEmpty(lexiconId, row)) enriched++
            }
            db.execute(
                "INSERT OR REPLACE INTO bank_words(bank_id, lexicon_id, ord) VALUES(?,?,?)",
                listOf(bankId, lexiconId, index + 1)
            )
            linked++
        }
        return PackInstallResult(bankId, bankName, created, added, enriched, linked)
    }

    private fun parseHeadword(value: Any?): String? =
        (value as? String)?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    /** 只在原字段为空时补值；返回是否至少补到一个字段（与 WordRepository 既有导入口径一致）。 */
    private fun enrichIfEmpty(lexiconId: Long, row: PackRow): Boolean {
        val cur = db.query(
            "SELECT phonetic,pos,meaning,example,example_zh,mnemonic,tier FROM lexicon WHERE id=?",
            listOf(lexiconId)
        ).firstOrNull() ?: return false
        val pairs = listOf(
            Triple("phonetic", cur["phonetic"] as? String, row.phonetic),
            Triple("pos", cur["pos"] as? String, row.pos),
            Triple("meaning", cur["meaning"] as? String, row.meaning),
            Triple("example", cur["example"] as? String, row.example),
            Triple("example_zh", cur["example_zh"] as? String, row.exampleZh),
            Triple("mnemonic", cur["mnemonic"] as? String, row.mnemonic),
        )
        val updates = pairs.filter { (_, current, incoming) ->
            current.isNullOrBlank() && incoming.isNotBlank()
        }
        val currentTier = (cur["tier"] as? Number)?.toInt() ?: 0
        val tierUpdate = row.tier < currentTier
        if (updates.isEmpty() && !tierUpdate) return false
        val filledField = updates.isNotEmpty()
        val sets = updates.joinToString(", ") { "${it.first}=?" }
        val args = updates.map { it.third }.toMutableList<Any?>()
        val fullSets = if (tierUpdate) {
            args += row.tier
            if (sets.isEmpty()) "tier=?" else "$sets, tier=?"
        } else sets
        db.execute("UPDATE lexicon SET $fullSets WHERE id=?", args + lexiconId)
        return filledField
    }
}
