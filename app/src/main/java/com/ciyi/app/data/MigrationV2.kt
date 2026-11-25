package com.ciyi.app.data

/**
 * v1 -> v2 的纯 SQL 迁移。
 *
 * v1: words(bank_id,...), progress(word_id), review_log(word_id)
 * v2: lexicon / bank_words / progress(lexicon_id) / review_log(lexicon_id)
 *
 * 迁移规则：
 *  - 同 headword（忽略大小写）只保留一条 lexicon，字段取“非空字段更多”的那条；
 *  - 每一条旧 words 记录都映射成一条 bank_words，保留原 ord；
 *  - 同词在多库各有一份 progress 时，取 reps 最大的一条，平局取 due_at 更晚的；
 *  - review_log 全部保留并重映射，按时间顺序写入；
 *  - 旧表改名为 *_v1_backup，不 drop，确认无误后再由后续版本清理。
 *
 * 所有语句保持 Android SQLite（API 26，SQLite 3.18）可执行，不使用窗口函数。
 */
object MigrationV2 {

    val CREATE_V2: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS banks(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            code TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            builtin INTEGER NOT NULL DEFAULT 0,
            version INTEGER NOT NULL DEFAULT 1,
            created_at INTEGER NOT NULL
        )""",
        """CREATE TABLE IF NOT EXISTS lexicon(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            headword TEXT NOT NULL COLLATE NOCASE,
            phonetic TEXT NOT NULL DEFAULT '',
            pos TEXT NOT NULL DEFAULT '',
            meaning TEXT NOT NULL DEFAULT '',
            example TEXT NOT NULL DEFAULT '',
            example_zh TEXT NOT NULL DEFAULT '',
            mnemonic TEXT NOT NULL DEFAULT '',
            tier INTEGER NOT NULL DEFAULT 1
        )""",
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_lexicon_head ON lexicon(headword COLLATE NOCASE)",
        """CREATE TABLE IF NOT EXISTS bank_words(
            bank_id INTEGER NOT NULL,
            lexicon_id INTEGER NOT NULL,
            ord INTEGER NOT NULL,
            PRIMARY KEY(bank_id, lexicon_id)
        )""",
        "CREATE INDEX IF NOT EXISTS idx_bank_words_bank_ord ON bank_words(bank_id, ord)",
        """CREATE TABLE IF NOT EXISTS progress(
            lexicon_id INTEGER PRIMARY KEY,
            state INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            interval_days INTEGER NOT NULL DEFAULT 0,
            reps INTEGER NOT NULL DEFAULT 0,
            lapses INTEGER NOT NULL DEFAULT 0,
            due_at INTEGER NOT NULL DEFAULT 0,
            last_review_at INTEGER NOT NULL DEFAULT 0,
            last_grade INTEGER NOT NULL DEFAULT -1
        )""",
        "CREATE INDEX IF NOT EXISTS idx_progress_due ON progress(due_at)",
        """CREATE TABLE IF NOT EXISTS review_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            prev_state INTEGER NOT NULL DEFAULT 0,
            prev_interval INTEGER NOT NULL DEFAULT 0,
            new_interval INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            at INTEGER NOT NULL
        )""",
        "CREATE INDEX IF NOT EXISTS idx_log_ts ON review_log(at)",
        "CREATE INDEX IF NOT EXISTS idx_log_lex ON review_log(lexicon_id)",
        "CREATE INDEX IF NOT EXISTS idx_log_bank_at_v2 ON review_log(bank_id, at)"
    )

    /** 供 JVM fixture 测试与 onUpgrade 共用；顺序不可调整。 */
    val FROM_V1: List<String> = listOf(
        """CREATE TABLE IF NOT EXISTS lexicon(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            headword TEXT NOT NULL COLLATE NOCASE,
            phonetic TEXT NOT NULL DEFAULT '',
            pos TEXT NOT NULL DEFAULT '',
            meaning TEXT NOT NULL DEFAULT '',
            example TEXT NOT NULL DEFAULT '',
            example_zh TEXT NOT NULL DEFAULT '',
            mnemonic TEXT NOT NULL DEFAULT '',
            tier INTEGER NOT NULL DEFAULT 1
        )""",
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_lexicon_head ON lexicon(headword COLLATE NOCASE)",
        """CREATE TABLE IF NOT EXISTS bank_words(
            bank_id INTEGER NOT NULL,
            lexicon_id INTEGER NOT NULL,
            ord INTEGER NOT NULL,
            PRIMARY KEY(bank_id, lexicon_id)
        )""",
        """CREATE TEMP TABLE _wscore AS
           SELECT id, lower(headword) AS lh, bank_id, ord, headword, phonetic, pos,
                  meaning, example, example_zh, mnemonic,
                  (CASE WHEN trim(phonetic) <> '' THEN 1 ELSE 0 END
                 + CASE WHEN trim(pos) <> '' THEN 1 ELSE 0 END
                 + CASE WHEN trim(meaning) <> '' THEN 1 ELSE 0 END
                 + CASE WHEN trim(example) <> '' THEN 1 ELSE 0 END
                 + CASE WHEN trim(example_zh) <> '' THEN 1 ELSE 0 END
                 + CASE WHEN trim(mnemonic) <> '' THEN 1 ELSE 0 END) AS score
           FROM words""",
        "CREATE TEMP TABLE _best AS SELECT lh, MAX(score) AS best FROM _wscore GROUP BY lh",
        """CREATE TEMP TABLE _chosen AS
           SELECT w.lh AS lh, MIN(w.id) AS id
           FROM _wscore w JOIN _best b ON w.lh = b.lh AND w.score = b.best
           GROUP BY w.lh""",
        """INSERT INTO lexicon(id, headword, phonetic, pos, meaning, example, example_zh, mnemonic, tier)
           SELECT w.id, w.headword, w.phonetic, w.pos, w.meaning, w.example, w.example_zh, w.mnemonic,
                  CASE WHEN trim(w.phonetic) <> '' AND trim(w.meaning) <> ''
                            AND trim(w.example) <> '' AND trim(w.example_zh) <> ''
                       THEN 1 ELSE 2 END
           FROM _wscore w JOIN _chosen c ON c.id = w.id""",
        """INSERT OR IGNORE INTO bank_words(bank_id, lexicon_id, ord)
           SELECT w.bank_id, c.id, w.ord
           FROM _wscore w JOIN _chosen c ON c.lh = w.lh""",
        """CREATE TABLE progress_v2(
            lexicon_id INTEGER PRIMARY KEY,
            state INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            interval_days INTEGER NOT NULL DEFAULT 0,
            reps INTEGER NOT NULL DEFAULT 0,
            lapses INTEGER NOT NULL DEFAULT 0,
            due_at INTEGER NOT NULL DEFAULT 0,
            last_review_at INTEGER NOT NULL DEFAULT 0,
            last_grade INTEGER NOT NULL DEFAULT -1
        )""",
        """CREATE TEMP TABLE _pmap AS
           SELECT p.word_id, p.state, p.ease, p.interval_days, p.reps, p.lapses,
                  p.due_at, p.last_review_at, p.last_grade, c.id AS lex_id
           FROM progress p
           JOIN words w ON w.id = p.word_id
           JOIN _chosen c ON c.lh = lower(w.headword)""",
        "CREATE TEMP TABLE _pbest AS SELECT lex_id, MAX(reps) AS mr FROM _pmap GROUP BY lex_id",
        """CREATE TEMP TABLE _pchosen AS
           SELECT m.lex_id, MIN(m.word_id) AS wid
           FROM _pmap m JOIN _pbest b ON m.lex_id = b.lex_id AND m.reps = b.mr
           WHERE m.due_at = (
               SELECT MAX(m2.due_at) FROM _pmap m2
               WHERE m2.lex_id = m.lex_id AND m2.reps = b.mr
           )
           GROUP BY m.lex_id""",
        """INSERT INTO progress_v2(lexicon_id, state, ease, interval_days, reps, lapses,
                                  due_at, last_review_at, last_grade)
           SELECT m.lex_id, m.state, m.ease, m.interval_days, m.reps, m.lapses,
                  m.due_at, m.last_review_at, m.last_grade
           FROM _pmap m JOIN _pchosen c ON c.lex_id = m.lex_id AND c.wid = m.word_id""",
        """CREATE TABLE review_log_v2(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            lexicon_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            prev_state INTEGER NOT NULL DEFAULT 0,
            prev_interval INTEGER NOT NULL DEFAULT 0,
            new_interval INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            at INTEGER NOT NULL
        )""",
        """CREATE TEMP TABLE _lmap AS
           SELECT c.id AS lex_id, r.bank_id, r.grade, r.prev_state, r.prev_interval,
                  r.new_interval, r.ease, r.at, r.word_id
           FROM review_log r
           JOIN words w ON w.id = r.word_id
           JOIN _chosen c ON c.lh = lower(w.headword)""",
        """INSERT INTO review_log_v2(lexicon_id, bank_id, grade, prev_state, prev_interval,
                                     new_interval, ease, at)
           SELECT lex_id, bank_id, grade, prev_state, prev_interval, new_interval, ease, at
           FROM _lmap ORDER BY at ASC, word_id ASC""",
        "DROP TABLE IF EXISTS _wscore",
        "DROP TABLE IF EXISTS _best",
        "DROP TABLE IF EXISTS _chosen",
        "DROP TABLE IF EXISTS _pmap",
        "DROP TABLE IF EXISTS _pbest",
        "DROP TABLE IF EXISTS _pchosen",
        "DROP TABLE IF EXISTS _lmap",
        "ALTER TABLE words RENAME TO words_v1_backup",
        "ALTER TABLE progress RENAME TO progress_v1_backup",
        "ALTER TABLE review_log RENAME TO review_log_v1_backup",
        "ALTER TABLE progress_v2 RENAME TO progress",
        "ALTER TABLE review_log_v2 RENAME TO review_log",
        "ALTER TABLE banks ADD COLUMN version INTEGER NOT NULL DEFAULT 1",
        "CREATE INDEX idx_bank_words_bank_ord ON bank_words(bank_id, ord)",
        "CREATE INDEX idx_progress_due ON progress(due_at)",
        "CREATE INDEX idx_log_ts ON review_log(at)",
        "CREATE INDEX idx_log_lex ON review_log(lexicon_id)",
        "CREATE INDEX idx_log_bank_at_v2 ON review_log(bank_id, at)"
    )
}
