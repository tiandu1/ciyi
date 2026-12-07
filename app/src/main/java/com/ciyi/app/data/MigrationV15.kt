package com.ciyi.app.data

/**
 * v14 -> v15：词级标签。
 *
 * 1.28.1 标签与卡片夹增强：在卡片夹（folder）之外提供多对多的自由标签，供智能集合与筛选使用。
 * sense_tags 是义项级标签（语境），word_tags 是整词级标签（组织），二者并存、互不影响。
 * 标签按 (lexicon_id, tag) 主键去重；tag 非空、去首尾空格由写入层保证。
 */
object MigrationV15 {
    val CREATE_V15: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS word_tags(
            lexicon_id INTEGER NOT NULL,
            tag TEXT NOT NULL CHECK(length(trim(tag))>0),
            PRIMARY KEY(lexicon_id, tag)
        )""",
        "CREATE INDEX IF NOT EXISTS idx_word_tags_tag ON word_tags(tag)"
    )
}
