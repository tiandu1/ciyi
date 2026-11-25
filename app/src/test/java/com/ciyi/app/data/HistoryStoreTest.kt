package com.ciyi.app.data

import com.ciyi.app.core.Sm2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * 学习记录的数据层契约：列表的筛选 / 排序 / 分页，以及两种改判的副作用差异。
 * 「纠正当时的误标」不新增事件与复习记录条数，「现在重新复习」各加一条且可撤销。
 */
class HistoryStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var journal: LearningJournal
    private lateinit var stack: UndoStack
    private lateinit var store: HistoryStore

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, value -> s.setObject(i + 1, value) }
                    s.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, value -> s.setString(i + 1, value?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate { r.metaData.getColumnName(it) to r.getObject(it) })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 + MigrationV9.CREATE_V9).forEach { db.execute(it) }
        if (db.query("PRAGMA table_info(lexicon)").none { it["name"] == "tier" }) {
            db.execute("ALTER TABLE lexicon ADD COLUMN tier INTEGER NOT NULL DEFAULT 1")
        }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(2,'test','Test',1)")
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(3,'other','Other',1)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(7,'apple','一种水果')")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(8,'banana','黄色水果')")
        db.execute("CREATE TABLE test_snapshots(word INTEGER PRIMARY KEY,state TEXT NOT NULL)")
        journal = LearningJournal(db, ::snapshot) { id, state ->
            db.execute("INSERT OR REPLACE INTO test_snapshots(word,state) VALUES(?,?)", listOf(id, ReviewHistory.encode(state)))
        }
        stack = UndoStack(db)
        store = HistoryStore(db, journal, stack)
    }

    @After fun close() { connection.close() }

    private fun snapshot(id: Long) = db.query("SELECT state FROM test_snapshots WHERE word=?", listOf(id))
        .singleOrNull()?.let { ReviewHistory.decode(it.getValue("state") as String) }
    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }
    private fun review(word: Long, bank: Long, grade: Int, at: Long): ReviewHistory.Event =
        transaction { store.reviewNow(word, bank, grade, false, at) }
    private fun eventCount() = db.query("SELECT id FROM learning_events").size
    private fun logCount() = db.query("SELECT id FROM review_log").size
    private fun logRows(where: String, args: List<Any?> = emptyList()) =
        db.query("SELECT id FROM review_log WHERE $where", args).size
    private fun rowOf(key: String) = store.rows(includeSystem = true).single { it.eventKey == key }

    @Test fun listSortsByTimeAndFiltersByBankQueryAndWindow() {
        review(7, 2, Sm2.GRADE_GOOD, T0)
        val banana = review(8, 2, Sm2.GRADE_AGAIN, T0 + 1000)
        val otherBank = review(7, 3, Sm2.GRADE_HARD, T0 + 2000)
        transaction { journal.append(8, 2, ReviewHistory.Kind.PRACTICE, Sm2.GRADE_GOOD, T0 + 3000, false) }

        assertEquals(listOf("banana", "apple", "banana", "apple"), store.rows().map { it.headword })
        assertEquals(listOf("banana", "banana", "apple"), store.rows(bankId = 2).map { it.headword })
        assertEquals(listOf("banana", "apple"), store.rows(sinceAt = T0 + 2000).map { it.headword })
        assertEquals(listOf("banana", "apple"), store.rows(limit = 2, offset = 2).map { it.headword })
        assertEquals(2, store.rows(query = " banana ").size)
        assertEquals(2, store.rows(query = "黄色").size)
        assertEquals(1, store.rows(bankId = 3).size)

        val row = store.rows().single { it.eventKey == banana.key }
        assertEquals(T0 + 1000, row.at)
        assertEquals(Sm2.GRADE_AGAIN, row.grade)
        assertEquals(8L, row.lexiconId)
        assertEquals(2L, row.bankId)
        assertEquals(ReviewHistory.Kind.REVIEW, row.kind)
        assertEquals("Test", row.bankName)
        assertEquals("黄色水果", row.meaning)
        assertFalse(row.useFsrs)
        assertFalse(row.revoked)
        assertEquals("[]", row.audit)
        assertEquals(0, row.corrections)
        assertEquals("Other", store.rows().single { it.eventKey == otherBank.key }.bankName)
    }

    @Test fun dayWindowIncludesItsStartAndExcludesTheNextDay() {
        val dayMillis = 24 * 60 * 60 * 1000L
        val start = T0 / dayMillis * dayMillis
        val end = start + dayMillis
        val before = review(7, 2, Sm2.GRADE_GOOD, start - 1)
        val first = review(7, 2, Sm2.GRADE_GOOD, start)
        val last = transaction {
            journal.append(8, 2, ReviewHistory.Kind.PRACTICE, Sm2.GRADE_GOOD, end - 1, false)
        }
        val nextDay = review(7, 2, Sm2.GRADE_GOOD, end)

        assertEquals(listOf(last.key, first.key),
            store.rows(sinceAt = start, untilAt = end).map { it.eventKey })
        assertEquals(listOf(last.key, first.key, before.key),
            store.rows(untilAt = end).map { it.eventKey })
        assertEquals(listOf(nextDay.key, last.key, first.key),
            store.rows(sinceAt = start).map { it.eventKey })
        assertTrue(store.rows(sinceAt = start, untilAt = start).isEmpty())
        assertEquals(listOf(nextDay.key, last.key, first.key, before.key),
            store.rows().map { it.eventKey })
    }

    @Test fun dayBankAndCoreFiltersApplyBeforePaginationAndKeepRevokedAuditRows() {
        db.execute("UPDATE lexicon SET tier=2 WHERE id=8")
        val end = T0 + 24 * 60 * 60 * 1000L
        review(7, 2, Sm2.GRADE_GOOD, T0 - 1)
        val first = review(7, 2, Sm2.GRADE_GOOD, T0)
        val tied = review(7, 2, Sm2.GRADE_GOOD, T0 + 1000)
        val revoked = review(7, 2, Sm2.GRADE_GOOD, T0 + 1000)
        transaction {
            val top = stack.pop()
            assertEquals(revoked.key, top?.eventKey)
            journal.undo(top!!)
        }
        review(7, 3, Sm2.GRADE_GOOD, T0 + 2000)
        review(8, 2, Sm2.GRADE_GOOD, T0 + 3000)
        review(7, 2, Sm2.GRADE_GOOD, end)

        val rows = store.rows(bankId = 2, query = "水果", sinceAt = T0, untilAt = end, coreOnly = true)
        assertEquals(listOf(revoked.key, tied.key, first.key), rows.map { it.eventKey })
        assertTrue(rows.first().revoked)
        assertNotEquals("[]", rows.first().audit)
        assertTrue(rows.first().corrections > 0)
        assertEquals(listOf(tied.key), store.rows(bankId = 2, query = "水果", sinceAt = T0,
            limit = 1, offset = 1, untilAt = end, coreOnly = true).map { it.eventKey })
        assertEquals(listOf(first.key), store.rows(bankId = 2, sinceAt = T0,
            limit = 1, offset = 2, untilAt = end, coreOnly = true).map { it.eventKey })
        assertTrue(store.rows(bankId = 2, sinceAt = T0,
            limit = 1, offset = 3, untilAt = end, coreOnly = true).isEmpty())
        assertEquals(listOf(revoked.key), store.rows(bankId = 2, sinceAt = T0,
            onlyCorrected = true, untilAt = end, coreOnly = true).map { it.eventKey })
    }

    @Test fun defaultFiltersAndExistingPositionalParametersRemainUnchanged() {
        db.execute("UPDATE lexicon SET tier=2 WHERE id=8")
        val first = review(7, 2, Sm2.GRADE_GOOD, T0)
        val otherBank = review(7, 3, Sm2.GRADE_GOOD, T0 + 1000)
        val nonCore = review(8, 3, Sm2.GRADE_GOOD, T0 + 2000)
        val practice = transaction {
            journal.append(7, 3, ReviewHistory.Kind.PRACTICE, Sm2.GRADE_GOOD, T0 + 3000, false)
        }
        val system = transaction {
            journal.append(7, 3, ReviewHistory.Kind.SWITCH, -1, T0 + 4000, true)
        }
        val expected = listOf(practice.key, nonCore.key, otherBank.key, first.key)

        assertEquals(expected, store.rows().map { it.eventKey })
        assertEquals(expected, store.rows(untilAt = null, coreOnly = false).map { it.eventKey })
        assertEquals(listOf(system.key) + expected, store.rows(includeSystem = true).map { it.eventKey })
        assertEquals(listOf(practice.key),
            store.rows(3, "apple", T0 + 1000, false, true, 1, 1).map { it.eventKey })
        assertEquals(listOf(system.key, practice.key, otherBank.key),
            store.rows(3, "apple", T0 + 1000, false, true, 80, 0,
                T0 + 5000, true).map { it.eventKey })
    }

    @Test fun literalWildcardsDoNotWidenTheQueryAndSystemEventsStayHidden() {
        db.execute("UPDATE lexicon SET meaning='占比 50% 的水果' WHERE id=7")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(9,'cherry','占比 5% 的水果')")
        review(7, 2, Sm2.GRADE_GOOD, T0)
        review(9, 2, Sm2.GRADE_GOOD, T0 + 500)
        transaction { journal.append(7, 2, ReviewHistory.Kind.SWITCH, -1, T0 + 1000, true) }
        transaction { journal.append(8, 2, ReviewHistory.Kind.RESET, -1, T0 + 2000, false) }

        assertEquals(1, store.rows(query = "50%").size)
        assertEquals(1, store.rows(query = "5%").size)
        // 不转义时 % 会匹配全部事件（含系统事件共 4 条）；转义后只匹配释义里真带 % 的两条复习记录。
        assertEquals(2, store.rows(query = "%").size)
        assertEquals(0, store.rows(query = "_pple").size)
        assertEquals(1, store.rows(query = "apple").size)
        assertEquals(2, store.rows().size)
        assertEquals(4, store.rows(includeSystem = true).size)
    }

    @Test fun historyOfADeletedBankRemainsListed() {
        val orphan = review(7, 3, Sm2.GRADE_GOOD, T0)
        db.execute("UPDATE learning_events SET bank_id=-1 WHERE bank_id=3")
        db.execute("DELETE FROM banks WHERE id=3")

        val row = store.rows().single()
        assertEquals(orphan.key, row.eventKey)
        assertEquals(-1L, row.bankId)
        assertEquals("", row.bankName)
        assertEquals("apple", row.headword)
        assertEquals(1, store.rows().size)
    }

    @Test fun amendingAStoredMarkKeepsTheTimeAndAddsNoNewStudy() {
        val first = review(7, 2, Sm2.GRADE_AGAIN, T0)
        assertEquals(1, eventCount())
        assertEquals(1, logCount())
        assertEquals(1, stack.count())

        assertTrue(transaction { store.amend(first.key, Sm2.GRADE_GOOD, T0 + 900000) })

        assertEquals(1, eventCount())
        assertEquals(1, logCount())
        assertEquals(1, logRows("id=?", listOf(first.logId)))
        assertEquals(1, stack.count())
        assertEquals(first.key, stack.peek()?.eventKey)
        assertEquals(1, db.query("SELECT seq FROM undo_stack WHERE event_key=?", listOf(first.key)).size)

        val row = store.rows().single()
        assertEquals(Sm2.GRADE_GOOD, row.grade)
        assertEquals(first.at, row.at)
        assertEquals(first.key, row.eventKey)
        assertFalse(row.revoked)
        assertEquals(1, row.corrections)
        assertTrue(row.audit.contains("\"from\":${Sm2.GRADE_AGAIN}"))
        assertTrue(row.audit.contains("\"to\":${Sm2.GRADE_GOOD}"))

        val event = journal.events("event_key=?", arrayOf(first.key)).single()
        assertEquals(snapshot(7), event.after)
        assertEquals(1, logRows("new_interval=?", listOf(event.after?.intervalDays)))
        assertEquals(1, logRows("at=?", listOf(first.at)))
    }

    @Test fun amendRefusesRevokedSystemAndUnchangedGrades() {
        val kept = review(7, 2, Sm2.GRADE_GOOD, T0)
        val practice = transaction {
            journal.append(7, 2, ReviewHistory.Kind.PRACTICE, Sm2.GRADE_GOOD, T0 + 1000, false)
        }
        val switch = transaction { journal.append(7, 2, ReviewHistory.Kind.SWITCH, -1, T0 + 2000, true) }
        val undone = review(8, 2, Sm2.GRADE_GOOD, T0 + 3000)
        transaction {
            val top = stack.pop()
            assertNotNull(top)
            assertEquals(undone.key, top?.eventKey)
            journal.undo(top!!)
        }
        val events = eventCount()
        val logs = logCount()

        assertFalse(transaction { store.amend("no-such-key", Sm2.GRADE_AGAIN) })
        assertFalse(transaction { store.amend(practice.key, Sm2.GRADE_AGAIN) })
        assertFalse(transaction { store.amend(switch.key, Sm2.GRADE_AGAIN) })
        assertFalse(transaction { store.amend(undone.key, Sm2.GRADE_AGAIN) })
        assertFalse(transaction { store.amend(kept.key, Sm2.GRADE_GOOD) })

        assertEquals(events, eventCount())
        assertEquals(logs, logCount())
        assertEquals("[]", rowOf(kept.key).audit)
        assertEquals(0, rowOf(kept.key).corrections)
        assertTrue(rowOf(undone.key).revoked)
        assertEquals(Sm2.GRADE_GOOD, rowOf(undone.key).grade)
        assertEquals(1, stack.count())
    }

    @Test fun restudyingNowAddsEventLogAndCredentialAndIsUndoable() {
        val first = review(7, 2, Sm2.GRADE_GOOD, T0)
        val before = snapshot(7)

        val again = transaction { store.reviewNow(7, 2, Sm2.GRADE_AGAIN, false, T0 + 1000) }

        assertNotEquals(first.key, again.key)
        assertEquals(T0 + 1000, again.at)
        assertEquals(2, eventCount())
        assertEquals(2, logCount())
        assertEquals(2, stack.count())
        assertEquals(2, store.rows().size)
        assertNotEquals(before, snapshot(7))

        val credential = transaction {
            val top = stack.pop()
            assertNotNull(top)
            journal.undo(top!!)
            top
        }
        assertEquals(again.key, credential?.eventKey)
        assertEquals(before, snapshot(7))
        assertEquals(1, logCount())
        assertEquals(1, store.rows().count { !it.revoked })
        assertEquals(1, store.rows(onlyCorrected = true).size)
    }

    @Test fun onlyCorrectedSelectsRecordsWithATrail() {
        val clean = review(7, 2, Sm2.GRADE_GOOD, T0)
        val amended = review(8, 2, Sm2.GRADE_GOOD, T0 + 1000)
        assertEquals(0, store.rows(onlyCorrected = true).size)
        assertTrue(transaction { store.amend(amended.key, Sm2.GRADE_HARD, T0 + 2000) })
        assertEquals(listOf(amended.key), store.rows(onlyCorrected = true).map { it.eventKey })
        assertEquals(2, store.rows().size)
        assertEquals(0, rowOf(clean.key).corrections)
        assertEquals(1, rowOf(amended.key).corrections)
        assertEquals(T0 + 1000, rowOf(amended.key).at)
    }

    @Test fun writesRefuseToRunOutsideATransaction() {
        val event = review(7, 2, Sm2.GRADE_GOOD, T0)
        try {
            store.amend(event.key, Sm2.GRADE_AGAIN)
            org.junit.Assert.fail("amend must require transaction")
        } catch (_: IllegalStateException) { }
        try {
            store.reviewNow(7, 2, Sm2.GRADE_AGAIN, false, T0 + 100)
            org.junit.Assert.fail("reviewNow must require transaction")
        } catch (_: IllegalStateException) { }
        assertEquals(1, eventCount())
        assertEquals(1, logCount())
        assertEquals(1, stack.count())
        assertEquals(Sm2.GRADE_GOOD, store.rows().single().grade)
    }

    @Test fun correctionsCountReadsTheAuditArrayLength() {
        assertEquals(0, HistoryStore.countCorrections("[]"))
        assertEquals(2, HistoryStore.countCorrections("""[{"at":1,"from":1,"to":5},{"at":2,"from":5,"action":"undo"}]"""))
        assertEquals(0, HistoryStore.countCorrections("{broken"))
        assertEquals(0, HistoryStore.countCorrections(""))
    }

    private companion object {
        const val T0 = 1700000000000L
    }
}
