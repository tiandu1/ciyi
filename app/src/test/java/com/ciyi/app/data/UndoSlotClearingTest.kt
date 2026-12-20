package com.ciyi.app.data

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
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager

/**
 * K-02（DF-02）：恢复/重置/删除词库统一清空两类撤销凭据——评分撤销栈与批量单步撤销槽。
 */
class UndoSlotClearingTest {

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
                    args.forEachIndexed { i, v -> s.setString(i + 1, v?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 + MigrationV15.CREATE_V15)
            .forEach { db.execute(it) }
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'a','x')")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(11,'b','y')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,7)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,11,8)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        store = BatchEditStore(db)
    }

    @After fun tearDown() { connection.close() }

    private fun <T> inTx(body: () -> T): T {
        connection.autoCommit = false
        try { return body().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }

    private fun markEntry() = UndoEntry(10, 1, 100, 1000, "a", null, "k1")

    private fun algorithmMeta(): String? =
        db.query("SELECT value FROM learning_meta WHERE key='algorithm'").singleOrNull()?.get("value") as String?

    @Test fun clearUndoHistoryClearsMarkStackAndBatchSlot() {
        inTx {
            UndoStack(db).push(markEntry())
            store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L, 11L), tag = "t"))
        }
        assertEquals(1, UndoStack(db).count())
        assertTrue(store.hasPendingUndo())
        inTx { clearUndoHistory(db) }
        assertEquals(0, UndoStack(db).count())
        assertFalse(store.hasPendingUndo())
        inTx { assertNull(store.undoLast()) }
        assertEquals("其它 learning_meta 键保留", "SM2", algorithmMeta())
    }

    @Test fun clearSlotOnlyClearsBatchSlotAndKeepsMarkStackAndOtherMeta() {
        inTx {
            UndoStack(db).push(markEntry())
            store.apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "t"))
        }
        inTx { store.clearSlot() }
        assertFalse(store.hasPendingUndo())
        assertEquals(1, UndoStack(db).count())
        assertEquals("SM2", algorithmMeta())
    }

    @Test fun clearSlotRequiresTransaction() {
        assertThrows(IllegalStateException::class.java) { store.clearSlot() }
    }

    @Test fun destructiveSitesRouteThroughClearUndoHistory() {
        val repository = source("src/main/java/com/ciyi/app/data/WordRepository.kt")
        listOf("resetBankProgress", "deleteBank").forEach { name ->
            val body = functionBody(repository, name)
            assertTrue(name, body.contains("clearUndoHistory(AndroidJournalDatabase(db))"))
            assertFalse(name, body.contains("undo(db).clear()"))
        }
        // T9：restore 编排本体挪进 RestoreRunner（接收 JournalDatabase），清栈调用随行。
        assertTrue("restore 委托 RestoreRunner", functionBody(repository, "restore").contains("RestoreRunner("))
        val runner = source("src/main/java/com/ciyi/app/data/RestoreRunner.kt")
        val execute = runner.substringAfter("fun execute(").substringBefore("private fun insertIgnore(")
        assertTrue("restore 路径清两类撤销凭据", execute.contains("clearUndoHistory(db)"))
        assertFalse(execute.contains("undo(db).clear()"))
        assertFalse("不得再出现裸 undo(db).clear()", repository.contains("undo(db).clear()"))
        assertFalse(runner.contains("undo(db).clear()"))
    }

    @Test fun viewModelClearsBatchUndoHintOnDestructivePaths() {
        val viewModel = source("src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        listOf("synchronizeRestoredUi", "deleteBank", "resetCurrentBank").forEach { name ->
            assertTrue(name, functionBody(viewModel, name).contains("batchUndoHint = null"))
        }
    }

    private fun functionBody(source: String, name: String): String {
        val start = source.indexOf("fun $name(")
        assertTrue("missing function $name", start >= 0)
        val next = Regex("\n    (?:private |internal |public )?(?:suspend )?fun ")
            .find(source, start + 1)?.range?.first ?: source.length
        return source.substring(start, next)
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
