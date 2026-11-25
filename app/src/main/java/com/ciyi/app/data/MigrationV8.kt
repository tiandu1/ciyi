package com.ciyi.app.data

object MigrationV8 {
    val CREATE_V8 = listOf(
        """CREATE TABLE IF NOT EXISTS streak_makeups(
            day INTEGER PRIMARY KEY,
            created_at INTEGER NOT NULL
        )"""
    )
}
