package com.ciyi.app.data

/**
 * v11 -> v12：语境数据底座。
 * 新建 word_senses / sense_examples / sense_tags；把旧 lexicon 的单义项／单例句回填为
 * 稳定身份（由 lexicon_id 派生的确定性 UUID，version 段 4000／4001 区分义项与例句）。
 * 回填用 INSERT OR IGNORE + 派生 ID，重复执行不产生副本；旧表保留不改排期。
 * source 旧数据保持空字符串，不伪造历史来源。
 */
object MigrationV12 {
    val CREATE_V12: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS word_senses(
            id TEXT PRIMARY KEY NOT NULL CHECK(length(id)=36),
            lexicon_id INTEGER NOT NULL,
            position INTEGER NOT NULL DEFAULT 0 CHECK(position>=0),
            pos TEXT NOT NULL DEFAULT '',
            definition TEXT NOT NULL DEFAULT '',
            source TEXT NOT NULL DEFAULT '',
            created_at INTEGER NOT NULL DEFAULT 0,
            UNIQUE(lexicon_id, position)
        )""",
        "CREATE INDEX IF NOT EXISTS idx_senses_lexicon ON word_senses(lexicon_id)",
        """CREATE TABLE IF NOT EXISTS sense_examples(
            id TEXT PRIMARY KEY NOT NULL CHECK(length(id)=36),
            sense_id TEXT NOT NULL,
            position INTEGER NOT NULL DEFAULT 0 CHECK(position>=0),
            text TEXT NOT NULL DEFAULT '',
            translation TEXT NOT NULL DEFAULT '',
            source TEXT NOT NULL DEFAULT '',
            UNIQUE(sense_id, position)
        )""",
        "CREATE INDEX IF NOT EXISTS idx_examples_sense ON sense_examples(sense_id)",
        """CREATE TABLE IF NOT EXISTS sense_tags(
            sense_id TEXT NOT NULL,
            tag TEXT NOT NULL CHECK(length(trim(tag))>0),
            PRIMARY KEY(sense_id, tag)
        )""",
        // 回填义项：每个有 meaning 的词生成 position=0 的稳定义项。
        """INSERT OR IGNORE INTO word_senses(id,lexicon_id,position,pos,definition,source,created_at)
           SELECT printf('%08x-0000-4000-8000-%012x', id, id), id, 0, pos, meaning, '', 0
           FROM lexicon WHERE TRIM(meaning) != ''""",
        // 回填例句：每个有 example 的义项生成 position=0 的稳定例句。
        """INSERT OR IGNORE INTO sense_examples(id,sense_id,position,text,translation,source)
           SELECT printf('%08x-0000-4001-8000-%012x', l.id, l.id), s.id, 0, l.example, l.example_zh, ''
           FROM lexicon l JOIN word_senses s ON s.lexicon_id = l.id
           WHERE TRIM(l.example) != '' AND s.position = 0"""
    )
}
