package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** 统计报告的多条查询必须落在同一次只读快照里（导入等锁外写入不能插进来拼半份报告）。 */
class StatisticsSnapshotTest {
    private lateinit var connection: Connection
    private lateinit var store: StatisticsStore
    private val queryDepths = mutableListOf<Int>()
    private var depth = 0
    private val zone: ZoneId = ZoneId.systemDefault()
    private val day: LocalDate = LocalDate.of(2026, 11, 16)

    private fun at(hour: Int): Long =
        ZonedDateTime.of(day.atTime(hour, 0), zone).toInstant().toEpochMilli()

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        val db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun <T> readSnapshot(body: () -> T): T {
                depth++
                try { return body() } finally { depth-- }
            }
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setObject(i + 1, v) }
                    s.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
                queryDepths += depth
                return connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setString(i + 1, v?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate { r.metaData.getColumnName(it) to r.getObject(it) })
                    } }
                }
            }
        }
        (MigrationV2.CREATE_V2 + MigrationV6.CREATE_V6 + MigrationV9.CREATE_V9 +
            MigrationV13.CREATE_V13 + MigrationV14.CREATE_V14).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(1,'b','B',1)")
        db.execute("INSERT INTO lexicon(id,headword,tier) VALUES(7,'apple',1)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,7,1)")
        db.execute("INSERT INTO progress(lexicon_id,state,interval_days,due_at) VALUES(7,2,3,?)", listOf(at(9)))
        db.execute(
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json,audit,revoked,duration_ms) VALUES(1,'k1',7,1,'REVIEW',5,?,0,NULL,'null','null','[]',0,30000)",
            listOf(at(9)))
        store = StatisticsStore(db)
    }

    @After fun close() { connection.close() }

    @Test fun everyReportQueryRunsInsideOneSnapshot() {
        val report = store.report(bankId = 1, coreOnly = false, boundaryHour = 0, days = 3, now = at(12), zone = zone)
        assertTrue("报告应当真的读库", queryDepths.isNotEmpty())
        assertTrue("每条查询都必须在快照内，实测深度=$queryDepths", queryDepths.all { it > 0 })
        assertEquals(3, report.days.size)
        assertEquals(1, report.lifetimeWords)
        assertEquals(0, depth)
    }

    @Test fun snapshotIsReleasedEvenWhenReportThrows() {
        try {
            store.report(bankId = 1, coreOnly = false, boundaryHour = 0, days = 0, now = at(12), zone = zone)
        } catch (_: IllegalArgumentException) { }
        assertEquals("require 失败也不能把快照深度留下", 0, depth)
    }
}
