package com.ciyi.app.data

/**
 * v12 -> v13：语境独立回忆事件。
 *
 * 记录「对某个具体义项的回忆」，与整词评分/排期解耦：不进 learning_events 的排期重放，
 * 不改 progress。仿 spell_log 用 event_key UNIQUE 幂等键；revoked 标记撤销（不删行，保留审计）。
 * sense_id 引用 word_senses.id，lexicon_id 冗余以便按词聚合与备份重映射。
 */
object MigrationV13 {
    val CREATE_V13: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS sense_recall_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_key TEXT NOT NULL UNIQUE,
            sense_id TEXT NOT NULL,
            lexicon_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            at INTEGER NOT NULL,
            duration_ms INTEGER NOT NULL DEFAULT 0 CHECK(duration_ms>=0),
            revoked INTEGER NOT NULL DEFAULT 0 CHECK(revoked IN (0,1))
        )""",
        "CREATE INDEX IF NOT EXISTS idx_sense_recall_sense ON sense_recall_events(sense_id,at)",
        "CREATE INDEX IF NOT EXISTS idx_sense_recall_word ON sense_recall_events(lexicon_id,at)"
    )
}
