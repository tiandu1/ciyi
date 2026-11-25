package com.ciyi.app.data

/**
 * v4 -> v5：「收藏」升级为多卡片夹。
 * 新建 card_folders / folder_items；创建默认夹「卡片夹」并把旧 bookmarks 全部搬进去。
 * 旧 bookmarks 表保留不删，之后不再写入。
 */
object MigrationV5 {

    const val DEFAULT_FOLDER_NAME = "卡片夹"

    val CREATE_V5: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS card_folders(
             id INTEGER PRIMARY KEY AUTOINCREMENT,
             name TEXT NOT NULL,
             is_default INTEGER NOT NULL DEFAULT 0,
             created_at INTEGER NOT NULL,
             sort INTEGER NOT NULL DEFAULT 0
           )""",
        """CREATE TABLE IF NOT EXISTS folder_items(
             folder_id INTEGER NOT NULL,
             lexicon_id INTEGER NOT NULL,
             created_at INTEGER NOT NULL,
             PRIMARY KEY(folder_id, lexicon_id)
           )""",
        "CREATE INDEX IF NOT EXISTS idx_folder_items_lex ON folder_items(lexicon_id)",
        """INSERT INTO card_folders(name,is_default,created_at,sort)
           SELECT '$DEFAULT_FOLDER_NAME',1,CAST(strftime('%s','now') AS INTEGER)*1000,0
           WHERE NOT EXISTS (SELECT 1 FROM card_folders)""",
        """INSERT OR IGNORE INTO folder_items(folder_id,lexicon_id,created_at)
           SELECT (SELECT id FROM card_folders WHERE is_default=1 ORDER BY id LIMIT 1),
                  lexicon_id, created_at
           FROM bookmarks"""
    )
}
