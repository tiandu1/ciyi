package com.ciyi.app.data

import org.json.JSONArray

/**
 * 一次「对某义项的独立回忆」记录。与整词评分/排期解耦：只写 sense_recall_events，
 * 不碰 progress/learning_events。eventKey 幂等（同 key 重复提交内容必须一致）。
 * source 区分评分自动产生（AUTO）与用户手动标记（MANUAL）。
 */
data class SenseRecall(
    val eventKey: String,
    val senseId: String,
    val lexiconId: Long,
    val grade: Int,
    val at: Long,
    val durationMs: Long = 0,
    val source: String = RecallSource.AUTO
)

/** 回忆事件来源。SQLite 无法对 ALTER 列加 CHECK，取值在写入层强制。 */
object RecallSource {
    const val AUTO = "AUTO"
    const val MANUAL = "MANUAL"
    val ALL = setOf(AUTO, MANUAL)
}

internal class SenseRecallStore(private val db: JournalDatabase) {

    /** 批量记录某卡各义项的回忆；eventKey 由调用方按会话+卡+义项派生，幂等。 */
    fun recordAll(recalls: List<SenseRecall>) {
        check(db.inTransaction)
        recalls.forEach { record(it) }
    }

    /** 撤销某会话+某卡的全部义项回忆（按 event_key 前缀标记 revoked，不删行）。 */
    fun revokePrefix(keyPrefix: String) {
        check(db.inTransaction)
        db.execute("UPDATE sense_recall_events SET revoked=1 WHERE event_key LIKE ? AND revoked=0",
            listOf(keyPrefix + "%"))
    }

    fun record(recall: SenseRecall) {
        check(db.inTransaction)
        require(recall.eventKey.isNotBlank()) { "回忆事件键不能为空" }
        require(recall.senseId.isNotBlank()) { "回忆必须绑定义项" }
        require(recall.lexiconId > 0) { "非法词 id" }
        require(recall.at >= 0 && recall.durationMs >= 0) { "时间戳非法" }
        require(recall.source in RecallSource.ALL) { "非法回忆来源：${recall.source}" }
        val values = linkedMapOf<String, Any?>(
            "event_key" to recall.eventKey, "sense_id" to recall.senseId,
            "lexicon_id" to recall.lexiconId, "grade" to recall.grade,
            "at" to recall.at, "duration_ms" to recall.durationMs, "revoked" to 0, "source" to recall.source
        )
        val existing = db.query("SELECT * FROM sense_recall_events WHERE event_key=?", listOf(recall.eventKey)).singleOrNull()
        if (existing == null) db.insert("sense_recall_events", values)
        else check(existing["sense_id"] == recall.senseId &&
            (existing["lexicon_id"] as? Number)?.toLong() == recall.lexiconId &&
            (existing["grade"] as? Number)?.toInt() == recall.grade) { "同一回忆记录存在冲突，操作已取消" }
    }

    /** 撤销：标记 revoked=1，不删行（保留审计），与整词撤销互不影响。 */
    fun revoke(eventKey: String) {
        check(db.inTransaction)
        db.execute("UPDATE sense_recall_events SET revoked=1 WHERE event_key=? AND revoked=0", listOf(eventKey))
    }

    /** 删除一条手动回忆记录（仅 MANUAL 来源可删；AUTO 由撤销机制处理，不物理删）。返回删除行数。 */
    fun deleteManual(eventKey: String): Int {
        check(db.inTransaction)
        db.execute("DELETE FROM sense_recall_events WHERE event_key=? AND source=?",
            listOf(eventKey, RecallSource.MANUAL))
        return (db.query("SELECT changes() AS n").single()["n"] as Number).toInt()
    }

    fun recallsForSense(senseId: String, lexiconId: Long): List<SenseRecall> =
        db.query(
            "SELECT event_key,sense_id,lexicon_id,grade,at,duration_ms,source FROM sense_recall_events " +
                "WHERE sense_id=? AND lexicon_id=? AND revoked=0 ORDER BY at DESC",
            listOf(senseId, lexiconId)
        ).map { row ->
            SenseRecall(row["event_key"] as String, row["sense_id"] as String,
                (row["lexicon_id"] as Number).toLong(), (row["grade"] as Number).toInt(),
                (row["at"] as Number).toLong(), (row["duration_ms"] as Number).toLong(),
                row["source"] as String)
        }

    /** 某词各义项的有效回忆聚合：次数 + 最近时间，排除 revoked，按最近倒序。 */
    fun statsForWord(lexiconId: Long): List<SenseRecallStat> =        db.query(
            "SELECT sense_id,COUNT(*) AS n,MAX(at) AS last_at FROM sense_recall_events " +
                "WHERE lexicon_id=? AND revoked=0 GROUP BY sense_id ORDER BY last_at DESC",
            listOf(lexiconId)
        ).map { row ->
            SenseRecallStat(row["sense_id"] as String, (row["n"] as Number).toInt(), (row["last_at"] as Number).toLong())
        }

    /** 某词的手动回忆事件明细（带 event_key 供删除），按时间倒序。 */
    fun manualEventsForWord(lexiconId: Long): List<SenseRecall> =
        db.query(
            "SELECT event_key,sense_id,lexicon_id,grade,at,duration_ms,source FROM sense_recall_events " +
                "WHERE lexicon_id=? AND revoked=0 AND source=? ORDER BY at DESC",
            listOf(lexiconId, RecallSource.MANUAL)
        ).map { row ->
            SenseRecall(row["event_key"] as String, row["sense_id"] as String,
                (row["lexicon_id"] as Number).toLong(), (row["grade"] as Number).toInt(),
                (row["at"] as Number).toLong(), (row["duration_ms"] as Number).toLong(), RecallSource.MANUAL)
        }

    fun restore(rows: JSONArray, senseIds: Set<String>, wordIds: Map<Long, Long>) {
        check(db.inTransaction)
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val senseId = row.getString("sense_id")
            if (senseId !in senseIds) continue
            val lexicon = wordIds[row.getLong("lexicon_id")] ?: continue
            record(SenseRecall(row.getString("event_key"), senseId, lexicon, row.getInt("grade"),
                row.getLong("at"), row.getLong("duration_ms"),
                row.optString("source", RecallSource.AUTO)))
        }
    }
}
