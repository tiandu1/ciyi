package com.ciyi.app.data

/**
 * v3 -> v4：progress 增加 FSRS 状态列与 SM-2 镜像列，不改动已有数据。
 * state/interval_days/due_at 始终保存「当前算法」的值；sm2_* 与 fsrs_* 各自保留历史，
 * 切换算法时由 Repository 以目标算法的状态重算活动列，首次切换时从另一算法播种。
 */
object MigrationV4 {

    val CREATE_V4: List<String> = listOf(
        "ALTER TABLE progress ADD COLUMN fsrs_state INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN fsrs_stability REAL NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN fsrs_difficulty REAL NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN fsrs_interval_days INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN fsrs_last_review_at INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN sm2_state INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE progress ADD COLUMN sm2_interval_days INTEGER NOT NULL DEFAULT 0"
    )
}