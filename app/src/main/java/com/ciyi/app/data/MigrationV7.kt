package com.ciyi.app.data

object MigrationV7 {
    val CREATE_V7 = listOf(
        """CREATE TABLE IF NOT EXISTS undo_stack(
            seq INTEGER PRIMARY KEY AUTOINCREMENT,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            log_id INTEGER NOT NULL,
            at INTEGER NOT NULL,
            headword TEXT NOT NULL,
            event_key TEXT,
            before_json TEXT NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS idx_undo_event ON undo_stack(event_key)"
    )
}
