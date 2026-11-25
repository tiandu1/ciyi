package com.ciyi.app.data

/**
 * v2 -> v3：只新增收藏表，不改动已有表与数据。
 *
 * bookmarks(lexicon_id) 以词条为单位，收藏与词库无关；列表页再按当前词库过滤。
 */
object MigrationV3 {

    val CREATE_V3: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS bookmarks(
            lexicon_id INTEGER PRIMARY KEY,
            created_at INTEGER NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS idx_bookmarks_created ON bookmarks(created_at)"
    )
}
