package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/**
 * T-01 整链升级等价：全新装等价 DDL（CREATE_V2..V15 按序）与 v1→v15 / v2→v15 逐级升级，
 * 用 PRAGMA table_info / index_list / index_xinfo / foreign_key_list + sqlite_master 归一后逐项比对。
 * 另含归一化函数的负对照（防恒绿）与 DbHelper 分派接线的源码级守卫（DbHelper 依赖 Android，本轮不抽 seam）。
 */
class MigrationChainEquivalenceTest {

    private val connections = mutableListOf<Connection>()

    @Before fun setUp() { connections.clear() }

    @After fun tearDown() { connections.forEach { it.close() } }

    private fun newDb(): Connection =
        DriverManager.getConnection("jdbc:sqlite::memory:").also { connections += it }

    private fun assertSchemaEquals(expected: Map<String, String>, actual: Map<String, String>, label: String) {
        assertEquals("$label: table set", expected.keys, actual.keys)
        expected.keys.forEach { t ->
            assertEquals("$label: table $t", expected.getValue(t), actual.getValue(t))
        }
    }

    @Test fun freshInstallPinsV15TableSetVersionAndIntegrity() {
        val fresh = newDb()
        MigrationChainFixtures.freshInstall(fresh)
        assertEquals(15, MigrationChainFixtures.userVersion(fresh))
        assertEquals(MigrationChainFixtures.V15_TABLES, MigrationChainFixtures.schemaFingerprint(fresh).keys)
        assertEquals(21, MigrationChainFixtures.V15_TABLES.size)
        assertEquals(listOf("ok"), MigrationChainFixtures.queryStrings(fresh, "PRAGMA integrity_check"))
        assertEquals(emptyList<String>(), MigrationChainFixtures.queryStrings(fresh, "PRAGMA foreign_key_check"))
    }

    @Test fun v2ToV15UpgradeMatchesFreshInstallSchema() {
        val fresh = newDb()
        MigrationChainFixtures.freshInstall(fresh)
        val upgraded = newDb()
        MigrationChainFixtures.installUpTo(upgraded, 2)
        MigrationChainFixtures.upgrade(upgraded, 2)

        assertEquals(15, MigrationChainFixtures.userVersion(upgraded))
        assertEquals(listOf("ok"), MigrationChainFixtures.queryStrings(upgraded, "PRAGMA integrity_check"))
        assertSchemaEquals(
            MigrationChainFixtures.schemaFingerprint(fresh),
            MigrationChainFixtures.schemaFingerprint(upgraded),
            "v2→v15",
        )
        // v2→v15 必须连列顺序也与全新装逐一相等
        assertEquals(
            MigrationChainFixtures.orderedColumns(fresh),
            MigrationChainFixtures.orderedColumns(upgraded),
        )
    }

    @Test fun v1ToV15UpgradeMatchesFreshInstallSchemaExceptRetainedLegacyTables() {
        val fresh = newDb()
        MigrationChainFixtures.freshInstall(fresh)
        val upgraded = newDb()
        MigrationChainFixtures.exec(upgraded, MigrationChainFixtures.V1_SCHEMA)
        MigrationChainFixtures.setUserVersion(upgraded, 1)
        MigrationChainFixtures.upgrade(upgraded, 1)

        assertEquals(15, MigrationChainFixtures.userVersion(upgraded))
        assertEquals(listOf("ok"), MigrationChainFixtures.queryStrings(upgraded, "PRAGMA integrity_check"))

        val legacy = MigrationChainFixtures.V1_LEGACY_BACKUP_TABLES
        val freshAll = MigrationChainFixtures.schemaFingerprint(fresh)
        val upgradedAll = MigrationChainFixtures.schemaFingerprint(upgraded)
        // append-only 契约：旧表改名保留，且全新装不应有它们
        assertTrue("v1 旧表应保留：${upgradedAll.keys}", upgradedAll.keys.containsAll(legacy))
        legacy.forEach { assertFalse("fresh 不应含 $it", freshAll.containsKey(it)) }
        assertTrue("不应残留 FROM_V1 临时表", upgradedAll.keys.none { it.startsWith("_") })

        assertSchemaEquals(
            freshAll,
            MigrationChainFixtures.schemaFingerprint(upgraded, excludeTables = legacy),
            "v1→v15",
        )
        // 列顺序：除 banks 外逐表同序；banks 的 version 由 ALTER 追加在末位（显式固化该已知差异）
        val freshCols = MigrationChainFixtures.orderedColumns(fresh)
        val upgradedCols = MigrationChainFixtures.orderedColumns(upgraded, excludeTables = legacy)
        assertEquals(listOf("id", "code", "name", "builtin", "version", "created_at"), freshCols["banks"])
        assertEquals(listOf("id", "code", "name", "builtin", "created_at", "version"), upgradedCols["banks"])
        (freshCols.keys - "banks").forEach { t ->
            assertEquals("v1→v15: ordered columns $t", freshCols.getValue(t), upgradedCols.getValue(t))
        }
    }

