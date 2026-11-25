package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

class SpellingStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: SpellingStore
    private val draft = SpellingState("session", listOf(1L to 2L), input = "one")
    private val attempt = SpellAttempt(draft.attemptKey, 1, 2, true, false, 400, 1000)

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
                    // 与 AndroidJournalDatabase 一致：rawQuery 的选择参数在设备端一律是文本，
                    // 绑成数字会让「参数与数字字面量比较」这类错误在 JVM 上测不出来。
                    args.forEachIndexed { i, value -> s.setString(i + 1, value?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate { r.metaData.getColumnName(it) to r.getObject(it) })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV10.CREATE_V10).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(2,'a','A',1),(3,'b','B',1)")
        (1..6).forEach { id ->
            db.execute("INSERT INTO lexicon(id,headword,meaning,tier) VALUES(?,?,?,?)", listOf(id, "word$id", "meaning$id", if (id == 2) 2 else 1))
        }
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(2,1,1),(2,2,2),(2,3,3),(3,3,1),(3,4,2),(2,6,4)")
        db.execute("INSERT INTO progress(lexicon_id,state,reps,due_at) VALUES(1,1,2,99),(2,2,3,199),(4,1,1,999),(6,2,4,299)")
        db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(1,3,1),(1,4,1),(1,5,1)")
        store = SpellingStore(db)
    }

    @After fun close() { connection.close() }
    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }
    private fun count(table: String) = (db.query("SELECT count(*) AS n FROM $table").single()["n"] as Number).toInt()
    private fun candidateRows(core: Boolean = false, folder: Long = -1, allBanks: Boolean = true, limit: Int = 60) =
        db.query(SpellingStore.CANDIDATES, listOf(2, if (core) 1 else 0, folder, 2, folder, folder, if (allBanks) 1 else 0, 2, limit))
    private fun candidates(core: Boolean = false, folder: Long = -1, allBanks: Boolean = true, limit: Int = 60): List<Long> =
        candidateRows(core, folder, allBanks, limit).map { (it["id"] as Number).toLong() }
    private fun dump(table: String) = JSONArray(db.query("SELECT * FROM $table").map { row ->
        JSONObject().apply { row.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }
    })

    @Test fun dailyCandidatesUseOnlyLearnedWordsInCurrentBank() {
        assertEquals(listOf(1L, 2L, 6L), candidates())
        assertEquals(listOf(1L, 6L), candidates(core = true))
        assertEquals(listOf(1L), candidates(limit = 1))
    }

    @Test fun foldersIncludeNewSharedAndOrphanWordsWithoutDuplicates() {
        assertEquals(setOf(3L, 4L, 5L), candidates(folder = 1).toSet())
        assertEquals(3, candidates(folder = 1).size)
        assertEquals(listOf(3L), candidates(folder = 1, allBanks = false))
        assertTrue(candidates(folder = 999).isEmpty())
    }

    @Test fun unpracticedThenWeakWordsComeFirst() {
        transaction {
            store.save("spell", draft, attempt)
            store.save("spell", draft, attempt.copy(key = "other", wordId = 2, correct = false))
        }
        assertEquals(listOf(6L, 2L, 1L), candidates())
        db.execute("UPDATE lexicon SET meaning='   ' WHERE id=6")
        assertEquals(listOf(2L, 1L), candidates())
    }

    @Test fun personalMeaningControlsEligibilityButSelectedContentStaysOriginal() {
        db.execute("UPDATE lexicon SET meaning='' WHERE id=6")
        db.execute("""INSERT INTO personal_word_content(lexicon_id,meaning,note,updated_at)
            VALUES(1,NULL,'note only',1),(2,'','hidden',1),(6,'personal meaning','private note',1)""")
        assertEquals(listOf(1L, 6L), candidates())
        assertEquals(listOf(1L, 6L), candidates(core = true))
        assertEquals(listOf("meaning1", ""), candidateRows().map { it["meaning"] })
        assertTrue(candidateRows().all { "note" !in it })

        db.execute("UPDATE personal_word_content SET meaning='   ' WHERE lexicon_id=6")
        assertEquals(listOf(1L), candidates())
        db.execute("UPDATE personal_word_content SET meaning=NULL WHERE lexicon_id=2")
        assertEquals(listOf(1L, 2L), candidates())
        db.execute("UPDATE personal_word_content SET meaning=NULL WHERE lexicon_id=6")
        assertEquals(listOf(1L, 2L), candidates())
    }

    @Test fun folderCandidatesUsePersonalMeaningForSharedAndOrphanWords() {
        db.execute("UPDATE lexicon SET meaning='' WHERE id IN (3,5)")
        db.execute("""INSERT INTO personal_word_content(lexicon_id,meaning,updated_at)
            VALUES(3,'shared meaning',1),(4,'',1),(5,'orphan meaning',1)""")
        assertEquals(setOf(3L, 5L), candidates(folder = 1).toSet())
        assertEquals(2, candidates(folder = 1).size)
        assertEquals(listOf(3L), candidates(folder = 1, allBanks = false))
    }

    @Test fun resultAndResumeAreAtomicAndRetryIsIdempotent() {
        val state = draft.answer("one", false, 400)
        val progress = dump("progress").toString()
        transaction { store.save("spell", state, attempt) }
        transaction { store.save("spell", state, attempt) }
        assertEquals(1, count("spell_log"))
        assertEquals(state, SpellingState.decode(db.query("SELECT state FROM study_resume WHERE scope='spell'").single()["state"] as String))
        assertEquals(progress, dump("progress").toString())
        assertEquals(0, count("review_log"))
        assertEquals(0, count("learning_events"))
    }

    @Test fun previewOnlyPersistsDraftWithoutAttemptOrLearningRecord() {
        val preview = draft.previewAnswer()
        val progress = dump("progress").toString()
        transaction { store.save("spell", preview) }
        assertEquals(preview, SpellingState.decode(db.query("SELECT state FROM study_resume WHERE scope='spell'").single()["state"] as String))
        assertEquals(0, count("spell_log"))
        assertEquals(0, count("review_log"))
        assertEquals(0, count("learning_events"))
        assertEquals(progress, dump("progress").toString())
    }

    @Test fun resumeFailureRollsBackAttemptAndPreservesOldDraft() {
        transaction { store.save("spell", draft) }
        db.execute("CREATE TRIGGER fail_resume BEFORE INSERT ON study_resume BEGIN SELECT RAISE(ABORT,'injected'); END")
        val e = assertThrows(SQLException::class.java) {
            transaction { store.save("spell", draft.answer("one", false, 400), attempt) }
        }
        assertTrue(e.message!!.contains("injected"))
        assertEquals(0, count("spell_log"))
        assertEquals(draft.encode(), db.query("SELECT state FROM study_resume WHERE scope='spell'").single()["state"])
    }

    @Test fun conflictingRetryDoesNotOverwriteSavedState() {
        transaction { store.save("spell", draft, attempt) }
        val conflicting = listOf(attempt.copy(wordId = 2), attempt.copy(bankId = 3), attempt.copy(at = 2000),
            attempt.copy(elapsedMs = 900), attempt.copy(correct = false), attempt.copy(correct = false, revealed = true))
        conflicting.forEach { changed ->
            assertThrows(IllegalStateException::class.java) { transaction { store.save("spell", draft.copy(input = "changed"), changed) } }
        }
        assertEquals(1, count("spell_log"))
        assertEquals(draft.encode(), db.query("SELECT state FROM study_resume").single()["state"])
    }

    @Test fun transactionIsRequiredAndMigrationIsRepeatable() {
        assertThrows(IllegalStateException::class.java) { store.save("s", draft, attempt) }
        MigrationV6.CREATE_V6.forEach { db.execute(it) }
        assertEquals(0, count("spell_log"))
        assertEquals(4, count("progress"))
    }

    @Test fun backupRoundTripAndRestoreRemapWordAndDeletedBank() {
        transaction {
            store.save("s", draft, attempt)
            store.save("s", draft, attempt.copy(key = "orphan", wordId = 5, bankId = -1, correct = false, revealed = true))
        }
        val backup = BackupCodec.parse(BackupCodec.build(dump("banks"), dump("lexicon"), dump("bank_words"),
            dump("progress"), dump("review_log"), JSONObject().put("spellRequireRetry", false), 55,
            folders = dump("card_folders"), folderItems = dump("folder_items"), spellLog = dump("spell_log")))
        assertEquals(2, backup.spellLog.length())
        assertFalse(backup.settings.getBoolean("spellRequireRetry"))
        db.execute("DELETE FROM spell_log")
        transaction { store.restore(backup.spellLog, mapOf(1L to 101L, 5L to 105L), mapOf(2L to 22L)) }
        transaction { store.restore(backup.spellLog, mapOf(1L to 101L, 5L to 105L), mapOf(2L to 22L)) }
        val orphan = db.query("SELECT * FROM spell_log WHERE attempt_key='orphan'").single()
        assertEquals(105L, (orphan["lexicon_id"] as Number).toLong())
        assertEquals(-1L, (orphan["bank_id"] as Number).toLong())
        assertEquals(2, count("spell_log"))
    }

    @Test fun invalidBackupSpellRecordsAreRejected() {
        val row = JSONObject().put("attempt_key", "a").put("lexicon_id", 1).put("bank_id", 2)
            .put("correct", 1).put("revealed", 0).put("elapsed_ms", 3).put("at", 4)
        fun parse(rows: JSONArray) = BackupCodec.parse(BackupCodec.build(dump("banks"), dump("lexicon"),
            dump("bank_words"), dump("progress"), dump("review_log"), JSONObject(), 55, spellLog = rows))
        assertThrows(BackupCodec.InvalidBackup::class.java) { parse(JSONArray().put(row).put(row)) }
        listOf("lexicon_id" to 999, "bank_id" to 999, "correct" to 2, "revealed" to 1, "elapsed_ms" to -1).forEach { (key, value) ->
            assertThrows(BackupCodec.InvalidBackup::class.java) { parse(JSONArray().put(JSONObject(row.toString()).put(key, value))) }
        }
        assertEquals(1, parse(JSONArray().put(row)).spellLog.length())
    }
}
