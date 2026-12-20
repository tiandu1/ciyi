package com.ciyi.app.data

/**
 * T9：接收 [JournalDatabase] 的共享 SQL 辅助，供仓储编排 seam（[MarkStudyStore] / [RestoreRunner]）
 * 在 JVM 上用 sqlite-jdbc 夹具跑真实事务。与 WordRepository 内原 SQLiteDatabase 版本同 SQL、同口径。
 */
internal fun journalOf(db: JournalDatabase): LearningJournal = LearningJournal(
    db,
    snapshot = { snapshotOfProgress(db, it) },
    write = { id, state -> writeProgressSnapshot(db, id, state) }
)

internal fun snapshotOfProgress(db: JournalDatabase, lexiconId: Long): ProgressSnapshot? {
    val row = db.query(
        """SELECT state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade,
                  fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,
                  sm2_state,sm2_interval_days
           FROM progress WHERE lexicon_id=?""",
        listOf(lexiconId)
    ).firstOrNull() ?: return null
    fun int(name: String) = (row.getValue(name) as Number).toInt()
    fun long(name: String) = (row.getValue(name) as Number).toLong()
    fun dbl(name: String) = (row.getValue(name) as Number).toDouble()
    return ProgressSnapshot(
        int("state"), dbl("ease"), int("interval_days"), int("reps"), int("lapses"),
        long("due_at"), long("last_review_at"), int("last_grade"),
        int("fsrs_state"), dbl("fsrs_stability"), dbl("fsrs_difficulty"), int("fsrs_interval_days"),
        long("fsrs_last_review_at"), int("sm2_state"), int("sm2_interval_days")
    )
}

internal fun writeProgressSnapshot(db: JournalDatabase, lexiconId: Long, state: ProgressSnapshot?) {
    if (state == null) {
        db.execute("DELETE FROM progress WHERE lexicon_id=?", listOf(lexiconId))
        return
    }
    db.execute(
        """INSERT OR REPLACE INTO progress(
                lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade,
                fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,
                sm2_state,sm2_interval_days)
           VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""",
        listOf(
            lexiconId, state.state, state.ease, state.intervalDays, state.reps, state.lapses,
            state.dueAt, state.lastReviewAt, state.lastGrade, state.fsrsState, state.fsrsStability,
            state.fsrsDifficulty, state.fsrsIntervalDays, state.fsrsLastReviewAt, state.sm2State,
            state.sm2IntervalDays
        )
    )
}

/** 仅清除旧续读/上次位置偏好键（恢复成功后清会话，不动 current_bank / algo_mode 等）。 */
internal fun restoredSessionKeysToClear(keys: Collection<String>): List<String> =
    keys.filter { it.startsWith("resume_") || it.startsWith("last_ord_") }
