package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/**
 * T-03：DbHelper 建库/升级/降级分派抽为 [MigrationRunner] 后的 JVM 行为测试。
 * v1..v15 起点分派、v1 的 FROM_V1 与 beforeMigration 吞错语义、onDowngrade 抛错、与全新装 schema 等价。
 */
class MigrationRunnerTest {

    private val connections = mutableListOf<Connection>()

    @Before fun setUp() { connections.clear() }
    @After fun tearDown() { connections.forEach { it.close() } }

    private fun newDb(): Connection =
        DriverManager.getConnection("jdbc:sqlite::memory:").also { connections += it }

    private fun exec(conn: Connection, sql: String) = MigrationChainFixtures.exec(conn, sql)

    @Test fun createSchemaRunsEveryVersionInOrder() {
        val recorded = mutableListOf<String>()
        MigrationRunner.createSchema { recorded += it }
        assertEquals((2..15).flatMap { MigrationRunner.statementsFor(it) }, recorded)
        assertEquals(15, MigrationRunner.DATABASE_VERSION)
        assertTrue("未知版本不应有语句", MigrationRunner.statementsFor(16).isEmpty())
        assertTrue(MigrationRunner.statementsFor(1).isEmpty())
        (2..15).forEach { version ->
            assertTrue(
                "statementsFor($version) 必须直接绑定 MigrationV$version.CREATE_V$version",
                MigrationRunner.statementsFor(version) === MigrationChainFixtures.CREATE_BY_VERSION.getValue(version)
            )
        }
    }

    @Test fun createSchemaBuildsThePinnedV15Schema() {
        val conn = newDb()
        MigrationRunner.createSchema { exec(conn, it) }
        assertEquals(MigrationChainFixtures.V15_TABLES, MigrationChainFixtures.schemaFingerprint(conn).keys)
        assertEquals(listOf("ok"), MigrationChainFixtures.queryStrings(conn, "PRAGMA integrity_check"))
    }

    @Test fun upgradeDispatchesOnlyNewerVersionsAndNeverBeforeMigrationAboveV1() {
        for (old in 2..14) {
            val calls = mutableListOf<String>()
            var beforeMigration = 0
            MigrationRunner.upgrade(old, 15, { calls += it }) { beforeMigration++ }
            assertEquals("old=$old 不应调用 beforeMigration", 0, beforeMigration)
            assertEquals(
                "old=$old 只跑 V(old+1)..V15",
                (old + 1..15).flatMap { MigrationRunner.statementsFor(it) },
                calls
            )
        }
        val atLatest = mutableListOf<String>()
        MigrationRunner.upgrade(15, 15, { atLatest += it })
        assertTrue("已是最新版本不再执行任何 DDL", atLatest.isEmpty())
    }

    @Test fun v1UpgradeRunsBeforeMigrationThenFromV1ThenV3ToV15() {
        val calls = mutableListOf<String>()
        var beforeMigration = 0
        MigrationRunner.upgrade(1, 15, { calls += it }) { beforeMigration++ }
        assertEquals(1, beforeMigration)
        assertEquals(
            MigrationV2.FROM_V1 + (3..15).flatMap { MigrationRunner.statementsFor(it) },
            calls
        )
    }

    @Test fun beforeMigrationFailureIsSwallowedAndUpgradeStillCompletes() {
        val conn = newDb()
        MigrationChainFixtures.exec(conn, MigrationChainFixtures.V1_SCHEMA)
        var attempted = false
        MigrationRunner.upgrade(1, 15, { exec(conn, it) }) {
            attempted = true
            error("快照目录不可写")
        }
        assertTrue("beforeMigration 必须被调用", attempted)
        val tables = MigrationChainFixtures.schemaFingerprint(conn).keys
        assertTrue(tables.containsAll(MigrationChainFixtures.V15_TABLES))
        assertTrue("append-only 旧表改名保留", tables.containsAll(MigrationChainFixtures.V1_LEGACY_BACKUP_TABLES))
        assertTrue(tables.none { it.startsWith("_") })
    }

    @Test fun upgradeFromEveryStartMatchesCreateSchema() {
        val fresh = newDb()
        MigrationRunner.createSchema { exec(fresh, it) }
        val expected = MigrationChainFixtures.schemaFingerprint(fresh)
        for (old in 2..14) {
            val conn = newDb()
            MigrationChainFixtures.installUpTo(conn, old)
            MigrationRunner.upgrade(old, 15, { exec(conn, it) })
            assertEquals("old=$old → v15", expected, MigrationChainFixtures.schemaFingerprint(conn))
        }
    }

    @Test fun downgradeThrowsIllegalStateWithBothVersions() {
        val error = assertThrows(IllegalStateException::class.java) {
            MigrationRunner.downgrade(15, 14)
        }
        assertEquals("不支持数据库降级：15 -> 14", error.message)
    }

    @Test fun dbHelperDelegatesAllDispatchToMigrationRunner() {
        val repository = source("src/main/java/com/ciyi/app/data/WordRepository.kt")
        val runner = source("src/main/java/com/ciyi/app/data/MigrationRunner.kt")
        val onCreateBody = bracedBlockAfter(repository, "override fun onCreate(db: SQLiteDatabase)")
        assertTrue(onCreateBody.contains("MigrationRunner.createSchema { db.execSQL(it) }"))
        val onUpgradeBody = bracedBlockAfter(
            repository, "override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)"
        )
        assertTrue(
            onUpgradeBody,
            onUpgradeBody.contains("MigrationRunner.upgrade(oldVersion, newVersion, { db.execSQL(it) })")
        )
        assertTrue(onUpgradeBody.contains("AutoBackup.beforeMigration(appContext, db)"))
        val onDowngradeBody = bracedBlockAfter(
            repository, "override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int)"
        )
        assertTrue(onDowngradeBody.contains("MigrationRunner.downgrade(oldVersion, newVersion)"))
        assertFalse(
            "DbHelper 不再直接持有迁移 DDL 分派",
            Regex("MigrationV\\d+\\.(?:CREATE_V\\d+|FROM_V1)").containsMatchIn(onCreateBody + onUpgradeBody)
        )
        (2..15).forEach { version ->
            assertTrue("MigrationRunner 缺 V$version 映射", runner.contains("$version -> MigrationV$version.CREATE_V$version"))
        }
        assertTrue(runner.contains("MigrationV2.FROM_V1.forEach(exec)"))
        assertEquals(15, Regex("const val DATABASE_VERSION = (\\d+)").find(runner)?.groupValues?.get(1)?.toInt())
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
