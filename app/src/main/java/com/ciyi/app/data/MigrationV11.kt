package com.ciyi.app.data

object MigrationV11 {
    val CREATE_V11: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS achievement_unlocks(
            badge_id TEXT PRIMARY KEY NOT NULL CHECK(length(trim(badge_id))>0),
            unlocked_at INTEGER NOT NULL CHECK(unlocked_at>=0),
            source TEXT NOT NULL CHECK(source IN ('LEARNING_HISTORY','PERSONAL_CHALLENGE'))
        )"""
    )
}
