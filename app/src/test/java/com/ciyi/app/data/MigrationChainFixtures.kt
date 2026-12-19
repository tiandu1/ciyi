package com.ciyi.app.data

import java.sql.Connection

/**
 * JVM 迁移链夹具（T-01 / T-02）。
 *
 * 生产侧 DbHelper（WordRepository.kt）依赖 Android SQLiteOpenHelper/Context，本轮不抽 seam：
 * 夹具直接引用与 DbHelper.onCreate/onUpgrade 相同的 MigrationV*.CREATE_V* / MigrationV2.FROM_V1
 * 常量并按其 oldVersion < N 语义分派；DbHelper 的实际分派由 MigrationChainEquivalenceTest 的
 * 源码级 wiring 用例守护，二者失配即红。user_version 由 Android 框架在 onCreate/onUpgrade 结束后
 * 写入，这里每步迁移后显式推进以模拟之；AutoBackup.beforeMigration 依赖 Context，JVM 夹具不执行。
 */
internal object MigrationChainFixtures {

    const val LATEST_VERSION = 15

    val CREATE_BY_VERSION: Map<Int, List<String>> = mapOf(
        2 to MigrationV2.CREATE_V2,
        3 to MigrationV3.CREATE_V3,
        4 to MigrationV4.CREATE_V4,
        5 to MigrationV5.CREATE_V5,
        6 to MigrationV6.CREATE_V6,
        7 to MigrationV7.CREATE_V7,
        8 to MigrationV8.CREATE_V8,
        9 to MigrationV9.CREATE_V9,
        10 to MigrationV10.CREATE_V10,
        11 to MigrationV11.CREATE_V11,
        12 to MigrationV12.CREATE_V12,
        13 to MigrationV13.CREATE_V13,
        14 to MigrationV14.CREATE_V14,
        15 to MigrationV15.CREATE_V15,
    )

    /** 全新装 v15 契约表集合（不含 sqlite_ 内部表与 v1 路径的 *_v1_backup 旧表）。 */
    val V15_TABLES: Set<String> = setOf(
        "achievement_unlocks", "bank_words", "banks", "bookmarks", "card_folders",
        "folder_items", "learning_events", "learning_meta", "lexicon", "personal_word_content",
        "progress", "review_log", "sense_examples", "sense_recall_events", "sense_tags",
        "spell_log", "streak_makeups", "study_resume", "undo_stack", "word_senses", "word_tags",
    )

    /** FROM_V1 改名保留的旧表（append-only：不 drop）。 */
    val V1_LEGACY_BACKUP_TABLES: Set<String> = setOf(
        "words_v1_backup", "progress_v1_backup", "review_log_v1_backup",
    )

    fun exec(conn: Connection, statements: List<String>) {
        conn.createStatement().use { st -> statements.forEach { st.execute(it) } }
    }

    fun exec(conn: Connection, sql: String) {
        conn.createStatement().use { it.execute(sql) }
    }

    /** 等价于 DbHelper.onCreate + 框架写版本。 */
    fun freshInstall(conn: Connection) {
        exec(conn, (2..LATEST_VERSION).flatMap { CREATE_BY_VERSION.getValue(it) })
        setUserVersion(conn, LATEST_VERSION)
    }

    /** 按全新装等价顺序只建到 version 并写 user_version，用于构造起点库。 */
    fun installUpTo(conn: Connection, version: Int) {
        require(version in 2..LATEST_VERSION) { "version=$version" }
        exec(conn, (2..version).flatMap { CREATE_BY_VERSION.getValue(it) })
        setUserVersion(conn, version)
    }

    /** 按 DbHelper.onUpgrade 的 oldVersion < N 语义逐级升级；v1 起点先走 FROM_V1。 */
    fun upgrade(conn: Connection, fromVersion: Int, toVersion: Int = LATEST_VERSION) {
        require(fromVersion in 1 until toVersion && toVersion <= LATEST_VERSION) {
            "fromVersion=$fromVersion toVersion=$toVersion"
        }
        if (fromVersion < 2) {
            exec(conn, MigrationV2.FROM_V1)
            setUserVersion(conn, 2)
        }
        for (v in maxOf(3, fromVersion + 1)..toVersion) {
            exec(conn, CREATE_BY_VERSION.getValue(v))
            setUserVersion(conn, v)
        }
    }

    fun setUserVersion(conn: Connection, version: Int) {
        exec(conn, "PRAGMA user_version = $version")
    }

