package com.ciyi.app.data

/**
 * v13 -> v14：回忆事件来源区分。
 *
 * 评分自动产生的回忆与用户手动标记的回忆需可区分来源。SQLite ALTER ADD COLUMN 不能加 CHECK，
 * source 取值（'AUTO' / 'MANUAL'）在写入层强制；旧行默认 'AUTO'，回填语义不变。
 */
object MigrationV14 {
    val CREATE_V14: List<String> = listOf(
        """ALTER TABLE sense_recall_events ADD COLUMN source TEXT NOT NULL DEFAULT 'AUTO'"""
    )
}
