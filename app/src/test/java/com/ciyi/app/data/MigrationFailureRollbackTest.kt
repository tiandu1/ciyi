package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T-07：迁移失败与回滚。
 * 用 sqlite-jdbc 显式事务模拟框架对 onUpgrade 的包裹：链中注入失败 → 回滚后 user_version 与 schema 都留在起点；
 * 正常路径在显式事务提交后 schema 完整。
 */
class MigrationFailureRollbackTest {

    private val connections = mutableListOf<Connection>()

    @Before fun setUp() { connections.clear() }
    @After fun tearDown() { connections.forEach { it.close() } }

    private fun newDb(): Connection =
        DriverManager.getConnection("jdbc:sqlite::memory:").also { connections += it }

    @Test fun failingStatementInsideUpgradeRollsBackVersionAndPartialSchema() {
        val conn = newDb()
        MigrationChainFixtures.installUpTo(conn, 14)
        val before = MigrationChainFixtures.schemaFingerprint(conn)
        val executed = mutableListOf<String>()

        val failure = assertThrows(IllegalStateException::class.java) {
            conn.autoCommit = false
            try {
                MigrationRunner.upgrade(14, 15, { sql ->
                    if (executed.size == 1) error("注入的迁移失败")
                    executed += sql
                    MigrationChainFixtures.exec(conn, sql)
                })
                conn.commit()
            } catch (e: Throwable) {
                conn.rollback()
                throw e
            } finally {
                conn.autoCommit = true
            }
        }
        assertEquals("注入的迁移失败", failure.message)
        assertEquals("首条 CREATE TABLE 已执行后才失败", 1, executed.size)
        assertEquals(14, MigrationChainFixtures.userVersion(conn))
        assertEquals("半成品表必须随回滚消失", before, MigrationChainFixtures.schemaFingerprint(conn))
        assertFalse(MigrationChainFixtures.schemaFingerprint(conn).keys.contains("word_tags"))
    }

    @Test fun failingLaterStatementMidChainLeavesStartingSchemaIntact() {
        val conn = newDb()
        MigrationChainFixtures.installUpTo(conn, 9)
        val before = MigrationChainFixtures.schemaFingerprint(conn)
        var count = 0

        assertThrows(IllegalStateException::class.java) {
            conn.autoCommit = false
            try {
                MigrationRunner.upgrade(9, 15, { sql ->
                    count++
                    if (count == 4) error("链中段失败")
                    MigrationChainFixtures.exec(conn, sql)
                })
                conn.commit()
            } catch (e: Throwable) {
                conn.rollback()
                throw e
            } finally {
                conn.autoCommit = true
            }
        }
        assertEquals(9, MigrationChainFixtures.userVersion(conn))
        assertEquals(before, MigrationChainFixtures.schemaFingerprint(conn))
        assertFalse(MigrationChainFixtures.schemaFingerprint(conn).keys.contains("achievement_unlocks"))
    }

    @Test fun successfulUpgradeInExplicitTransactionCommitsWholeChain() {
        val conn = newDb()
        MigrationChainFixtures.installUpTo(conn, 14)
        conn.autoCommit = false
        try {
            MigrationRunner.upgrade(14, 15, { MigrationChainFixtures.exec(conn, it) })
            MigrationChainFixtures.setUserVersion(conn, 15)
            conn.commit()
        } finally {
            conn.autoCommit = true
        }
        assertEquals(15, MigrationChainFixtures.userVersion(conn))
        assertTrue(MigrationChainFixtures.schemaFingerprint(conn).keys.contains("word_tags"))
        assertEquals(listOf("ok"), MigrationChainFixtures.queryStrings(conn, "PRAGMA integrity_check"))
    }

    @Test fun beforeMigrationFailureStillAllowsV1UpgradeToCommit() {
        val conn = newDb()
        MigrationChainFixtures.exec(conn, MigrationChainFixtures.V1_SCHEMA)
        conn.autoCommit = false
        try {
            MigrationRunner.upgrade(1, 15, { MigrationChainFixtures.exec(conn, it) }) {
                throw java.io.IOException("快照写入失败")
            }
            MigrationChainFixtures.setUserVersion(conn, 15)
            conn.commit()
        } finally {
            conn.autoCommit = true
        }
        assertEquals(15, MigrationChainFixtures.userVersion(conn))
        val tables = MigrationChainFixtures.schemaFingerprint(conn).keys
        assertTrue(tables.containsAll(MigrationChainFixtures.V15_TABLES))
        assertTrue(tables.containsAll(MigrationChainFixtures.V1_LEGACY_BACKUP_TABLES))
    }
}