    fun userVersion(conn: Connection): Int =
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA user_version").use { rs -> rs.next(); rs.getInt(1) }
        }

    /**
     * schema 归一键：表名 -> 归一化形状（列按名排序 + 列顺序 + CHECK 表达式 + 外键 + 索引 + AUTOINCREMENT）。
     * 只读 PRAGMA 与 sqlite_master，不比较原始 SQL 文本（ALTER/RENAME 会改写文本但不改结构）。
     */
    fun schemaFingerprint(conn: Connection, excludeTables: Set<String> = emptySet()): Map<String, String> {
        val tables = mutableListOf<Pair<String, String>>()
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT name, sql FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name"
            ).use { rs ->
                while (rs.next()) tables += (rs.getString(1) ?: "") to (rs.getString(2) ?: "")
            }
        }
        return tables.filter { it.first !in excludeTables }
            .associate { (name, sql) -> name to tableFingerprint(conn, name, sql) }
    }

    /** 各表按 cid 顺序的列名，用于额外断言列序（同表列集但列序漂移也能发现）。 */
    fun orderedColumns(conn: Connection, excludeTables: Set<String> = emptySet()): Map<String, List<String>> =
        schemaFingerprint(conn, excludeTables).keys.associateWith { table ->
            val cols = mutableListOf<String>()
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA table_info(${quote(table)})").use { rs ->
                    while (rs.next()) cols += rs.getString(2)
                }
            }
            cols
        }

    private fun tableFingerprint(conn: Connection, table: String, sql: String): String {
        val byName = mutableListOf<String>()
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info(${quote(table)})").use { rs ->
                while (rs.next()) {
                    // 位置列：cid=1, name=2, type=3, notnull=4, dflt_value=5, pk=6
                    val name = rs.getString(2)
                    val type = (rs.getString(3) ?: "").trim().uppercase()
                    val notNull = rs.getInt(4)
                    val dflt = rs.getString(5)?.trim() ?: "<none>"
                    val pk = rs.getInt(6)
                    byName += "$name $type notnull=$notNull dflt=$dflt pk=$pk"
                }
            }
        }
        val checks = extractChecks(sql)
        val fks = mutableListOf<String>()
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA foreign_key_list(${quote(table)})").use { rs ->
                while (rs.next()) {
                    // 位置列：id=1, seq=2, table=3, from=4, to=5, on_update=6, on_delete=7, match=8
                    fks += "${rs.getString(3)}(${rs.getString(4)}->${rs.getString(5)}) " +
                        "update=${rs.getString(6)} delete=${rs.getString(7)} match=${rs.getString(8)}"
                }
            }
        }
        val indexRows = mutableListOf<List<Any>>()
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA index_list(${quote(table)})").use { rs ->
                while (rs.next()) {
                    // 位置列：seq=1, name=2, unique=3, origin=4, partial=5
                    indexRows += listOf(rs.getString(2), rs.getInt(3), rs.getString(4), rs.getInt(5))
                }
            }
        }
        val indexes = indexRows.map { row ->
            val idxName = row[0] as String
            val idxCols = mutableListOf<String>()
            conn.createStatement().use { st ->
                st.executeQuery("PRAGMA index_xinfo(${quote(idxName)})").use { rs ->
                    while (rs.next()) {
                        // 位置列：seqno=1, cid=2, name=3, desc=4, coll=5, key=6
                        if (rs.getInt(6) == 1) {
                            idxCols += "${rs.getInt(1)}:${rs.getString(3)}:desc=${rs.getInt(4)}:coll=${rs.getString(5)}"
                        }
                    }
                }
            }
            "$idxName unique=${row[1]} origin=${row[2]} partial=${row[3]} cols=[${idxCols.joinToString(",")}]"
        }
        return buildString {
            appendLine("columnsByName=[${byName.sorted().joinToString("; ")}]")
            appendLine("checks=[${checks.joinToString("; ")}]")
            appendLine("foreignKeys=[${fks.sorted().joinToString("; ")}]")
            appendLine("indexes=[${indexes.sorted().joinToString("; ")}]")
            appendLine("autoincrement=${sql.contains("AUTOINCREMENT", ignoreCase = true)}")
        }
    }

    /** 提取 CREATE TABLE 文本里的全部 CHECK(...)（列级 + 表级），跳过字符串字面量，空白归一。 */
    fun extractChecks(sql: String): List<String> {
        val open = sql.indexOf('(')
        val close = sql.lastIndexOf(')')
        if (open < 0 || close <= open) return emptyList()
        val body = sql.substring(open + 1, close)
        val out = mutableListOf<String>()
        var i = 0
        while (i < body.length) {
            if (body[i] == '\'') {
                i++
                while (i < body.length) {
                    if (body[i] == '\'') {
                        if (i + 1 < body.length && body[i + 1] == '\'') i += 2 else { i++; break }
                    } else {
                        i++
                    }
                }
                continue
            }
            val prev = if (i == 0) ' ' else body[i - 1]
            val boundaryOk = !(prev.isLetterOrDigit() || prev == '_')
            if (boundaryOk && body.regionMatches(i, "CHECK", 0, 5, ignoreCase = true)) {
                var j = i + 5
                while (j < body.length && body[j].isWhitespace()) j++
                if (j < body.length && body[j] == '(') {
                    var depth = 0
                    var end = -1
                    var k = j
                    while (k < body.length) {
                        if (body[k] == '(') depth++
                        if (body[k] == ')') {
                            depth--
                            if (depth == 0) { end = k; break }
                        }
                        k++
                    }
                    if (end > 0) {
                        out += body.substring(i, end + 1).replace(Regex("\\s+"), " ").trim()
                        i = end + 1
                        continue
                    }
                }
            }
            i++
        }
        return out
    }

    fun count(conn: Connection, table: String): Int =
        queryInt(conn, "SELECT COUNT(*) FROM ${quote(table)}")

    fun queryInt(conn: Connection, sql: String): Int =
        conn.createStatement().use { st -> st.executeQuery(sql).use { rs -> rs.next(); rs.getInt(1) } }

    fun queryLong(conn: Connection, sql: String): Long =
        conn.createStatement().use { st -> st.executeQuery(sql).use { rs -> rs.next(); rs.getLong(1) } }

    fun queryDouble(conn: Connection, sql: String): Double =
        conn.createStatement().use { st -> st.executeQuery(sql).use { rs -> rs.next(); rs.getDouble(1) } }

    fun queryString(conn: Connection, sql: String): String? =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs -> if (rs.next()) rs.getString(1) else null }
        }

    fun queryScalar(conn: Connection, sql: String): Any? =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs -> if (rs.next()) rs.getObject(1) else null }
        }

    fun queryStrings(conn: Connection, sql: String): List<String> =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs ->
                buildList { while (rs.next()) add(rs.getString(1) ?: "") }
            }
        }

    private fun quote(id: String) = "\"" + id.replace("\"", "\"\"") + "\""

    /** 与 MigrationV2Test 同构的 v1 夹具 DDL（v1 无版本管理，user_version 由测试置 1）。 */
    val V1_SCHEMA: List<String> = listOf(
        """CREATE TABLE banks(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            code TEXT NOT NULL UNIQUE,
            name TEXT NOT NULL,
            builtin INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL
        )""",
        """CREATE TABLE words(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            bank_id INTEGER NOT NULL,
            headword TEXT NOT NULL,
            phonetic TEXT NOT NULL DEFAULT '',
            pos TEXT NOT NULL DEFAULT '',
            meaning TEXT NOT NULL DEFAULT '',
            example TEXT NOT NULL DEFAULT '',
            example_zh TEXT NOT NULL DEFAULT '',
            mnemonic TEXT NOT NULL DEFAULT '',
            ord INTEGER NOT NULL DEFAULT 0
        )""",
        "CREATE UNIQUE INDEX idx_words_bank_head ON words(bank_id,headword)",
        "CREATE INDEX idx_words_bank_ord ON words(bank_id,ord)",
        """CREATE TABLE progress(
            word_id INTEGER PRIMARY KEY,
            bank_id INTEGER NOT NULL,
            state INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            interval_days INTEGER NOT NULL DEFAULT 0,
            reps INTEGER NOT NULL DEFAULT 0,
            lapses INTEGER NOT NULL DEFAULT 0,
            due_at INTEGER NOT NULL DEFAULT 0,
            last_review_at INTEGER NOT NULL DEFAULT 0,
            last_grade INTEGER NOT NULL DEFAULT -1
        )""",
        "CREATE INDEX idx_progress_bank_due ON progress(bank_id,due_at)",
        """CREATE TABLE review_log(
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            word_id INTEGER NOT NULL,
            bank_id INTEGER NOT NULL,
            grade INTEGER NOT NULL,
            prev_state INTEGER NOT NULL DEFAULT 0,
            prev_interval INTEGER NOT NULL DEFAULT 0,
            new_interval INTEGER NOT NULL DEFAULT 0,
            ease REAL NOT NULL DEFAULT 2.5,
            at INTEGER NOT NULL
        )""",
        "CREATE INDEX idx_log_bank_at ON review_log(bank_id,at)"
    )
}
