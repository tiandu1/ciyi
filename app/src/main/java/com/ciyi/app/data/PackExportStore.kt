package com.ciyi.app.data

/**
 * 词库包导出的取数：库信息 + 按 `ord` 排序的词行，两次查询收进同一次只读快照。
 *
 * 之前两条语句各自执行、中间没有快照：若正好有评分或导入插进来，导出的包就会出现
 * 「库名/库码取自 t1、词行取自 t2」的拼盘——包能打开，但内容对不上任何一次真实状态。
 */
internal class PackExportStore(private val db: JournalDatabase) {

    fun pack(bankId: Long): ByteArray = db.readSnapshot {
        val bank = db.query("SELECT code, name FROM banks WHERE id=?", listOf(bankId)).firstOrNull()
        val code = bank?.get("code") as? String ?: "bank"
        val name = bank?.get("name") as? String ?: "词库"
        val rows = db.query(
            "SELECT l.headword, l.phonetic, l.pos, l.meaning, l.example, l.example_zh, l.mnemonic, l.tier" +
                " FROM bank_words bw JOIN lexicon l ON l.id=bw.lexicon_id" +
                " WHERE bw.bank_id=? ORDER BY bw.ord", listOf(bankId)
        ).map { row ->
            // 字段一律兜成空串：PackExchange.row 会对每列做 replace，NULL 列以前会当场抛异常，
            // 导出只剩一句「导出失败，请重试」。
            fun text(key: String) = row[key] as? String ?: ""
            PackRow(
                text("headword"), text("phonetic"), text("pos"), text("meaning"),
                text("example"), text("example_zh"), text("mnemonic"),
                (row["tier"] as? Number)?.toInt() ?: 2, "ciyi"
            )
        }
        PackExchange.build(code, name, rows)
    }
}
