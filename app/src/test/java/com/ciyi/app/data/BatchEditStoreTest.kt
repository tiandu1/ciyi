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
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager

/**
 * 1.28.3 批量编辑与单步撤销：每类操作 apply→undoLast 往返一致；撤销只覆盖"上一次"。
 * T9（U-04/U-06）：夹具改用 [JdbcJournalDatabase]（query 全参文本绑定，与设备一致）+ 完整迁移链 DDL（V2..V15）；
 * 补 FSRS/SM-2 镜像列整行还原、跨实例/跨连接单槽持久化、validate/verb 全分支、缺 CAST 负对照。
 */
class BatchEditStoreTest {

    private lateinit var connection: Connection
    private lateinit var db: JdbcJournalDatabase
    private lateinit var store: BatchEditStore

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(connection)
        db.schema()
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
        db.tx(body)
    }

    private fun tagCount(lex: Int, tag: String): Int =
        db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", lex, tag)

    private fun folderCount(folder: Int, lex: Int): Int =
        db.int("SELECT COUNT(*) AS n FROM folder_items WHERE folder_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", folder, lex)

    private fun bankLink(lex: Int): Boolean =
        db.query("SELECT 1 AS x FROM bank_words WHERE lexicon_id=CAST(? AS INTEGER)", listOf(lex)).isNotEmpty()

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

    @Test fun resetProgressUndoRestoresFsrsAndSm2MirrorColumnsToo() {
        inTx {
            db.execute(
                "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                    "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                    "VALUES(10,2,2.75,12,3,1,999,888,5,2,4.5,5.5,7,888,2,12)"
            )
        }
        inTx { assertEquals(1, store.apply(BatchRequest(BatchKind.RESET_PROGRESS, listOf(10L)))) }
        assertTrue(db.query("SELECT 1 AS x FROM progress WHERE lexicon_id=10").isEmpty())
        inTx { store.undoLast() }
        val row = db.query("SELECT * FROM progress WHERE lexicon_id=10").single()
        assertEquals(2, (row["state"] as Number).toInt())
        assertEquals(2.75, (row["ease"] as Number).toDouble(), 1e-6)
        assertEquals(12, (row["interval_days"] as Number).toInt())
        assertEquals(3, (row["reps"] as Number).toInt())
        assertEquals(1, (row["lapses"] as Number).toInt())
        assertEquals(999L, (row["due_at"] as Number).toLong())
        assertEquals(888L, (row["last_review_at"] as Number).toLong())
        assertEquals(5, (row["last_grade"] as Number).toInt())
        assertEquals(2, (row["fsrs_state"] as Number).toInt())
        assertEquals(4.5, (row["fsrs_stability"] as Number).toDouble(), 1e-6)
        assertEquals(5.5, (row["fsrs_difficulty"] as Number).toDouble(), 1e-6)
        assertEquals(7, (row["fsrs_interval_days"] as Number).toInt())
        assertEquals(888L, (row["fsrs_last_review_at"] as Number).toLong())
        assertEquals(2, (row["sm2_state"] as Number).toInt())
        assertEquals(12, (row["sm2_interval_days"] as Number).toInt())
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

    @Test fun singleSlotIsReadableAndUndoableByAFreshStoreInstance() {
        inTx { store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L, 11L), tag = "跨实例")) }
        val fresh = BatchEditStore(db)
        assertTrue("新实例应读到上一实例写入的单槽", fresh.hasPendingUndo())
        inTx { assertEquals(2, fresh.undoLast()) }
        assertEquals(0, tagCount(10, "跨实例"))
        assertFalse(BatchEditStore(db).hasPendingUndo())
    }

    @Test fun singleSlotPersistsAcrossReopenedDatabaseConnection() {
        val file = Files.createTempFile("ciyi-batch-slot-", ".db")
        try {
            val first = DriverManager.getConnection("jdbc:sqlite:$file")
            try {
                val db1 = JdbcJournalDatabase(first)
                db1.schema()
                db1.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'a','x')")
                db1.tx { BatchEditStore(db1).apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "持久")) }
                assertTrue(BatchEditStore(db1).hasPendingUndo())
            } finally {
                first.close()
            }
            val second = DriverManager.getConnection("jdbc:sqlite:$file")
            try {
                val db2 = JdbcJournalDatabase(second)
                val reopened = BatchEditStore(db2)
                assertTrue("重新打开数据库仍能读到批量撤销单槽", reopened.hasPendingUndo())
                db2.tx { assertEquals(1, reopened.undoLast()) }
                assertFalse(BatchEditStore(db2).hasPendingUndo())
                assertEquals(0, db2.int("SELECT COUNT(*) AS n FROM word_tags"))
            } finally {
                second.close()
            }
        } finally {
            Files.deleteIfExists(file)
        }
    }

    @Test fun validateAndVerbCoverEveryBatchKind() {
        assertEquals("加标签", BatchEdit.verb(BatchKind.TAG_ADD))
        assertEquals("移标签", BatchEdit.verb(BatchKind.TAG_REMOVE))
        assertEquals("放入卡片夹", BatchEdit.verb(BatchKind.FOLDER_ADD))
        assertEquals("移出卡片夹", BatchEdit.verb(BatchKind.FOLDER_REMOVE))
        assertEquals("标记已掌握", BatchEdit.verb(BatchKind.MARK_KNOWN))
        assertEquals("重置进度", BatchEdit.verb(BatchKind.RESET_PROGRESS))
        assertEquals("从词库移出", BatchEdit.verb(BatchKind.UNLINK_BANK))

        assertNull(BatchEdit.validate(BatchRequest(BatchKind.TAG_ADD, listOf(1L), tag = "t")))
        assertEquals("缺少标签名", BatchEdit.validate(BatchRequest(BatchKind.TAG_ADD, listOf(1L), tag = "  ")))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.TAG_REMOVE, listOf(1L), tag = "t")))
        assertEquals("缺少标签名", BatchEdit.validate(BatchRequest(BatchKind.TAG_REMOVE, listOf(1L))))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.FOLDER_ADD, listOf(1L), folderId = 3)))
        assertEquals("缺少卡片夹", BatchEdit.validate(BatchRequest(BatchKind.FOLDER_ADD, listOf(1L), folderId = null)))
        assertEquals("缺少卡片夹", BatchEdit.validate(BatchRequest(BatchKind.FOLDER_ADD, listOf(1L), folderId = 0)))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.FOLDER_REMOVE, listOf(1L), folderId = 3)))
        assertEquals("缺少卡片夹", BatchEdit.validate(BatchRequest(BatchKind.FOLDER_REMOVE, listOf(1L), folderId = -1)))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.UNLINK_BANK, listOf(1L), bankId = 1)))
        assertEquals("缺少词库", BatchEdit.validate(BatchRequest(BatchKind.UNLINK_BANK, listOf(1L), bankId = null)))
        assertEquals("缺少词库", BatchEdit.validate(BatchRequest(BatchKind.UNLINK_BANK, listOf(1L), bankId = 0)))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.MARK_KNOWN, listOf(1L))))
        assertNull(BatchEdit.validate(BatchRequest(BatchKind.RESET_PROGRESS, listOf(1L))))
    }

    @Test fun textBoundFixtureRejectsMissingCastOnExpressionComparison() {
        inTx { db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'t')") }
        val casted = (db.query(
            "SELECT (COUNT(*) >= CAST(? AS INTEGER)) AS ok FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER)",
            listOf(1L, 10L)
        ).single()["ok"] as Number).toInt()
        assertEquals("CAST 后数值比较成立", 1, casted)
        val uncasted = (db.query(
            "SELECT (COUNT(*) >= ?) AS ok FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER)",
            listOf(1L, 10L)
        ).single()["ok"] as Number).toInt()
        assertEquals("query 文本绑定下表达式比较不做数值亲和，漏 CAST 必得 0", 0, uncasted)
        val bindingType = db.query("SELECT typeof(?) AS t", listOf(10L)).single()["t"]
        assertEquals("夹具复刻设备 rawQuery 的字符串绑定", "text", bindingType)
    }
}
