package com.ciyi.app.data

/** Personal revisions are separate from the original lexicon and learning progress. */
object MigrationV10 {
    val CREATE_V10: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS personal_word_content(
            lexicon_id INTEGER PRIMARY KEY REFERENCES lexicon(id) ON DELETE CASCADE,
            meaning TEXT,
            example TEXT,
            example_zh TEXT,
            mnemonic TEXT,
            note TEXT NOT NULL DEFAULT '',
            updated_at INTEGER NOT NULL
        )"""
    )
}
