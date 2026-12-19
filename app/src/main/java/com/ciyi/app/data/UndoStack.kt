package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject

/** 一次标记的撤销凭据：事件键（旧格式只有日志行 id）+ 标记前的进度快照（null 表示此前从未标记）。 */
data class UndoEntry(
    val lexiconId: Long,
    val bankId: Long,
    val logId: Long,
    val at: Long,
    val headword: String,
    val before: ProgressSnapshot?,
    val eventKey: String? = null
)

/**
 * 一次撤销的实际结果：`restoredGrade` 非空表示这条记录最近一次动作是改判，只回到那一档，
 * 记录仍然有效；为空才是整条撤销。UI 用它决定该把「已提交档位」改回去还是删掉。
 */
data class UndoResult(val entry: UndoEntry, val restoredGrade: Int?)

/**
 * 撤销栈：LIFO，最多 20 条，落在 undo_stack 表里。
 * 入栈与标记提交、改判重算共用同一个 SQLite 事务，杀进程不会留下「已记分但撤销凭据丢失」的窗口。
 * 栈是易失状态，不进备份。
 */
internal class UndoStack(private val db: JournalDatabase) {

    fun count(): Int = (db.query("SELECT count(*) AS n FROM undo_stack").single()["n"] as Number).toInt()

    fun peek(): UndoEntry? = topRow()?.let(::entryOf)

    /** 取出栈顶凭据；调用方须在撤销写入的同一事务内调用，回滚时凭据自动留下。 */
    fun pop(): UndoEntry? {
        check(db.inTransaction)
        val row = topRow() ?: return null
        db.execute("DELETE FROM undo_stack WHERE seq=?", listOf((row.getValue("seq") as Number).toLong()))
        return entryOf(row)
    }

    fun push(entries: List<UndoEntry>) = entries.forEach { push(it) }

    fun push(entry: UndoEntry) {
        check(db.inTransaction)
        // 更正一条已提交记录时，它原有的凭据要移到栈顶，不然撤销会打到别的词上。
        entry.eventKey?.let { db.execute("DELETE FROM undo_stack WHERE event_key=?", listOf(it)) }
        db.insert("undo_stack", values(entry))
        db.execute(
            "DELETE FROM undo_stack WHERE seq NOT IN (SELECT seq FROM undo_stack ORDER BY seq DESC LIMIT ?)",
            listOf(MAX)
        )
    }

    fun clear() {
        check(db.inTransaction)
        db.execute("DELETE FROM undo_stack")
    }

    private fun topRow() = db.query("SELECT * FROM undo_stack ORDER BY seq DESC LIMIT 1").firstOrNull()

    private fun values(e: UndoEntry): Map<String, Any?> = linkedMapOf(
        "lexicon_id" to e.lexiconId, "bank_id" to e.bankId, "log_id" to e.logId, "at" to e.at,
        "headword" to e.headword, "event_key" to e.eventKey, "before_json" to ReviewHistory.encode(e.before))

    private fun entryOf(row: Map<String, Any?>) = UndoEntry(
        lexiconId = (row.getValue("lexicon_id") as Number).toLong(),
        bankId = (row.getValue("bank_id") as Number).toLong(),
        logId = (row.getValue("log_id") as Number).toLong(),
        at = (row.getValue("at") as Number).toLong(),
        headword = row["headword"] as String? ?: "",
        before = ReviewHistory.decode(row.getValue("before_json") as String),
        eventKey = row["event_key"] as String?)

    companion object {
        const val MAX = 20

        /** 1.7 及以前把栈存在 SharedPreferences 的 undo_stack 键里，升级时一次性搬进表。 */
        fun decodeLegacy(json: String?): List<UndoEntry> {
            if (json.isNullOrBlank()) return emptyList()
            val array = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
            val list = ArrayList<UndoEntry>()
            for (i in 0 until array.length()) {
                val entry = runCatching {
                    val row = array.getJSONObject(i)
                    UndoEntry(
                        lexiconId = row.getLong("lexicon_id"), bankId = row.getLong("bank_id"),
                        logId = row.getLong("log_id"), at = row.getLong("at"),
                        headword = row.optString("headword", ""),
                        before = if (row.isNull("before")) null else decodeSnapshot(row.getJSONObject("before")),
                        eventKey = if (row.isNull("event_key")) null else row.getString("event_key"))
                }.getOrNull()
                if (entry != null) list += entry
            }
            return list.takeLast(MAX)
        }

        private fun decodeSnapshot(b: JSONObject) = ProgressSnapshot(
            state = b.getInt("state"), ease = b.getDouble("ease"),
            intervalDays = b.getInt("interval_days"), reps = b.getInt("reps"), lapses = b.getInt("lapses"),
            dueAt = b.getLong("due_at"), lastReviewAt = b.getLong("last_review_at"),
            lastGrade = b.getInt("last_grade"),
            fsrsState = b.optInt("fsrs_state", 0), fsrsStability = b.optDouble("fsrs_stability", 0.0),
            fsrsDifficulty = b.optDouble("fsrs_difficulty", 0.0), fsrsIntervalDays = b.optInt("fsrs_interval_days", 0),
            fsrsLastReviewAt = b.optLong("fsrs_last_review_at", 0L),
            sm2State = b.optInt("sm2_state", b.getInt("state")),
            sm2IntervalDays = b.optInt("sm2_interval_days", b.getInt("interval_days")))
    }
}

/** 破坏性操作（恢复/重置/删除词库）统一清空两类撤销凭据：评分撤销栈与批量单步撤销槽；调用方须已开启事务。 */
internal fun clearUndoHistory(db: JournalDatabase) {
    UndoStack(db).clear()
    BatchEditStore(db).clearSlot()
}
