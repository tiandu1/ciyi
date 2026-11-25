package com.ciyi.app.data

import com.ciyi.app.core.Sm2
import com.ciyi.app.core.UndoPlan
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 一次标记的结果：`changed=false` 表示档位与已提交记录相同，库里一行都没写过。 */
internal data class Marked(val event: ReviewHistory.Event, val changed: Boolean)

/** 一次撤销的结果：`restoredGrade` 非空说明只撤回了改判、记录仍然有效。 */
internal data class UndoOutcome(val event: ReviewHistory.Event, val restoredGrade: Int?)

internal class LearningJournal(
    private val db: JournalDatabase,
    private val snapshot: (Long) -> ProgressSnapshot?,
    private val write: (Long, ProgressSnapshot?) -> Unit
) {
    fun events(where: String, args: Array<String>): List<ReviewHistory.Event> =
        db.query("SELECT * FROM learning_events WHERE $where ORDER BY id", args.toList()).map { row ->
            fun text(name: String) = row.getValue(name) as String
            fun long(name: String) = (row.getValue(name) as Number).toLong()
            ReviewHistory.Event(long("id"), text("event_key"), long("lexicon_id"), long("bank_id"),
                ReviewHistory.Kind.valueOf(text("kind")), long("grade").toInt(), long("at"), long("use_fsrs") == 1L,
                (row["log_id"] as? Number)?.toLong(), ReviewHistory.decode(text("before_json")),
                ReviewHistory.decode(text("after_json")), text("audit"), long("revoked") == 1L,
                (row["duration_ms"] as? Number)?.toLong())
        }

    /** 与 [markEntry] 同语义，只取事件本身；调用方需要知道「这次到底写没写」时用 [markEntry]。 */
    fun mark(key: String, wordId: Long, bankId: Long, grade: Int, at: Long,
             useFsrs: Boolean, practice: Boolean, durationMs: Long? = null): ReviewHistory.Event =
        markEntry(key, wordId, bankId, grade, at, useFsrs, practice, durationMs).event

    fun markEntry(key: String, wordId: Long, bankId: Long, grade: Int, at: Long,
                  useFsrs: Boolean, practice: Boolean, durationMs: Long? = null): Marked {
        check(db.inTransaction)
        require(grade in listOf(Sm2.GRADE_AGAIN, Sm2.GRADE_HARD, Sm2.GRADE_GOOD))
        val old = events("event_key=?", arrayOf(key)).singleOrNull()
        val kind = if (practice) ReviewHistory.Kind.PRACTICE else ReviewHistory.Kind.REVIEW
        if (old != null) {
            check(old.wordId == wordId && old.bankId == bankId && old.kind == kind)
            // 档位没变：库里一行都不动，也不该再产出一份撤销凭据。
            if (!old.revoked && old.grade == grade) return Marked(old, false)
            val audit = JSONArray(old.audit).put(JSONObject().put("at", at)
                .put("from", old.grade).put("to", grade).put("wasRevoked", old.revoked))
            // 改判只改评分，时长仍是当初那次学习的读数，不重新计时也不清零。
            return Marked(change(old.copy(grade = grade, revoked = false, audit = audit.toString())), true)
        }
        return Marked(append(wordId, bankId, kind, grade, at, useFsrs, key, durationMs = durationMs), true)
    }

    fun append(wordId: Long, bankId: Long, kind: ReviewHistory.Kind, grade: Int = -1,
               at: Long = System.currentTimeMillis(), useFsrs: Boolean = false,
               key: String = UUID.randomUUID().toString(), baseline: ProgressSnapshot? = null,
               durationMs: Long? = null): ReviewHistory.Event {
        check(db.inTransaction)
        val before = snapshot(wordId)
        val original = ReviewHistory.Event(0, key, wordId, bankId, kind, grade, at, useFsrs, null, before, baseline,
            durationMs = durationMs)
        var event = original.copy(after = ReviewHistory.apply(before, original))
        if (kind == ReviewHistory.Kind.REVIEW) event = event.copy(logId = db.insert("review_log", logValues(event)))
        val id = db.insert("learning_events", values(event))
        // 基线只是给事件流补一个已知状态，写回它等于把本机排期退回备份里的旧值。
        if (kind != ReviewHistory.Kind.PRACTICE && kind != ReviewHistory.Kind.BASELINE) write(wordId, event.after)
        return event.copy(id = id)
    }

    /** 与 [undoOf] 同语义，只取事件本身。 */
    fun undo(entry: UndoEntry): ReviewHistory.Event = undoOf(entry).event

    fun undoOf(entry: UndoEntry): UndoOutcome {
        check(db.inTransaction)
        val old = if (entry.eventKey != null) events("event_key=?", arrayOf(entry.eventKey)).singleOrNull()
            else events("log_id=?", arrayOf(entry.logId.toString())).singleOrNull()
        check(old != null && old.wordId == entry.lexiconId && old.at == entry.at) {
            "这条旧记录没有可验证的排期快照，无法安全撤销"
        }
        if (old.revoked) {
            // 同一次撤销的重试是无害的（尾巴是 action=undo）。但「曾撤销 → 改判改回来 → 撤一级恢复成已撤销」
            // 之后，栈里这份凭据指向的是一条已撤销记录：再撤没有意义，明确拒绝，凭据随事务回滚留在栈里，
            // 交给抽屉「放弃这条撤销」的逃生口，而不是静默吃掉一步还提示「已撤销」。
            check(lastAction(old.audit) != "undoCorrection") { "这条记录已经撤销过，没有可再撤的评分" }
            return UndoOutcome(old, null)
        }
        check(old.kind == ReviewHistory.Kind.REVIEW || old.kind == ReviewHistory.Kind.PRACTICE)
        val now = System.currentTimeMillis()
        val step = UndoPlan.step(lastCorrection(old.audit))
        val restored = step.restoredGrade
        val audit = JSONArray(old.audit).put(JSONObject().put("at", now)
            .put("from", old.grade)
            .apply { if (restored == null) put("action", "undo") else put("action", "undoCorrection") })
        return if (restored == null) {
            UndoOutcome(change(old.copy(revoked = true, audit = audit.toString())), null)
        } else {
            // 改判被撤回：记录回到当初那一档，学习历史与评分行都还在，也仍然欠着一次整条撤销。
            UndoOutcome(change(old.copy(grade = restored, revoked = step.revokedAfter, audit = audit.toString())), restored)
        }
    }

    /** 审计尾条目的 action（撤销 / 回档动作才有）；没有痕迹或坏数据返回 null。 */
    private fun lastAction(audit: String): String? = runCatching {
        val rows = JSONArray(audit)
        if (rows.length() == 0) null else rows.getJSONObject(rows.length() - 1).opt("action") as? String
    }.getOrNull()

    /**
     * 审计尾条目是一次改判（有 from→to、且没带 action）时返回那次改判的来源档位与当时的撤销位；
     * 其余形状（首次评分、撤销或回档留下的条目）都返回 null，交给 [UndoPlan] 判整条撤销。
     * 坏数据按「读不出改判痕迹」处理，宁可整条撤销，也不凭半个痕迹去回档。
     */
    private fun lastCorrection(audit: String): UndoPlan.Correction? = runCatching {
        val rows = JSONArray(audit)
        if (rows.length() == 0) return null
        val last = rows.getJSONObject(rows.length() - 1)
        if (last.has("action") || !last.has("to") || !last.has("from")) return null
        val from = last.getInt("from")
        if (from !in listOf(Sm2.GRADE_AGAIN, Sm2.GRADE_HARD, Sm2.GRADE_GOOD)) return null
        UndoPlan.Correction(from, last.optBoolean("wasRevoked"))
    }.getOrNull()

    private fun change(changed: ReviewHistory.Event): ReviewHistory.Event {
        val following = events("lexicon_id=? AND id>=?", arrayOf(changed.wordId.toString(), changed.id.toString()))
        check(following.isNotEmpty())
        // 外部恢复或旧版写入不应被旧快照覆盖。
        check(snapshot(changed.wordId) == following.last().after) { "进度已发生变化，请重新载入后再操作" }
        var updated = changed
        val replayed = ReviewHistory.replay(listOf(changed) + following.drop(1))
        replayed.forEach { item ->
            var event = item
            if (event.kind == ReviewHistory.Kind.REVIEW) {
                if (event.revoked) {
                    event.logId?.let { db.execute("DELETE FROM review_log WHERE id=?", listOf(it)) }
                    event = event.copy(logId = null)
                } else if (event.logId == null) {
                    event = event.copy(logId = db.insert("review_log", logValues(event)))
                } else db.update("review_log", logValues(event), event.logId!!)
            }
            db.update("learning_events", values(event), event.id)
            if (event.id == changed.id) updated = event
        }
        write(changed.wordId, replayed.last().after)
        return updated
    }

    fun restore(rows: JSONArray, lexMap: Map<Long, Long>, bankMap: Map<Long, Long>,
                logMap: Map<Long, Long>, merge: Boolean) {
        check(db.inTransaction)
        val grouped = (0 until rows.length()).map { rows.getJSONObject(it) }
            .sortedBy { it.getLong("id") }.groupBy { lexMap[it.getLong("lexicon_id")] ?: error("事件对应单词缺失") }
        grouped.forEach { (word, records) ->
            val selected = snapshot(word)
            var started = false
            records.forEach record@{ row ->
                val key = row.getString("event_key")
                val existing = events("event_key=?", arrayOf(key)).singleOrNull()
                if (existing != null) {
                    val duration = if (row.isNull("duration_ms")) null else row.getLong("duration_ms")
                    check(existing.durationMs == duration) { "同一学习事件存在不同修订，合并已取消；可选择替换恢复" }
                    return@record
                }
                val before = ReviewHistory.decode(row.getString("before_json"))
                if (merge && !started) append(word, -1, ReviewHistory.Kind.BASELINE, baseline = before)
                started = true
                val bank = row.getLong("bank_id").let { if (it < 0) -1L else bankMap[it] ?: error("事件对应词库缺失") }
                val event = ReviewHistory.Event(0, key, word, bank,
                    ReviewHistory.Kind.valueOf(row.getString("kind")), row.getInt("grade"), row.getLong("at"),
                    row.getInt("use_fsrs") == 1,
                    if (row.isNull("log_id")) null else logMap[row.getLong("log_id")] ?: error("事件对应评分缺失"),
                    before, ReviewHistory.decode(row.getString("after_json")), row.getString("audit"), row.getInt("revoked") == 1,
                    if (row.isNull("duration_ms")) null else row.getLong("duration_ms"))
                db.insert("learning_events", values(event))
            }
            // 尾部状态不等于当前进度才补锚点：本机在备份之后又学过的词，事件流已经自己追平了进度，
            // 再补一条只是把同一步状态重复一遍。
            if (merge) {
                if (!tailReaches(word, selected)) append(word, -1, ReviewHistory.Kind.BASELINE, baseline = selected)
            } else check(events("lexicon_id=?", arrayOf(word.toString())).last().after == selected) { "备份事件与进度不一致" }
        }
    }

    /** 事件尾部的状态就是当前进度，说明这台机器已经追平，重复恢复不再追加。 */
    private fun tailReaches(word: Long, selected: ProgressSnapshot?): Boolean {
        val tail = events("lexicon_id=?", arrayOf(word.toString())).lastOrNull() ?: return selected == null
        return tail.after == selected
    }

    private fun values(e: ReviewHistory.Event): Map<String, Any?> = linkedMapOf(
        "event_key" to e.key, "lexicon_id" to e.wordId, "bank_id" to e.bankId,
        "kind" to e.kind.name, "grade" to e.grade, "at" to e.at, "use_fsrs" to if (e.useFsrs) 1 else 0,
        "log_id" to e.logId, "before_json" to ReviewHistory.encode(e.before), "after_json" to ReviewHistory.encode(e.after),
        "audit" to e.audit, "revoked" to if (e.revoked) 1 else 0, "duration_ms" to e.durationMs)

    private fun logValues(e: ReviewHistory.Event): Map<String, Any?> = linkedMapOf(
        "lexicon_id" to e.wordId, "bank_id" to e.bankId, "grade" to e.grade, "at" to e.at,
        "prev_state" to (e.before?.state ?: 0), "prev_interval" to (e.before?.intervalDays ?: 0),
        "new_interval" to (e.after?.intervalDays ?: 0), "ease" to (e.after?.ease ?: 2.5))
}
