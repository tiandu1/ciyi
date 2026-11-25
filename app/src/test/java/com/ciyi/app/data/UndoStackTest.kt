package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class UndoStackTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var journal: LearningJournal
    private lateinit var stack: UndoStack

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
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(2,'test','Test',1)")
        db.execute("INSERT INTO lexicon(id,headword) VALUES(7,'word')")
        db.execute("CREATE TABLE test_snapshots(word INTEGER PRIMARY KEY,state TEXT NOT NULL)")
        journal = LearningJournal(db, ::snapshot) { id, state ->
            db.execute("INSERT OR REPLACE INTO test_snapshots(word,state) VALUES(?,?)", listOf(id, ReviewHistory.encode(state)))
        }
        stack = UndoStack(db)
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
    private fun mark(key: String, grade: Int = 5, at: Long = 1700000000000L): ReviewHistory.Event =
        journal.mark(key, 7, 2, grade, at, false, false)
    private fun credentialOf(e: ReviewHistory.Event) =
        UndoEntry(e.wordId, e.bankId, e.logId ?: -e.id, e.at, "word", e.before, e.key)
    private fun entry(n: Int, key: String? = "k$n", before: ProgressSnapshot? = null) =
        UndoEntry(7, 2, 100L + n, 1000L + n, "word$n", before, key)

    @Test fun submittingAndUndoingKeepTheCredentialInStepWithProgress() {
        val first = transaction { mark("a") }
        transaction { stack.push(listOf(credentialOf(first))) }
        val second = transaction { mark("b", 1, first.at + 86400000) }
        transaction { stack.push(listOf(credentialOf(second))) }
        assertEquals(2, stack.count())
        assertEquals("b", stack.peek()?.eventKey)
        val undone = transaction {
            val top = stack.pop()
            assertNotNull(top)
            journal.undo(top!!)
            top
        }
        assertEquals("b", undone?.eventKey)
        assertEquals(1, stack.count())
        assertEquals("a", stack.peek()?.eventKey)
        assertEquals(first.after, snapshot(7))
        assertEquals(1, db.query("SELECT * FROM learning_events WHERE revoked=1").size)
        assertEquals(0, db.query("SELECT * FROM review_log WHERE id=?", listOf(second.logId)).size)
    }

    @Test fun undoRejectedAfterRollbackLeavesCredentialOnTheStack() {
        transaction { stack.push(listOf(entry(1, key = "missing"))) }
        try {
            transaction {
                val top = stack.pop()
                assertNotNull(top)
                journal.undo(top!!)
            }
            org.junit.Assert.fail("must reject unverifiable credential")
        } catch (_: IllegalStateException) { }
        assertEquals(1, stack.count())
        assertEquals("word1", stack.peek()?.headword)
    }

    @Test fun discardingTheTopRemovesOnlyTheCredential() {
        val first = transaction { mark("a") }
        transaction { stack.push(listOf(credentialOf(first), entry(2, key = "missing"))) }
        val eventsBefore = db.query("SELECT * FROM learning_events").size
        val logsBefore = db.query("SELECT * FROM review_log").size
        val progressBefore = snapshot(7)
        val discarded = transaction { stack.pop() }
        assertEquals("missing", discarded?.eventKey)
        assertEquals(1, stack.count())
        assertEquals("a", stack.peek()?.eventKey)
        assertEquals(eventsBefore, db.query("SELECT * FROM learning_events").size)
        assertEquals(logsBefore, db.query("SELECT * FROM review_log").size)
        assertEquals(progressBefore, snapshot(7))
        assertEquals(0, db.query("SELECT * FROM learning_events WHERE revoked=1").size)
        try { stack.pop(); org.junit.Assert.fail("discard must require a transaction") }
        catch (_: IllegalStateException) { }
        assertEquals(1, stack.count())
    }

    @Test fun capacityKeepsTheTwentyMostRecentCredentials() {
        transaction { (1..25).forEach { stack.push(entry(it)) } }
        assertEquals(UndoStack.MAX, stack.count())
        assertEquals("word25", stack.peek()?.headword)
        val bottom = transaction {
            (2..UndoStack.MAX).forEach { stack.pop() }
            stack.peek()?.headword
        }
        assertEquals("word6", bottom)
    }

    @Test fun correctingASubmittedCardMovesItsCredentialToTheTop() {
        transaction { stack.push(listOf(entry(1, "a"), entry(2, "b"))) }
        transaction { stack.push(entry(1, "a", before = snapshot(7))) }
        assertEquals(2, stack.count())
        assertEquals("a", stack.peek()?.eventKey)
        assertEquals(1, db.query("SELECT * FROM undo_stack WHERE event_key='a'").size)
    }

    @Test fun snapshotAndHeadwordSurviveARoundTrip() {
        val before = ProgressSnapshot(
            state = 2, ease = 2.5, intervalDays = 6, reps = 3, lapses = 1, dueAt = 123456L,
            lastReviewAt = 111L, lastGrade = 5, sm2State = 2, sm2IntervalDays = 6
        )
        transaction { stack.push(listOf(entry(9, "k9", before), entry(10, "k10", null))) }
        assertEquals(entry(10, "k10", null), transaction { stack.pop() })
        assertEquals(entry(9, "k9", before), transaction { stack.pop() })
        assertEquals(0, stack.count())
        assertNull(transaction { stack.pop() })
    }

    @Test fun clearOnlyWorksWithinATransactionAndEmptiesTheStack() {
        transaction { stack.push(listOf(entry(1))) }
        assertEquals(1, stack.count())
        transaction { stack.clear() }
        assertEquals(0, stack.count())
        try { stack.push(entry(2)); org.junit.Assert.fail("must require transaction") }
        catch (_: IllegalStateException) { }
        assertEquals(0, stack.count())
    }

    @Test fun legacyPreferencesStackIsDecodedRowByRow() {
        val json = """[
            {"lexicon_id":7,"bank_id":2,"log_id":5,"at":9,"headword":"alpha",
             "before":{"state":2,"ease":2.5,"interval_days":6,"reps":3,"lapses":1,"due_at":123,
                       "last_review_at":11,"last_grade":5},"event_key":"a"},
            {"lexicon_id":8,"bank_id":2,"log_id":6,"at":10,"headword":"beta","before":null,"event_key":null},
            {"broken":true}
        ]"""
        val entries = UndoStack.decodeLegacy(json)
        assertEquals(2, entries.size)
        assertEquals(ProgressSnapshot(2, 2.5, 6, 3, 1, 123L, 11L, 5, sm2State = 2, sm2IntervalDays = 6), entries[0].before)
        assertEquals("a", entries[0].eventKey)
        assertNull(entries[1].before)
        assertNull(entries[1].eventKey)
        assertEquals(0, UndoStack.decodeLegacy("{not json").size)
        assertEquals(0, UndoStack.decodeLegacy(null).size)
        assertEquals(UndoStack.MAX, UndoStack.decodeLegacy(
            (1..25).joinToString(",", "[", "]") {
                """{"lexicon_id":7,"bank_id":2,"log_id":$it,"at":$it,"headword":"word$it","before":null,"event_key":null}"""
            }).size)
    }

    @Test fun migrationV7CreatesTheStackWithoutTouchingEvents() {
        MigrationV7.CREATE_V7.forEach { db.execute(it) }
        assertEquals(0, stack.count())
        assertEquals(0, db.query("SELECT * FROM learning_events").size)
        assertEquals(1, db.query("SELECT * FROM lexicon").size)
    }
}
