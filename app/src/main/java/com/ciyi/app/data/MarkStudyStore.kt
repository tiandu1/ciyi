package com.ciyi.app.data

/**
 * T9（U-01/U-02）：把 WordRepository.saveStudy / undoLatestMark / discardLatestMark /
 * importLegacyUndoStack 的事务编排原样挪到接收 [JournalDatabase] 的 internal 单元，便于 JVM 行为测试。
 * 调用方负责开启并提交事务；业务语义与原先逐行一致。
 */
internal class MarkStudyStore(private val db: JournalDatabase) {

    fun saveStudy(
        scope: String,
        state: String,
        marks: List<WordRepository.CardMark>
    ): List<ReviewHistory.Event> {
        check(db.inTransaction)
        val journal = journalOf(db)
        val useFsrs = AlgorithmState.useFsrs(db)
        val marked = marks.map { m ->
            journal.markEntry(m.key, m.wordId, m.bankId, m.grade, m.at, useFsrs, m.practice, m.durationMs)
        }
        db.execute("INSERT OR REPLACE INTO study_resume(scope,state) VALUES(?,?)", listOf(scope, state))
        // 没写库的重复提交若也入栈，会把这条老记录的凭据搬到栈顶，撤销就打不到刚才真正标记的那张卡。
        UndoStack(db).push(marked.filter { it.changed }.map { undoEntryOf(it.event) })
        return marked.map { it.event }
    }

    fun undoLatestMark(): UndoResult? {
        check(db.inTransaction)
        val stack = UndoStack(db)
        val entry = stack.pop() ?: return null
        val outcome = journalOf(db).undoOf(entry)
        if (outcome.restoredGrade != null) stack.push(entry)
        return UndoResult(entry, outcome.restoredGrade)
    }

    fun discardLatestMark(): UndoEntry? {
        check(db.inTransaction)
        return UndoStack(db).pop()
    }

    fun importLegacyUndoStack(json: String?): Int {
        val entries = UndoStack.decodeLegacy(json)
        if (entries.isEmpty()) return 0
        check(db.inTransaction)
        val stack = UndoStack(db)
        if (stack.count() > 0) return 0
        stack.push(entries)
        return stack.count()
    }

    private fun undoEntryOf(e: ReviewHistory.Event): UndoEntry {
        val headword = db.query("SELECT headword FROM lexicon WHERE id=?", listOf(e.wordId))
            .firstOrNull()?.get("headword") as? String ?: ""
        return UndoEntry(e.wordId, e.bankId, e.logId ?: -e.id, e.at, headword, e.before, e.key)
    }
}
