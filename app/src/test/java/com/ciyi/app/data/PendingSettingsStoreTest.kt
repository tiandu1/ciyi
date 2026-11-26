package com.ciyi.app.data

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class PendingSettingsStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: PendingSettingsStore

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { statement ->
                    args.forEachIndexed { index, value -> statement.setObject(index + 1, value) }
                    statement.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
                connection.prepareStatement(sql).use { statement ->
                    args.forEachIndexed { index, value -> statement.setString(index + 1, value?.toString()) }
                    statement.executeQuery().use { rows -> buildList {
                        while (rows.next()) {
                            add((1..rows.metaData.columnCount).associate {
                                rows.metaData.getColumnName(it) to rows.getObject(it)
                            })
                        }
                    } }
                }
        }
        MigrationV6.CREATE_V6.forEach(db::execute)
        store = PendingSettingsStore(db)
    }

    @After fun close() { connection.close() }

    @Test fun stageRequiresTransactionAndRollbackDiscardsIt() {
        val pending = pending("a")
        try {
            store.stage(pending)
            fail("待办只能随恢复事务写入")
        } catch (_: IllegalStateException) {
        }
        connection.autoCommit = false
        try {
            store.stage(pending)
            connection.rollback()
        } finally {
            connection.autoCommit = true
        }
        assertSame(PendingSettingsStore.Recovery.None, store.recovery(null))
    }

    @Test fun emptySettingsAndChallengeDayRoundTrip() {
        val pending = pending("empty", JSONObject(), 123L)
        transaction { store.stage(pending) }
        val recovery = store.recovery(null) as PendingSettingsStore.Recovery.Apply
        assertEquals("empty", recovery.pending.id)
        assertEquals(0, recovery.pending.settings.length())
        assertEquals(123L, recovery.pending.challengeStartDay)
        assertEquals(pending.raw, recovery.pending.raw)
    }

    @Test fun appliedTokenOnlyAcknowledgesAndNeverReplays() {
        val pending = pending("applied", JSONObject().put("showPos", false), -1L)
        transaction { store.stage(pending) }
        assertTrue(store.recovery(null) is PendingSettingsStore.Recovery.Apply)
        assertTrue(store.recovery(pending.id) is PendingSettingsStore.Recovery.Acknowledge)
        assertTrue(store.acknowledge(pending))
        assertSame(PendingSettingsStore.Recovery.None, store.recovery(pending.id))
    }

    @Test fun oldAcknowledgementCannotDeleteNewPending() {
        val old = pending("old")
        val new = pending("new", JSONObject().put("showPos", false), 88L)
        transaction { store.stage(old) }
        transaction { store.stage(new) }
        assertFalse(store.acknowledge(old))
        val recovery = store.recovery(old.id) as PendingSettingsStore.Recovery.Apply
        assertEquals("new", recovery.pending.id)
        assertTrue(store.acknowledge(recovery.pending))
    }

    @Test fun corruptPendingIsLeftUntouchedForDiagnosis() {
        val raw = "{not-json"
        db.execute(
            "INSERT INTO learning_meta(key,value) VALUES(?,?)",
            listOf(PendingSettingsStore.DB_KEY, raw)
        )
        assertSame(PendingSettingsStore.Recovery.None, store.recovery("anything"))
        assertEquals(raw, db.query(
            "SELECT value FROM learning_meta WHERE key=?",
            listOf(PendingSettingsStore.DB_KEY)
        ).single()["value"])
    }

    @Test fun createCopiesSettingsAndDecodeRejectsTrailingContent() {
        val settings = JSONObject().put("showPos", false)
        val pending = pending("copy", settings, -1L)
        settings.put("showPos", true)
        val decoded = PendingImportedSettings.decode(pending.raw)!!
        assertFalse(decoded.settings.getBoolean("showPos"))
        assertNull(PendingImportedSettings.decode(pending.raw + " trailing"))
        assertNull(PendingImportedSettings.decode("{\"id\":\"x\",\"settings\":{},\"challengeStartDay\":1.5}"))
    }

    @Test fun failedCommitRestoresWholeSnapshotEvenWhenMemoryWasChanged() {
        val previous = PendingSettingsCommit.Snapshot(
            Settings(showPos = false, algoMode = AlgoMode.SM2), "old", 12L
        )
        var current = previous
        var rollbacks = 0
        val applied = PendingSettingsCommit.apply(
            previous = previous,
            commit = {
                current = PendingSettingsCommit.Snapshot(
                    Settings(showPos = true, algoMode = AlgoMode.FSRS), "new", 34L
                )
                false
            },
            rollback = { current = it; rollbacks++ }
        )
        assertFalse(applied)
        assertEquals(previous, current)
        assertEquals(1, rollbacks)
    }

    @Test fun failedCommitRemovesTokenWhenThereWasNoPreviousOne() {
        val previous = PendingSettingsCommit.Snapshot(Settings(), null, -1L)
        var current = previous.copy(appliedId = "new")
        assertFalse(PendingSettingsCommit.apply(previous, { false }, { current = it }))
        assertNull(current.appliedId)
    }

    @Test fun successfulCommitDoesNotRollback() {
        var rollbacks = 0
        val previous = PendingSettingsCommit.Snapshot(Settings(), "old", 12L)
        assertTrue(PendingSettingsCommit.apply(previous, { true }, { rollbacks++ }))
        assertEquals(0, rollbacks)
    }

    private fun pending(id: String, settings: JSONObject = JSONObject(), day: Long = -1L) =
        PendingImportedSettings.create(id, settings, day)

    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (error: Exception) { connection.rollback(); throw error }
        finally { connection.autoCommit = true }
    }
}
