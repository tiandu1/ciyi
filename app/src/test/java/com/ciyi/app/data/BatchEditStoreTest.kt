package com.ciyi.app.data

import com.ciyi.app.core.BatchEdit
import com.ciyi.app.core.BatchKind
import com.ciyi.app.core.BatchRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * 1.28.3 批量编辑与单步撤销：每类操作 apply→undoLast 往返一致；撤销只覆盖"上一次"。
 */
class BatchEditStoreTest {

    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: BatchEditStore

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
                    args.forEachIndexed { i, v -> s.setObject(i + 1, v) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV15.CREATE_V15)
            .forEach { db.execute(it) }
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'a','x')")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(11,'b','y')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,7)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,11,8)")
        db.execute("INSERT INTO card_folders(id,name,created_at) VALUES(3,'夹A',1000)")
        store = BatchEditStore(db)
    }

    @After fun tearDown() { connection.close() }

    /** 事务内执行 body 并提交（apply/undo 要求 inTransaction=true）。 */
    private fun inTx(body: () -> Unit) {
        connection.autoCommit = false
        try { body(); connection.commit() } catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }

    private fun tagCount(lex: Int, tag: String): Int =
        db.query("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=? AND tag=?", listOf(lex, tag))
            .single().let { (it["n"] as Number).toInt() }

    private fun folderCount(folder: Int, lex: Int): Int =
        db.query("SELECT COUNT(*) AS n FROM folder_items WHERE folder_id=? AND lexicon_id=?", listOf(folder, lex))
            .single().let { (it["n"] as Number).toInt() }

    private fun bankLink(lex: Int): Boolean =
        db.query("SELECT 1 AS x FROM bank_words WHERE lexicon_id=?", listOf(lex)).isNotEmpty()

    @Test fun tagAddThenUndoRemovesOnlyNewlyAdded() {
        inTx { db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'t')") } // 10 已有
        assertFalse(store.hasPendingUndo())
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L, 11L), tag = "t"))) }
        assertEquals(1, tagCount(10, "t")); assertEquals(1, tagCount(11, "t"))
        assertTrue(store.hasPendingUndo())
        inTx { assertEquals(1, store.undoLast()) }
        assertEquals(1, tagCount(10, "t")) // 原有标签保留
        assertEquals(0, tagCount(11, "t")) // 新增的被撤销
        assertFalse(store.hasPendingUndo())
    }

    @Test fun tagRemoveThenUndoRestores() {
        inTx {
            db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'r')")
            // 11 没有 'r'
        }
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.TAG_REMOVE, listOf(10L, 11L), tag = "r"))) }
        assertEquals(0, tagCount(10, "r"))
        inTx { store.undoLast() }
        assertEquals(1, tagCount(10, "r"))
    }

    @Test fun folderAddRemoveRoundTripPreservesCreatedAt() {
        inTx { db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(3,11,555)") }
        // 移除：11 被删（had=true, createdAt=555），10 本来不在
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.FOLDER_REMOVE, listOf(10L, 11L), folderId = 3))) }
        assertEquals(0, folderCount(3, 11))
        inTx { store.undoLast() }
        assertEquals(1, folderCount(3, 11))
        val createdAt = db.query("SELECT created_at FROM folder_items WHERE folder_id=3 AND lexicon_id=11").single()["created_at"]
        assertEquals(555L, (createdAt as Number).toLong())
    }

    @Test fun unlinkBankThenUndoRestoresOrd() {
        inTx { assertEquals(2, store.apply(BatchRequest(BatchKind.UNLINK_BANK, listOf(10L, 11L), bankId = 1))) }
        assertFalse(bankLink(10)); assertFalse(bankLink(11))
        inTx { assertEquals(2, store.undoLast()) }
        assertTrue(bankLink(10)); assertTrue(bankLink(11))
        val ord = db.query("SELECT ord FROM bank_words WHERE lexicon_id=10").single()["ord"]
        assertEquals(7, (ord as Number).toInt())
    }

    @Test fun resetProgressUndoRestoresFullRow() {
        inTx { db.execute("INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(10,2,2.75,12,3,1,999)") }
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.RESET_PROGRESS, listOf(10L)))) }
        assertTrue(db.query("SELECT 1 AS x FROM progress WHERE lexicon_id=10").isEmpty())
        inTx { store.undoLast() }
        val row = db.query("SELECT * FROM progress WHERE lexicon_id=10").single()
        assertEquals(2.75, (row["ease"] as Number).toDouble(), 1e-6)
        assertEquals(12, (row["interval_days"] as Number).toInt())
        assertEquals(999L, (row["due_at"] as Number).toLong())
    }

    @Test fun markKnownCreatesThenUndoDeletes() {
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.MARK_KNOWN, listOf(10L)))) }
        val row = db.query("SELECT * FROM progress WHERE lexicon_id=10").single()
        assertEquals(BatchEdit.MARK_KNOWN_INTERVAL_DAYS, (row["interval_days"] as Number).toInt())
        assertTrue((row["due_at"] as Number).toLong() > System.currentTimeMillis())
        inTx { store.undoLast() }
        assertTrue(db.query("SELECT 1 AS x FROM progress WHERE lexicon_id=10").isEmpty())
    }

    @Test fun markKnownOnExistingUpdatesAndUndoRestoresPriorInterval() {
        inTx { db.execute("INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(10,2,2.5,6,1,0,123)") }
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.MARK_KNOWN, listOf(10L)))) }
        assertEquals(BatchEdit.MARK_KNOWN_INTERVAL_DAYS, (db.query("SELECT interval_days FROM progress WHERE lexicon_id=10").single()["interval_days"] as Number).toInt())
        inTx { store.undoLast() }
        assertEquals(6, (db.query("SELECT interval_days FROM progress WHERE lexicon_id=10").single()["interval_days"] as Number).toInt())
        assertEquals(123L, (db.query("SELECT due_at FROM progress WHERE lexicon_id=10").single()["due_at"] as Number).toLong())
    }

    @Test fun secondBatchOverwritesSingleUndoSlot() {
        inTx { store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "x")) }
        inTx { store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "y")) }
        // 撤销只回退最后一批（y），x 留下的标签不在本快照内
        inTx { store.undoLast() }
        assertEquals(1, tagCount(10, "x"))
        assertEquals(0, tagCount(10, "y"))
    }

    @Test fun emptySelectionAndBlankTagAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            inTx { store.apply(BatchRequest(BatchKind.TAG_ADD, emptyList(), tag = "z")) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            inTx { store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "   ")) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            inTx { store.apply(BatchRequest(BatchKind.FOLDER_ADD, listOf(10L), folderId = null)) }
        }
    }

    @Test fun undoLastReturnsNullWhenNothingPending() {
        inTx { assertNull(store.undoLast()) }
    }
}
