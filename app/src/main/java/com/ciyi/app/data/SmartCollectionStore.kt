package com.ciyi.app.data

import com.ciyi.app.core.SmartCollectionKind
import com.ciyi.app.core.SmartCollectionView
import com.ciyi.app.core.SmartCollections

/**
 * 1.28.2 智能集合查询：全部为只读聚合，不写库、不进备份。
 * 走 [JournalDatabase] 抽象，JVM 侧可用 JDBC 内存库直接验证谓词口径。
 */
internal class SmartCollectionStore(private val db: JournalDatabase) {

    /** 按 [SmartCollectionKind.ORDER] 出全部集合视图。 */
    fun views(bankId: Long, coreOnly: Boolean, now: Long): List<SmartCollectionView> =
        SmartCollectionKind.ORDER.map { SmartCollectionView(it, wordIds(it, bankId, coreOnly, now)) }

    /** 单个集合的命中词 id（按词头字典序）。 */
    fun wordIds(kind: SmartCollectionKind, bankId: Long, coreOnly: Boolean, now: Long): List<Long> {
        val core = if (coreOnly) " AND l.tier=1" else ""
        val (sql, args) = when (kind) {
            SmartCollectionKind.DUE ->
                "SELECT bw.lexicon_id AS id FROM bank_words bw " +
                    "JOIN progress p ON p.lexicon_id=bw.lexicon_id JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND p.state>0 AND p.due_at<=?$core ORDER BY l.headword" to
                    listOf(bankId, now)
            SmartCollectionKind.WEAK ->
                "SELECT bw.lexicon_id AS id FROM bank_words bw " +
                    "JOIN progress p ON p.lexicon_id=bw.lexicon_id JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND p.state>0 AND p.lapses>=?$core ORDER BY l.headword" to
                    listOf(bankId, SmartCollections.WEAK_MIN_LAPSES)
            SmartCollectionKind.RECENT_ERRORS -> {
                val since = now - SmartCollections.RECENT_ERROR_WINDOW_DAYS * 86_400_000L
                "SELECT DISTINCT bw.lexicon_id AS id FROM bank_words bw " +
                    "JOIN review_log r ON r.lexicon_id=bw.lexicon_id JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND r.grade<=2 AND r.at>=?$core ORDER BY l.headword" to
                    listOf(bankId, since)
            }
            SmartCollectionKind.NEW_IMPORTS ->
                "SELECT bw.lexicon_id AS id FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "LEFT JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND (p.lexicon_id IS NULL OR p.state=0)$core ORDER BY l.headword" to
                    listOf(bankId)
            SmartCollectionKind.READING_REFORGE ->
                "SELECT bw.lexicon_id AS id FROM bank_words bw " +
                    "JOIN progress p ON p.lexicon_id=bw.lexicon_id JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND p.state>0 AND p.interval_days>=? AND p.due_at<=?$core ORDER BY l.headword" to
                    listOf(bankId, SmartCollections.REFORGE_MIN_INTERVAL_DAYS, now)
            SmartCollectionKind.MULTI_SENSE_UNMASTERED ->
                "SELECT bw.lexicon_id AS id FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id " +
                    "LEFT JOIN progress p ON p.lexicon_id=bw.lexicon_id " +
                    "WHERE bw.bank_id=? AND (SELECT COUNT(*) FROM word_senses ws WHERE ws.lexicon_id=bw.lexicon_id)>=CAST(? AS INTEGER) " +
                    "AND (p.lexicon_id IS NULL OR p.state=0 OR p.lapses>=CAST(? AS INTEGER))$core ORDER BY l.headword" to
                    listOf(bankId, SmartCollections.MULTI_SENSE_MIN_COUNT, SmartCollections.UNMASTERED_MIN_LAPSES)
        }
        return db.query(sql, args.map { it }).map { (it["id"] as Number).toLong() }
    }
}
