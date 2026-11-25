package com.ciyi.app.data

object MigrationV6 {
    val CREATE_V6 = listOf(
        """CREATE TABLE IF NOT EXISTS learning_events(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            event_key TEXT NOT NULL UNIQUE,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            kind TEXT NOT NULL,
            grade INTEGER NOT NULL,
            at INTEGER NOT NULL,
            use_fsrs INTEGER NOT NULL,
            log_id INTEGER,
            before_json TEXT NOT NULL,
            after_json TEXT NOT NULL,
            audit TEXT NOT NULL DEFAULT '[]',
            revoked INTEGER NOT NULL DEFAULT 0
        )""",
        "CREATE INDEX IF NOT EXISTS idx_learning_word ON learning_events(lexicon_id,id)",
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_learning_log ON learning_events(log_id)",
        "CREATE TABLE IF NOT EXISTS learning_meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)",
        """CREATE TABLE IF NOT EXISTS spell_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            attempt_key TEXT NOT NULL UNIQUE,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            correct INTEGER NOT NULL CHECK(correct IN (0,1)),
            revealed INTEGER NOT NULL CHECK(revealed IN (0,1)),
            elapsed_ms INTEGER NOT NULL CHECK(elapsed_ms>=0),
            at INTEGER NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS idx_spell_word ON spell_log(lexicon_id,at)",
        """CREATE TABLE IF NOT EXISTS study_resume(
            scope TEXT PRIMARY KEY,
            state TEXT NOT NULL
        )"""
    )
}
