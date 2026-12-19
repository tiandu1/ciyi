package com.ciyi.app.data

import com.ciyi.app.core.BatchEdit
import com.ciyi.app.core.BatchKind
import com.ciyi.app.core.BatchRequest
import org.json.JSONArray
import org.json.JSONObject

/**
 * 1.28.3 批量编辑与单步撤销。调用方须已开启事务（与 [SenseRecallStore] 同口径）：
 * [apply] 在事务内「捕获改前状态 → 执行」，并把撤销快照写入 learning_meta 单槽（key=[UNDO_KEY]）；
 * [undoLast] 整步回退后清槽。快照不落备份（learning_meta 不参与导出）；只存"上一次"，符合单步撤销口径。
 */
internal class BatchEditStore(private val db: JournalDatabase) {

    companion object {
        const val UNDO_KEY = "last_batch_undo"
    }

    /** @return 实际发生改动的词数（撤销快照仍覆盖全部请求词，以便整步回退）。 */
    fun apply(request: BatchRequest): Int {
        check(db.inTransaction)
        require(request.lexiconIds.isNotEmpty()) { "未选择任何词" }
        require(BatchEdit.validate(request) == null) { BatchEdit.validate(request) ?: "参数缺失" }
        val ids = request.lexiconIds
        val snapshot = JSONArray()
        var changed = 0
        when (request.kind) {
            BatchKind.TAG_ADD -> {
                val tag = request.tag!!.trim()
                ids.forEach { id ->
                    val had = exists("SELECT 1 FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", id, tag)
                    if (!had) {
                        db.execute("INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(?,?)", listOf(id, tag))
                        changed++
                    }
                    snapshot.put(JSONObject().put("id", id).put("had", had))
                }
                persist(request.copy(tag = tag), snapshot)
            }
            BatchKind.TAG_REMOVE -> {
                val tag = request.tag!!.trim()
                ids.forEach { id ->
                    val had = exists("SELECT 1 FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", id, tag)
                    if (had) {
                        db.execute("DELETE FROM word_tags WHERE lexicon_id=? AND tag=?", listOf(id, tag))
                        changed++
                    }
                    snapshot.put(JSONObject().put("id", id).put("had", had))
                }
                persist(request.copy(tag = tag), snapshot)
            }
            BatchKind.FOLDER_ADD -> {
                val folder = request.folderId!!
                val now = System.currentTimeMillis()
                ids.forEach { id ->
                    val had = exists("SELECT 1 FROM folder_items WHERE folder_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", folder, id)
                    if (!had) {
                        db.execute("INSERT OR IGNORE INTO folder_items(folder_id,lexicon_id,created_at) VALUES(?,?,?)", listOf(folder, id, now))
                        changed++
                    }
                    snapshot.put(JSONObject().put("id", id).put("had", had))
                }
                persist(request, snapshot)
            }
            BatchKind.FOLDER_REMOVE -> {
                val folder = request.folderId!!
                ids.forEach { id ->
                    val row = db.query("SELECT created_at FROM folder_items WHERE folder_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", listOf(folder, id)).singleOrNull()
                    if (row != null) {
                        db.execute("DELETE FROM folder_items WHERE folder_id=? AND lexicon_id=?", listOf(folder, id))
                        changed++
                    }
                    snapshot.put(JSONObject().put("id", id).put("had", row != null)
                        .put("createdAt", (row?.get("created_at") as? Number)?.toLong() ?: 0L))
                }
                persist(request, snapshot)
            }
            BatchKind.UNLINK_BANK -> {
                val bank = request.bankId!!
                ids.forEach { id ->
                    val row = db.query("SELECT ord FROM bank_words WHERE bank_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", listOf(bank, id)).singleOrNull()
                    if (row != null) {
                        db.execute("DELETE FROM bank_words WHERE bank_id=? AND lexicon_id=?", listOf(bank, id))
                        changed++
                    }
                    snapshot.put(JSONObject().put("id", id).put("had", row != null)
                        .put("ord", (row?.get("ord") as? Number)?.toInt() ?: 0))
                }
                persist(request, snapshot)
            }
            BatchKind.MARK_KNOWN, BatchKind.RESET_PROGRESS -> {
                val now = System.currentTimeMillis()
                ids.forEach { id ->
                    val before = db.query("SELECT * FROM progress WHERE lexicon_id=CAST(? AS INTEGER)", listOf(id)).singleOrNull()
                    if (request.kind == BatchKind.RESET_PROGRESS) {
                        if (before != null) {
                            db.execute("DELETE FROM progress WHERE lexicon_id=?", listOf(id))
                            changed++
                        }
                    } else {
                        val due = now + BatchEdit.MARK_KNOWN_INTERVAL_DAYS * 86_400_000L
                        if (before == null) {
                            db.execute(
                                "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(?,2,2.5,?,0,0,?)",
                                listOf(id, BatchEdit.MARK_KNOWN_INTERVAL_DAYS, due)
                            )
                            changed++
                        } else if ((before["interval_days"] as? Number)?.toInt() != BatchEdit.MARK_KNOWN_INTERVAL_DAYS) {
                            db.execute(
                                "UPDATE progress SET interval_days=?, due_at=?, state=MAX(state,2) WHERE lexicon_id=?",
                                listOf(BatchEdit.MARK_KNOWN_INTERVAL_DAYS, due, id)
                            )
                            changed++
                        }
                    }
                    snapshot.put(JSONObject().put("id", id).put("before", before?.let { JSONObject(it) } ?: JSONObject.NULL))
                }
                persist(request, snapshot)
            }
        }
        return changed
    }

