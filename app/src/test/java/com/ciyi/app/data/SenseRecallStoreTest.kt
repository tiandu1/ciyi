package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class SenseRecallStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: SenseRecallStore
    private val sense = "0000000a-0000-4000-8000-00000000000a"

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setObject(i + 1, v) }
                    s.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, v -> s.setString(i + 1, v?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV12.CREATE_V12 + MigrationV13.CREATE_V13 + MigrationV14.CREATE_V14).forEach { db.execute(it) }
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'lag','落后')")
        db.execute("INSERT INTO word_senses(id,lexicon_id,position,definition) VALUES(?,?,0,?)", listOf(sense, 10, "落后"))
        store = SenseRecallStore(db)
    }

    @After fun close() { connection.close() }

    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e } finally { connection.autoCommit = true }
    }

    private fun recall(key: String, grade: Int, at: Long = 1000) = SenseRecall(key, sense, 10, grade, at)
    private fun count() = (db.query("SELECT count(*) AS n FROM sense_recall_events").single()["n"] as Number).toInt()

    @Test fun requiresTransaction() {
        assertThrows(IllegalStateException::class.java) { store.record(recall("k1", 5)) }
    }

    @Test fun recordInsertsOneRow() {
        transaction { store.record(recall("k1", 5)) }
        assertEquals(1, count())
    }

    @Test fun sameKeySameContentIsIdempotent() {
        transaction { store.record(recall("k1", 5)) }
        transaction { store.record(recall("k1", 5)) }
        assertEquals(1, count())
    }

    @Test fun sameKeyDifferentContentRejected() {
        transaction { store.record(recall("k1", 5)) }
        assertThrows(IllegalStateException::class.java) { transaction { store.record(recall("k1", 3)) } }
        assertEquals(1, count())
    }

    @Test fun blankKeyOrSenseRejected() {
        assertThrows(IllegalArgumentException::class.java) { transaction { store.record(SenseRecall("", sense, 10, 5, 1)) } }
        assertThrows(IllegalArgumentException::class.java) { transaction { store.record(SenseRecall("k1", "", 10, 5, 1)) } }
        assertThrows(IllegalArgumentException::class.java) { transaction { store.record(SenseRecall("k1", sense, 0, 5, 1)) } }
    }

    @Test fun revokeMarksWithoutDeleting() {
        transaction { store.record(recall("k1", 5)) }
        transaction { store.revoke("k1") }
        assertEquals(1, count())
        assertEquals(1, (db.query("SELECT revoked FROM sense_recall_events WHERE event_key='k1'").single()["revoked"] as Number).toInt())
    }

    @Test fun recallsForSenseExcludesRevokedAndOrdersDesc() {
        transaction { store.record(recall("k1", 5, at = 1000)) }
        transaction { store.record(recall("k2", 1, at = 2000)) }
        transaction { store.record(recall("k3", 3, at = 1500)) }
        transaction { store.revoke("k3") }
        val list = store.recallsForSense(sense, 10)
        assertEquals(listOf("k2", "k1"), list.map { it.eventKey })
        assertEquals(1, list.first().grade)
    }

    @Test fun restoreRemapsWordAndSkipsUnknownSense() {
        val rows = JSONArray()
            .put(JSONObject().put("event_key", "k1").put("sense_id", sense).put("lexicon_id", 99)
                .put("grade", 5).put("at", 1000).put("duration_ms", 200))
            .put(JSONObject().put("event_key", "k2").put("sense_id", "unknown-sense").put("lexicon_id", 10)
                .put("grade", 3).put("at", 1000).put("duration_ms", 0))
        transaction { store.restore(rows, setOf(sense), mapOf(99L to 10L)) }
        // k1 的 sense 已知、lexicon 经 wordIds 重映射为 10 → 写入；k2 的 sense 不在集合 → 跳过。
        assertEquals(1, count())
        val stored = db.query("SELECT lexicon_id FROM sense_recall_events WHERE event_key='k1'").single()
        assertEquals(10L, (stored["lexicon_id"] as Number).toLong())
    }

    @Test fun restoreSkipsWhenWordIdUnmapped() {
        val rows = JSONArray().put(JSONObject().put("event_key", "k1").put("sense_id", sense)
            .put("lexicon_id", 77).put("grade", 5).put("at", 1000).put("duration_ms", 0))
        transaction { store.restore(rows, setOf(sense), emptyMap()) }
        assertEquals(0, count())
    }

    @Test fun durationAndRevokedDefaultsRoundTrip() {
        transaction { store.record(SenseRecall("k1", sense, 10, 4, 1000)) }
        val r = store.recallsForSense(sense, 10).single()
        assertEquals(0L, r.durationMs)
        assertTrue(r.grade == 4)
    }

    @Test fun statsForWordAggregatesCountAndLatestExcludingRevoked() {
        val senseB = "0000000b-0000-4000-8000-00000000000b"
        db.execute("INSERT INTO word_senses(id,lexicon_id,position,definition) VALUES(?,?,1,?)", listOf(senseB, 10, "b"))
        transaction {
            store.record(SenseRecall("k1", sense, 10, 5, 1000))
            store.record(SenseRecall("k2", sense, 10, 3, 2000))   // same sense, later
            store.record(SenseRecall("k3", senseB, 10, 1, 1500))
            store.record(SenseRecall("k4", senseB, 10, 1, 3000))
        }
        transaction { store.revoke("k4") } // senseB 最新一条撤销，最近时间应回到 1500
        val stats = store.statsForWord(10)
        assertEquals(2, stats.size)
        // sense 有 2 次、最近 2000；senseB 撤销后 1 次、最近 1500。按 last_at 倒序 → sense 先。
        assertEquals(sense, stats[0].senseId)
        assertEquals(2, stats[0].count)
        assertEquals(2000L, stats[0].lastAt)
        assertEquals(senseB, stats[1].senseId)
        assertEquals(1, stats[1].count)
        assertEquals(1500L, stats[1].lastAt)
    }

    @Test fun statsForWordEmptyWhenNoRecalls() {
        assertEquals(0, store.statsForWord(10).size)
    }

    @Test fun statsForWordExcludesAllRevokedSense() {
        transaction { store.record(SenseRecall("k1", sense, 10, 5, 1000)) }
        transaction { store.revoke("k1") }
        assertEquals(0, store.statsForWord(10).size)
    }

    @Test fun recordDefaultsToAutoSourceAndRoundTrips() {
        transaction { store.record(recall("k1", 5)) }
        val r = store.recallsForSense(sense, 10).single()
        assertEquals(RecallSource.AUTO, r.source)
    }

    @Test fun manualRecordRoundTripsSource() {
        transaction { store.record(SenseRecall("m1", sense, 10, 3, 1000, 0, RecallSource.MANUAL)) }
        val r = store.recallsForSense(sense, 10).single()
        assertEquals(RecallSource.MANUAL, r.source)
    }

    @Test fun invalidSourceRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            transaction { store.record(SenseRecall("k1", sense, 10, 5, 1000, 0, "BOGUS")) }
        }
    }

    @Test fun deleteManualOnlyRemovesManualRow() {
        transaction {
            store.record(SenseRecall("a1", sense, 10, 5, 1000, 0, RecallSource.AUTO))
            store.record(SenseRecall("m1", sense, 10, 3, 1000, 0, RecallSource.MANUAL))
        }
        transaction { store.deleteManual("a1") } // AUTO 不可删
        assertEquals(2, count())
        transaction { store.deleteManual("m1") }
        assertEquals(1, count())
        assertEquals(RecallSource.AUTO, store.recallsForSense(sense, 10).single().source)
    }

    @Test fun manualEventsForWordListsOnlyManualWithKeys() {
        transaction {
            store.record(SenseRecall("a1", sense, 10, 5, 1000, 0, RecallSource.AUTO))
            store.record(SenseRecall("m1", sense, 10, 3, 1500, 0, RecallSource.MANUAL))
            store.record(SenseRecall("m2", sense, 10, 1, 2000, 0, RecallSource.MANUAL))
        }
        val manual = store.manualEventsForWord(10)
        assertEquals(2, manual.size)
        assertEquals(setOf("m1", "m2"), manual.map { it.eventKey }.toSet())
        assertTrue(manual.all { it.source == RecallSource.MANUAL })
        // 时间倒序：m2(2000) 先于 m1(1500)
        assertEquals("m2", manual.first().eventKey)
    }

    @Test fun manualEventsForWordEmptyWhenOnlyAuto() {
        transaction { store.record(SenseRecall("a1", sense, 10, 5, 1000)) }
        assertEquals(0, store.manualEventsForWord(10).size)
    }
}
