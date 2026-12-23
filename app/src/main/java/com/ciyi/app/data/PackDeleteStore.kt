package com.ciyi.app.data

import java.io.File

/**
 * WS5/B3：删除词库的 DB/文件/prefs 清理 seam（纯 JVM 可测）。
 * 口径（§4.3）：
 * - DB：任意库（含内置）可删；bank_words/banks 删；review_log/learning_events/spell_log 的 bank_id 置 -1；
 *   study_resume 清空；undo 栈/批量撤销槽清空；lexicon/progress/word_tags/folder_items/personal_word_content/
 *   achievement_unlocks 等共享数据按既有口径保留（不物理删）。
 * - 文件：cacheDir/packs 下该库 `id-v*.zip(.part)` 清理，目录空则删；filesDir/backups 保留。
 * - prefs：resume_<bankId> / last_ord_<bankId> / last_word_<bankId> / widget_bank_<widgetId>=bankId；
 *   保留 current_bank 由 VM 既有逻辑回退；不触碰 ciyi_packs 的 asset_seed_cet4 等白名单键。
 */
data class BankDeleteOutcome(
    val bankId: Long,
    val deleted: Boolean,
    val relinkedReviewLogs: Int,
    val relinkedLearningEvents: Int,
    val relinkedSpellLogs: Int,
)

internal class PackDeleteStore(private val db: JournalDatabase) {
    fun delete(bankId: Long): BankDeleteOutcome {
        check(db.inTransaction) { "deleteBank 需要事务" }
        val exists = db.query("SELECT 1 AS x FROM banks WHERE id=?", listOf(bankId)).isNotEmpty()
        check(exists) { "词库不存在：$bankId" }
        val beforeReview = countLogs("review_log", bankId)
        val beforeEvents = countLogs("learning_events", bankId)
        val beforeSpell = countLogs("spell_log", bankId)
        db.execute("UPDATE review_log SET bank_id=-1 WHERE bank_id=?", listOf(bankId))
        db.execute("UPDATE learning_events SET bank_id=-1 WHERE bank_id=?", listOf(bankId))
        db.execute("UPDATE spell_log SET bank_id=-1 WHERE bank_id=?", listOf(bankId))
        db.execute("DELETE FROM study_resume")
        db.execute("DELETE FROM bank_words WHERE bank_id=?", listOf(bankId))
        db.execute("DELETE FROM banks WHERE id=?", listOf(bankId))
        clearUndoHistory(db)
        return BankDeleteOutcome(
            bankId = bankId,
            deleted = true,
            relinkedReviewLogs = beforeReview,
            relinkedLearningEvents = beforeEvents,
            relinkedSpellLogs = beforeSpell,
        )
    }

    private fun countLogs(table: String, bankId: Long): Int =
        (db.query("SELECT COUNT(*) AS n FROM $table WHERE bank_id=?", listOf(bankId)).single()["n"] as Number).toInt()
}

object PackDeleteCleanup {
    /** 只生成待删除/清理白名单，不直接改 prefs；键集合确定性可测。 */
    fun prefsKeysToClear(allPrefs: Map<String, Any?>, bankId: Long): Set<String> {
        val out = LinkedHashSet<String>()
        out += "resume_$bankId"
        out += "last_ord_$bankId"
        out += "last_word_$bankId"
        allPrefs.forEach { (key, value) ->
            if (key.startsWith("widget_bank_") && (value as? Number)?.toLong() == bankId) out += key
        }
        return out
    }

    private fun belongsToPack(name: String, id: String): Boolean {
        val prefix = "$id-v"
        if (!name.startsWith(prefix)) return false
        val rest = name.removePrefix(prefix)
        if (rest.endsWith(".zip")) return rest.removeSuffix(".zip").all { it.isDigit() } && rest.removeSuffix(".zip").isNotEmpty()
        if (rest.endsWith(".zip.part")) {
            val version = rest.removeSuffix(".zip.part")
            return version.isNotEmpty() && version.all { it.isDigit() }
        }
        return false
    }

    /**
     * 删除某词库对应的缓存包/临时文件（cacheDir/packs 下 `<id>-v<N>.zip` / `.zip.part`）；
     * activeFiles 内的当前活跃下载不删；目录空则删除目录；不触碰目录外文件。
     * 返回删除的文件数。
     */
    fun cleanupPackFiles(packsDir: File, id: String, activeFiles: Set<String> = emptySet()): Int {
        if (!packsDir.exists() || !packsDir.isDirectory) return 0
        var deleted = 0
        packsDir.listFiles()?.forEach { f ->
            if (f.isFile && belongsToPack(f.name, id) && f.name !in activeFiles && f.delete()) deleted++
        }
        if (packsDir.listFiles()?.isEmpty() == true) packsDir.delete()
        return deleted
    }
}