    @Test fun schemaFingerprintDetectsColumnIndexConstraintDrift() {
        fun fpOf(vararg ddl: String): Map<String, String> {
            val db = newDb()
            ddl.forEach { MigrationChainFixtures.exec(db, it) }
            return MigrationChainFixtures.schemaFingerprint(db)
        }
        val table = "CREATE TABLE t(a INTEGER NOT NULL CHECK(a>0), b TEXT NOT NULL DEFAULT 'x', PRIMARY KEY(a,b))"
        val index = "CREATE INDEX idx_t_b ON t(b)"
        val base = fpOf(table, index)

        // 自反：同一 schema 必相等（防「恒不等」的假守卫）
        assertEquals(base, fpOf(table, index))

        // 负对照 1：删索引
        assertNotEquals("删索引", base.getValue("t"), fpOf(table).getValue("t"))
        // 负对照 2：索引唯一性变化
        assertNotEquals(
            "索引 unique 变化",
            base.getValue("t"),
            fpOf(table, "CREATE UNIQUE INDEX idx_t_b ON t(b)").getValue("t"),
        )
        // 负对照 3：加列
        assertNotEquals(
            "加列",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER NOT NULL CHECK(a>0), b TEXT NOT NULL DEFAULT 'x', c TEXT, PRIMARY KEY(a,b))",
                index,
            ).getValue("t"),
        )
        // 负对照 4：改默认值
        assertNotEquals(
            "改默认值",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER NOT NULL CHECK(a>0), b TEXT NOT NULL DEFAULT 'y', PRIMARY KEY(a,b))",
                index,
            ).getValue("t"),
        )
        // 负对照 5：notnull 变化
        assertNotEquals(
            "notnull 变化",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER NOT NULL CHECK(a>0), b TEXT DEFAULT 'x', PRIMARY KEY(a,b))",
                index,
            ).getValue("t"),
        )
        // 负对照 6：CHECK 去掉 / 改阈值
        assertNotEquals(
            "CHECK 去掉",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER NOT NULL, b TEXT NOT NULL DEFAULT 'x', PRIMARY KEY(a,b))",
                index,
            ).getValue("t"),
        )
        assertNotEquals(
            "CHECK 改阈值",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER NOT NULL CHECK(a>1), b TEXT NOT NULL DEFAULT 'x', PRIMARY KEY(a,b))",
                index,
            ).getValue("t"),
        )
        // 负对照 7：主键变化 / 缺表
        assertNotEquals(
            "PK 变化",
            base.getValue("t"),
            fpOf(
                "CREATE TABLE t(a INTEGER PRIMARY KEY, b TEXT NOT NULL DEFAULT 'x', CHECK(a>0))",
                index,
            ).getValue("t"),
        )
        assertNotEquals("缺表", base.keys, fpOf().keys)

        // 负对照 8：列序不入归一键（按名排序，兼容 v1 banks 的 ALTER 追加差异），但 orderedColumns 必须发现列序漂移
        val orderA = newDb()
        MigrationChainFixtures.exec(orderA, "CREATE TABLE u(a INTEGER, b TEXT)")
        val orderB = newDb()
        MigrationChainFixtures.exec(orderB, "CREATE TABLE u(b TEXT, a INTEGER)")
        assertEquals(
            "列序不计入归一键",
            MigrationChainFixtures.schemaFingerprint(orderA).getValue("u"),
            MigrationChainFixtures.schemaFingerprint(orderB).getValue("u"),
        )
        assertNotEquals(
            "orderedColumns 必须发现列序漂移",
            MigrationChainFixtures.orderedColumns(orderA),
            MigrationChainFixtures.orderedColumns(orderB),
        )
    }

    @Test fun checkExtractionFindsColumnAndTableLevelChecksAndSkipsStringLiterals() {
        val db = newDb()
        val ddl = """CREATE TABLE probe(
            a INTEGER CHECK(a>0),
            b TEXT NOT NULL,
            note TEXT NOT NULL DEFAULT 'CHECK(ignored)',
            CHECK(length(trim(b))>0)
        )"""
        MigrationChainFixtures.exec(db, ddl)
        val fp = MigrationChainFixtures.schemaFingerprint(db).getValue("probe")
        assertTrue(fp, fp.contains("checks=[CHECK(a>0); CHECK(length(trim(b))>0)]"))
        // 字符串字面量里的 CHECK(...) 不得被提取：恰好只有列级 + 表级两条
        assertEquals(
            listOf("CHECK(a>0)", "CHECK(length(trim(b))>0)"),
            MigrationChainFixtures.extractChecks(ddl),
        )
    }

    @Test fun checkExtractionSeesRealMigrationConstraints() {
        val fresh = newDb()
        MigrationChainFixtures.freshInstall(fresh)
        val fp = MigrationChainFixtures.schemaFingerprint(fresh)
        assertTrue(fp.getValue("word_tags"), fp.getValue("word_tags").contains("checks=[CHECK(length(trim(tag))>0)]"))
        assertEquals(3, MigrationChainFixtures.extractChecks(MigrationV6.CREATE_V6[4]).size) // spell_log
        assertEquals(3, MigrationChainFixtures.extractChecks(MigrationV11.CREATE_V11[0]).size) // achievement_unlocks
        assertEquals(2, MigrationChainFixtures.extractChecks(MigrationV13.CREATE_V13[0]).size) // sense_recall_events
    }

    @Test fun dbHelperDispatchWiringCoversEveryMigrationInOrder() {
        val repository = source("src/main/java/com/ciyi/app/data/WordRepository.kt")
        val runner = source("src/main/java/com/ciyi/app/data/MigrationRunner.kt")
        val dispatchPattern = Regex("MigrationV\\d+\\.(?:CREATE_V\\d+|FROM_V1)")

        // T-03：DbHelper 只做 Android exec 桥接，分派全部委托给可 JVM 测试的 MigrationRunner。
        val onCreateBody = bracedBlockAfter(repository, "override fun onCreate(db: SQLiteDatabase)")
        assertTrue(
            onCreateBody,
            onCreateBody.contains("MigrationRunner.createSchema { db.execSQL(it) }")
        )
        val onUpgradeBody = bracedBlockAfter(
            repository, "override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)"
        )
        assertTrue(
            onUpgradeBody,
            onUpgradeBody.contains("MigrationRunner.upgrade(oldVersion, newVersion, { db.execSQL(it) })")
        )
        assertTrue("v1 迁移前仍快照", onUpgradeBody.contains("AutoBackup.beforeMigration(appContext, db)"))
        val onDowngradeBody = bracedBlockAfter(
            repository, "override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)"
        )
        assertTrue(onDowngradeBody.contains("MigrationRunner.downgrade(oldVersion, newVersion)"))
        assertFalse(
            "DbHelper 不再直接持有迁移 DDL 分派",
            dispatchPattern.containsMatchIn(onCreateBody + onUpgradeBody)
        )

        val bound = Regex("""(\d+) -> MigrationV(\d+)\.CREATE_V(\d+)""").findAll(runner)
            .map { Triple(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
            .toList()
        assertEquals("MigrationRunner 常量表必须按 V2..V15 完整映射", (2..15).map { Triple(it, it, it) }, bound)
        assertTrue(runner.contains("MigrationV2.FROM_V1.forEach(exec)"))
        val databaseVersion = Regex("const val DATABASE_VERSION = (\\d+)").find(runner)?.groupValues?.get(1)?.toInt()
        assertEquals(MigrationChainFixtures.LATEST_VERSION, databaseVersion)
        assertEquals(15, MigrationChainFixtures.LATEST_VERSION)
        assertEquals((2..15).toSet(), MigrationChainFixtures.CREATE_BY_VERSION.keys)
        assertEquals(MigrationChainFixtures.LATEST_VERSION, MigrationChainFixtures.CREATE_BY_VERSION.keys.max())
    }

    private fun bracedBlockAfter(source: String, marker: String): String {
        val start = source.indexOf(marker)
        assertTrue("missing marker: $marker", start >= 0)
        val open = source.indexOf('{', start + marker.length)
        assertTrue("missing '{' after $marker", open >= 0)
        var depth = 0
        var i = open
        while (i < source.length) {
            when (source[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return source.substring(open + 1, i)
                }
            }
            i++
        }
        error("unbalanced braces after $marker")
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
