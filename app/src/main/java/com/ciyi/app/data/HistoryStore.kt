package com.ciyi.app.data

import com.ciyi.app.core.SearchText
import org.json.JSONArray

/**
 * 学习记录：列表查询与两种改判。
 * 写入方法必须在调用方的事务内使用，撤销凭据与改判结果一起提交或回滚。
 */
internal class HistoryStore(
    private val db: JournalDatabase,
    private val journal: LearningJournal,
    private val undo: UndoStack
) {
    /**
     * 按时间倒序分页。筛选都可空：词库、词头/释义关键词、起始时间、只看有改动痕迹的（被更正过或被撤销过）。
     * 默认只列评分类事件，算法切换／重置／基线这类系统事件要显式索取。
     */
    fun rows(
        bankId: Long? = null,
        query: String = "",
        sinceAt: Long? = null,
        onlyCorrected: Boolean = false,
        includeSystem: Boolean = false,
        limit: Int = DEFAULT_LIMIT,
        offset: Int = 0,
        untilAt: Long? = null,
        coreOnly: Boolean = false
    ): List<HistoryRow> {
        val where = ArrayList<String>()
        val args = ArrayList<String>()
        if (!includeSystem) where += "e.kind IN ('REVIEW','PRACTICE')"
        bankId?.let { where += "e.bank_id=?"; args += it.toString() }
        sinceAt?.let { where += "e.at>=?"; args += it.toString() }
        untilAt?.let { where += "e.at<?"; args += it.toString() }
        if (coreOnly) where += "l.tier=1"
        if (onlyCorrected) where += "e.audit<>'[]'"
        val q = SearchText.normalize(query)
        if (q.isNotEmpty()) {
            val like = "%${SearchText.escapeLike(q)}%"
            where += "(l.headword LIKE ? ESCAPE '\\' OR l.meaning LIKE ? ESCAPE '\\')"
            args += like; args += like
        }
        val sql = "SELECT e.id,e.event_key,e.lexicon_id,e.bank_id,e.kind,e.grade,e.at,e.use_fsrs," +
            "e.revoked,e.audit,l.headword,l.meaning,COALESCE(b.name,'') AS bank_name " +
            "FROM learning_events e JOIN lexicon l ON l.id=e.lexicon_id " +
            "LEFT JOIN banks b ON b.id=e.bank_id " +
            (if (where.isEmpty()) "" else "WHERE " + where.joinToString(" AND ") + " ") +
            // 分页参数是 Int，直接写进语句，避免以文本绑定 LIMIT/OFFSET 触发类型转换分支。
            "ORDER BY e.at DESC,e.id DESC LIMIT $limit OFFSET $offset"
        return db.query(sql, args).map { row ->
            fun long(name: String) = (row.getValue(name) as Number).toLong()
            fun text(name: String) = row.getValue(name) as String
            val audit = text("audit")
            HistoryRow(
                eventId = long("id"), eventKey = text("event_key"), lexiconId = long("lexicon_id"),
                bankId = long("bank_id"), bankName = text("bank_name"), headword = text("headword"),
                meaning = text("meaning"), kind = ReviewHistory.Kind.valueOf(text("kind")),
                grade = long("grade").toInt(), at = long("at"), useFsrs = long("use_fsrs") == 1L,
                revoked = long("revoked") == 1L, audit = audit, corrections = countCorrections(audit)
            )
        }
    }

    /**
     * 纠正当时的误标：沿用原事件键与原时间，只改档位并重放同词后续事件，
     * 学习次数与复习记录条数都不增加，更正痕迹写进 audit。
     * 已撤销的记录与非复习记录不改，档位没变也不算改判，三种情况都返回 false。
     */
    fun amend(eventKey: String, grade: Int, now: Long = System.currentTimeMillis()): Boolean {
        check(db.inTransaction)
        val old = journal.events("event_key=?", arrayOf(eventKey)).singleOrNull() ?: return false
        if (old.kind != ReviewHistory.Kind.REVIEW || old.revoked || old.grade == grade) return false
        val amended = journal.mark(old.key, old.wordId, old.bankId, grade, now, old.useFsrs, false)
        undo.push(credentialOf(amended))
        return true
    }

    /** 现在重新复习：追加一条新复习事件（新键、新时间），因此新增一次学习与一条凭据并重算排期。 */
    fun reviewNow(lexiconId: Long, bankId: Long, grade: Int, useFsrs: Boolean,
                  at: Long = System.currentTimeMillis()): ReviewHistory.Event {
        check(db.inTransaction)
        val event = journal.append(lexiconId, bankId, ReviewHistory.Kind.REVIEW, grade, at, useFsrs)
        undo.push(credentialOf(event))
        return event
    }

    private fun credentialOf(e: ReviewHistory.Event): UndoEntry {
        val headword = db.query("SELECT headword FROM lexicon WHERE id=?", listOf(e.wordId))
            .firstOrNull()?.get("headword") as? String ?: ""
        return UndoEntry(e.wordId, e.bankId, e.logId ?: -e.id, e.at, headword, e.before, e.key)
    }

    companion object {
        const val DEFAULT_LIMIT = 80

        /** 更正痕迹是追加式数组，长度即「被改判过几次」；坏数据按 0 次处理，不让列表整体失败。 */
        fun countCorrections(audit: String): Int = runCatching { JSONArray(audit).length() }.getOrDefault(0)
    }
}