    fun hasPendingUndo(): Boolean = readUndo() != null

    /** 清除单步撤销槽；与 [UndoStack.clear] 同口径，供恢复/重置/删除词库等破坏性操作统一调用。 */
    fun clearSlot() {
        check(db.inTransaction)
        db.execute("DELETE FROM learning_meta WHERE key=?", listOf(UNDO_KEY))
    }

    /** @return 回退影响的词数；无可撤销操作返回 null。 */
    fun undoLast(): Int? {
        check(db.inTransaction)
        val undo = readUndo() ?: return null
        val kind = BatchKind.valueOf(undo.getString("kind"))
        val tag = undo.optString("tag").takeIf { it.isNotEmpty() }
        val folder = undo.optLong("folderId", 0L).takeIf { it > 0 }
        val bank = undo.optLong("bankId", 0L).takeIf { it > 0 }
        val items = undo.getJSONArray("items")
        var reverted = 0
        for (i in items.length() - 1 downTo 0) {
            val it = items.getJSONObject(i)
            val id = it.getLong("id")
            val had = it.optBoolean("had", false)
            when (kind) {
                BatchKind.TAG_ADD -> if (!had) { db.execute("DELETE FROM word_tags WHERE lexicon_id=? AND tag=?", listOf(id, tag!!)); reverted++ }
                BatchKind.TAG_REMOVE -> if (had) { db.execute("INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(?,?)", listOf(id, tag!!)); reverted++ }
                BatchKind.FOLDER_ADD -> if (!had) { db.execute("DELETE FROM folder_items WHERE folder_id=? AND lexicon_id=?", listOf(folder!!, id)); reverted++ }
                BatchKind.FOLDER_REMOVE -> if (had) { db.execute("INSERT OR IGNORE INTO folder_items(folder_id,lexicon_id,created_at) VALUES(?,?,?)", listOf(folder!!, id, it.optLong("createdAt", System.currentTimeMillis()))); reverted++ }
                BatchKind.UNLINK_BANK -> if (had) { db.execute("INSERT OR IGNORE INTO bank_words(bank_id,lexicon_id,ord) VALUES(?,?,?)", listOf(bank!!, id, it.getInt("ord"))); reverted++ }
                BatchKind.MARK_KNOWN, BatchKind.RESET_PROGRESS -> {
                    val before = if (it.isNull("before")) null else it.getJSONObject("before")
                    if (before == null) {
                        if (db.query("SELECT 1 AS x FROM progress WHERE lexicon_id=CAST(? AS INTEGER)", listOf(id)).isNotEmpty()) {
                            db.execute("DELETE FROM progress WHERE lexicon_id=?", listOf(id)); reverted++
                        }
                    } else {
                        val cols = before.keys().asSequence().toList()
                        db.execute(
                            "INSERT OR REPLACE INTO progress(${cols.joinToString()}) VALUES(${cols.joinToString { "?" }})",
                            cols.map { c -> before.get(c) }
                        )
                        reverted++
                    }
                }
            }
        }
        clearSlot()
        return reverted
    }

    private fun exists(sql: String, vararg args: Any?): Boolean = db.query(sql, args.toList()).isNotEmpty()

    private fun persist(request: BatchRequest, items: JSONArray) {
        val obj = JSONObject().put("kind", request.kind.name).put("items", items)
        request.tag?.let { obj.put("tag", it) }
        request.folderId?.let { obj.put("folderId", it) }
        request.bankId?.let { obj.put("bankId", it) }
        db.execute("INSERT OR REPLACE INTO learning_meta(key,value) VALUES(?,?)", listOf(UNDO_KEY, obj.toString()))
    }

    private fun readUndo(): JSONObject? =
        db.query("SELECT value FROM learning_meta WHERE key= ?", listOf(UNDO_KEY)).singleOrNull()
            ?.let { (it["value"] as? String)?.let { v -> runCatching { JSONObject(v) }.getOrNull() } }
}
