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

class PersonalContentStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: PersonalContentStore
    private lateinit var originals: Map<String, List<Map<String, Any?>>>
    private val queryBindCounts = mutableListOf<Int>()
    private val originalTables = listOf("banks", "lexicon", "bank_words", "progress", "review_log",
        "learning_events", "spell_log", "learning_meta", "study_resume", "undo_stack", "streak_makeups")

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
                    queryBindCounts.add(args.size)
                    check(args.size <= 999)
                    // Android rawQuery binds selection arguments as strings.
                    args.forEachIndexed { i, value -> s.setString(i + 1, value?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate {
                            r.metaData.getColumnName(it) to r.getObject(it)
                        })
                    } }
                }
        }
        db.execute("PRAGMA foreign_keys=ON")
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 + MigrationV8.CREATE_V8 + MigrationV9.CREATE_V9)
            .forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(1,'a','A',1),(2,'b','B',2)")
        db.execute("INSERT INTO lexicon(id,headword,meaning,example,example_zh,mnemonic) " +
            "VALUES(1,'abandon','original meaning','original example','原例句','original mnemonic')," +
            "(2,'ability','能力','','',''),(3,'absent','缺席','','','')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,1,1),(2,1,1),(1,2,2),(2,3,2)")
        db.execute("INSERT INTO progress(lexicon_id,state,reps,due_at,fsrs_stability,sm2_state) VALUES(1,2,8,123,4.5,2)")
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(1,1,1,5,100)")
        db.execute("INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
            "before_json,after_json,duration_ms) VALUES('event',1,1,'REVIEW',5,100,0,1,'null','null',12000)")
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('spell',1,2,1,0,900,101)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        db.execute("INSERT INTO study_resume(scope,state) VALUES('learn','original draft')")
        originals = originalTables.associateWith { db.query("SELECT * FROM $it") }
        transaction { MigrationV10.CREATE_V10.forEach { db.execute(it) } }
        store = PersonalContentStore(db)
    }

    @After fun close() { connection.close() }

    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }

    private fun row(id: Long, content: PersonalWordContent, at: Long = 1): JSONObject =
        PersonalContentCodec.encode(id, content, at)

    private fun record(id: Long) = db.query("SELECT * FROM personal_word_content WHERE lexicon_id=?", listOf(id)).single()
    private fun count() = (db.query("SELECT count(*) AS n FROM personal_word_content").single()["n"] as Number).toInt()
    private fun timestamp(id: Long) = (record(id)["updated_at"] as Number).toLong()
    private fun lexicon(vararg words: Pair<Long, String>) = JSONArray().apply {
        words.forEach { (id, headword) -> put(JSONObject().put("id", id).put("headword", headword)) }
    }
    private fun assertOriginalsUnchanged() {
        originalTables.forEach { assertEquals(it, originals.getValue(it), db.query("SELECT * FROM $it")) }
    }
    private fun dump(table: String) = JSONArray(db.query("SELECT * FROM $table").map { values ->
        JSONObject().apply { values.forEach { (key, value) -> put(key, value ?: JSONObject.NULL) } }
    })

    @Test fun migrationIsAdditiveRepeatableAndKeepsOriginalsAndProgress() {
        assertOriginalsUnchanged()
        assertEquals(0, count())
        val content = PersonalWordContent("personal", "", null, "hint", "note")
        transaction { store.save(1, content, 10) }
        MigrationV10.CREATE_V10.forEach { db.execute(it) }
        assertEquals(content, store.get(1))
        assertEquals(1, count())
        assertOriginalsUnchanged()
    }

    @Test fun migrationDefaultsAndForeignKeyCascadeAreCorrect() {
        db.execute("INSERT INTO personal_word_content(lexicon_id,updated_at) VALUES(1,1)")
        assertEquals(PersonalWordContent(), store.get(1))
        assertThrows(SQLException::class.java) {
            db.execute("INSERT INTO personal_word_content(lexicon_id,updated_at) VALUES(999,1)")
        }
        db.execute("DELETE FROM lexicon WHERE id=1")
        assertNull(store.get(1))
        assertEquals(0, count())
    }

    @Test fun savesNullAndEmptySeparatelyAndSharesOneRecordAcrossBanks() {
        assertNull(store.get(1))
        val first = PersonalWordContent(null, "", "例句", "", "  personal note\n")
        transaction { store.save(1, first, 10) }
        assertEquals(first, store.get(1))
        assertNull(record(1)["meaning"])
        assertEquals("", record(1)["example"])
        val linked = db.query("SELECT p.* FROM bank_words b JOIN personal_word_content p ON p.lexicon_id=b.lexicon_id WHERE b.lexicon_id=1")
        assertEquals(2, linked.size)
        assertEquals(linked[0], linked[1])
        val changed = first.copy(meaning = "", example = null)
        transaction { store.save(1, changed, 20) }
        assertEquals(changed, store.get(1))
        assertEquals(20L, timestamp(1))
        assertEquals(1, count())
        assertOriginalsUnchanged()
    }

    @Test fun getManyBatchesDeduplicatesAndOmitsAbsentRows() {
        val ids = (1L..1205L).toList()
        val savedIds = listOf(1L, 500L, 501L, 1001L, 1205L)
        transaction {
            (4L..1205L).forEach { id ->
                db.execute("INSERT INTO lexicon(id,headword) VALUES(?,?)", listOf(id, "word$id"))
            }
            savedIds.forEach { store.save(it, PersonalWordContent(note = "note$it"), it) }
        }
        queryBindCounts.clear()
        val found = store.getMany(ids + ids)
        assertEquals(savedIds.toSet(), found.keys)
        savedIds.forEach { assertEquals("note$it", found.getValue(it).note) }
        assertEquals(listOf(500, 500, 205), queryBindCounts)
        queryBindCounts.clear()
        assertTrue(store.getMany(emptyList()).isEmpty())
        assertTrue(queryBindCounts.isEmpty())
    }

    @Test fun allEmptyRecordIsAnExplicitRevertAndOldMergeCannotResurrectIt() {
        val old = PersonalWordContent(meaning = "old override")
        transaction { store.save(1, old, 10); store.save(1, PersonalWordContent(), 20) }
        assertEquals(PersonalWordContent(), store.get(1))
        assertEquals(mapOf(1L to PersonalWordContent()), store.getMany(listOf(1, 2)))
        val rows = JSONArray().put(row(101, old, 10))
        val conflict = store.conflicts(rows, lexicon(101L to "ABANDON")).single()
        assertEquals(PersonalWordContent(), conflict.local)
        assertThrows(IllegalStateException::class.java) { transaction { store.restore(rows, mapOf(101L to 1L)) } }
        transaction { store.restore(rows, mapOf(101L to 1L), mapOf(101L to PersonalContentChoice(conflict.local, old, false))) }
        assertEquals(PersonalWordContent(), store.get(1))
        assertEquals(20L, timestamp(1))
        assertEquals(1, count())
    }

    @Test fun saveAndRestoreRequireTransactions() {
        assertThrows(IllegalStateException::class.java) { store.save(1, PersonalWordContent(), 1) }
        assertThrows(IllegalStateException::class.java) { store.restore(JSONArray(), emptyMap()) }
        assertEquals(0, count())
    }

    @Test fun saveRejectsOversizedFieldsBadIdsAndTimesWithoutTruncation() {
        val boundary = "x".repeat(PersonalWordContent.MAX_TEXT_LENGTH)
        val content = PersonalWordContent(boundary, boundary, boundary, boundary, boundary)
        transaction { store.save(1, content, 0) }
        assertEquals(content, store.get(1))
        val oversized = boundary + "x"
        listOf(content.copy(meaning = oversized), content.copy(example = oversized), content.copy(exampleZh = oversized),
            content.copy(mnemonic = oversized), content.copy(note = oversized)).forEach { invalid ->
            assertThrows(IllegalArgumentException::class.java) { transaction { store.save(1, invalid, 1) } }
        }
        listOf(0L, -1L, 999L).forEach { id ->
            assertThrows(IllegalArgumentException::class.java) { transaction { store.save(id, content, 1) } }
        }
        assertThrows(IllegalArgumentException::class.java) { transaction { store.save(1, content, -1) } }
        assertEquals(content, store.get(1))
        assertEquals(0L, timestamp(1))
        assertOriginalsUnchanged()
    }

    @Test fun conflictPreviewMatchesHeadwordNotSourceIdAndIgnoresTimestamps() {
        val local = PersonalWordContent(meaning = "mine", note = "local note")
        val incoming = PersonalWordContent(meaning = "theirs")
        transaction { store.save(2, local, 100) }
        val rows = JSONArray().put(row(1, incoming, 1)).put(row(22, incoming)).put(row(33, incoming))
        val lex = lexicon(1L to "ABILITY", 22L to "abandon", 33L to "brand-new")
        assertEquals(listOf(PersonalContentConflict(1, "ABILITY", local, incoming)), store.conflicts(rows, lex))
        assertTrue(store.conflicts(JSONArray().put(row(1, local, 999)), lex).isEmpty())
        assertTrue(store.conflicts(JSONArray(), lex).isEmpty())
        assertEquals(100L, timestamp(2))
        assertEquals(1, count())
    }

    @Test fun remappedRestoreInsertsEmptyRowsAndRepeatedIdenticalMergeIsANoOp() {
        val content = PersonalWordContent("", null, "translation", "", "note")
        val rows = JSONArray().put(row(101, content, 123)).put(row(102, PersonalWordContent(), 0))
        val mapping = mapOf(101L to 2L, 102L to 3L)
        transaction { store.restore(rows, mapping) }
        val before = dump("personal_word_content").toString()
        transaction { store.restore(rows, mapping) }
        // Equal content with a different incoming timestamp also preserves the whole local row.
        transaction { store.restore(JSONArray().put(row(101, content, 999)), mapping) }
        assertEquals(before, dump("personal_word_content").toString())
        assertEquals(content, store.get(2))
        assertEquals(PersonalWordContent(), store.get(3))
        assertNull(store.get(1))
        assertEquals(2, count())
        assertOriginalsUnchanged()
    }

    @Test fun localChoicePreservesWholeRecordAndIncomingChoiceUsesIncomingTimestamp() {
        val local = PersonalWordContent("mine", "local example", "local translation", "local hint", "local note")
        val incoming = PersonalWordContent(null, "", null, "incoming hint", "")
        transaction { store.save(1, local, 100) }
        val before = record(1)
        val rows = JSONArray().put(row(101, incoming, 1))
        val mapping = mapOf(101L to 1L)
        transaction { store.restore(rows, mapping, mapOf(101L to PersonalContentChoice(local, incoming, false))) }
        assertEquals(before, record(1))
        transaction { store.restore(rows, mapping, mapOf(101L to PersonalContentChoice(local, incoming, true))) }
        assertEquals(incoming, store.get(1))
        assertEquals(1L, timestamp(1))
        transaction { store.restore(rows, mapping) }
        assertEquals(1L, timestamp(1))
        assertOriginalsUnchanged()
    }

    @Test fun allConflictsAreCheckedBeforeAnyInserts() {
        val local = PersonalWordContent(note = "mine")
        val incoming = PersonalWordContent(note = "theirs")
        transaction { store.save(1, local, 100) }
        val rows = JSONArray().put(row(102, incoming)).put(row(101, incoming))
        transaction {
            assertThrows(IllegalStateException::class.java) { store.restore(rows, mapOf(101L to 1L, 102L to 2L)) }
            assertNull(store.get(2))
            assertEquals(local, store.get(1))
        }
        assertEquals(1, count())
    }

    @Test fun choicesAreSourceKeyedAndRejectChangedLocalOrIncomingContent() {
        val local = PersonalWordContent(note = "mine")
        val incoming = PersonalWordContent(note = "theirs")
        val changed = local.copy(meaning = "edited since preview")
        val choice = PersonalContentChoice(local, incoming, true)
        val rows = JSONArray().put(row(101, incoming))
        val mapping = mapOf(101L to 1L)
        transaction { store.save(1, local, 100) }
        assertThrows(IllegalStateException::class.java) {
            transaction { store.restore(rows, mapping, mapOf(1L to choice)) }
        }
        transaction { store.save(1, changed, 200) }
        assertThrows(IllegalStateException::class.java) {
            transaction { store.restore(rows, mapping, mapOf(101L to choice)) }
        }
        assertEquals(changed, store.get(1))
        transaction { store.save(1, local, 300) }
        assertThrows(IllegalStateException::class.java) {
            transaction { store.restore(JSONArray().put(row(101, incoming.copy(note = "changed"))), mapping, mapOf(101L to choice)) }
        }
        // Timestamp-only changes do not invalidate an otherwise matching choice.
        transaction { store.restore(rows, mapping, mapOf(101L to choice)) }
        assertEquals(incoming, store.get(1))
    }

    @Test fun staleChoiceRejectsDeletedOrNowEqualLocalContentBeforeAnyWrites() {
        val local = PersonalWordContent(note = "mine")
        val incoming = PersonalWordContent(note = "theirs")
        val rows = JSONArray().put(row(102, incoming)).put(row(101, incoming))
        val mapping = mapOf(101L to 1L, 102L to 2L)
        val choices = mapOf(101L to PersonalContentChoice(local, incoming, false))
        transaction { store.save(1, local, 100) }
        db.execute("DELETE FROM personal_word_content WHERE lexicon_id=1")
        transaction {
            assertThrows(IllegalStateException::class.java) { store.restore(rows, mapping, choices) }
            assertNull(store.get(1))
            assertNull(store.get(2))
        }
        transaction { store.save(1, incoming, 200) }
        transaction {
            assertThrows(IllegalStateException::class.java) { store.restore(rows, mapping, choices) }
            assertEquals(incoming, store.get(1))
            assertEquals(200L, timestamp(1))
            assertNull(store.get(2))
        }
    }

    @Test fun malformedRowsAndMappingsAreRejectedBeforeWrites() {
        val valid = row(101, PersonalWordContent(note = "valid"))
        val invalidRows = listOf(
            JSONArray().put(valid).put(valid),
            JSONArray().put(valid).put(row(102, PersonalWordContent()).put("note", JSONObject.NULL)),
            JSONArray().put(valid).put(row(102, PersonalWordContent()).put("updated_at", 1.5)),
            JSONArray().put(valid).put(row(102, PersonalWordContent()).put("meaning", "x".repeat(20_001))),
            JSONArray().put(valid).put(row(102, PersonalWordContent()).put("lexicon_id", 0))
        )
        invalidRows.forEach { rows ->
            assertThrows(IllegalArgumentException::class.java) {
                transaction { store.restore(rows, mapOf(101L to 1L, 102L to 2L)) }
            }
            assertEquals(0, count())
        }
        val rows = JSONArray().put(valid).put(row(102, PersonalWordContent()))
        listOf(mapOf(101L to 1L), mapOf(101L to 1L, 102L to 0L), mapOf(101L to 1L, 102L to 999L),
            mapOf(101L to 1L, 102L to 1L)).forEach { mapping ->
            assertThrows(IllegalArgumentException::class.java) { transaction { store.restore(rows, mapping) } }
            assertEquals(0, count())
        }
        assertOriginalsUnchanged()
    }

    @Test fun laterWriteFailureRollsBackEarlierIncomingOverwrite() {
        val local = PersonalWordContent(note = "mine")
        val incoming = PersonalWordContent(note = "theirs")
        transaction { store.save(1, local, 100) }
        val before = record(1)
        db.execute("CREATE TRIGGER fail_personal BEFORE INSERT ON personal_word_content " +
            "WHEN NEW.lexicon_id=2 BEGIN SELECT RAISE(ABORT,'injected'); END")
        val rows = JSONArray().put(row(101, incoming, 1)).put(row(102, PersonalWordContent(), 2))
        assertThrows(SQLException::class.java) {
            transaction { store.restore(rows, mapOf(101L to 1L, 102L to 2L),
                mapOf(101L to PersonalContentChoice(local, incoming, true))) }
        }
        assertEquals(before, record(1))
        assertNull(store.get(2))
        assertOriginalsUnchanged()
    }

    @Test fun callerRollbackUndoesSaveAndBackupMergeRoundTripsWithoutOriginalChanges() {
        val content = PersonalWordContent(meaning = "", note = "backup note")
        assertThrows(IllegalStateException::class.java) {
            transaction { store.save(1, content, 10); error("cancel") }
        }
        assertNull(store.get(1))
        transaction { store.save(1, content, 20); store.save(2, PersonalWordContent(), 30) }
        val backup = BackupCodec.parse(BackupCodec.build(dump("banks"), dump("lexicon"), dump("bank_words"),
            dump("progress"), dump("review_log"), JSONObject().put("showPersonalNote", false), 100,
            personalContent = dump("personal_word_content")))
        assertFalse(backup.settings.getBoolean("showPersonalNote"))
        db.execute("DELETE FROM personal_word_content")
        transaction { store.restore(backup.personalContent, mapOf(1L to 3L, 2L to 2L)) }
        transaction { store.restore(backup.personalContent, mapOf(1L to 3L, 2L to 2L)) }
        assertEquals(content, store.get(3))
        assertEquals(PersonalWordContent(), store.get(2))
        assertEquals(20L, timestamp(3))
        assertEquals(30L, timestamp(2))
        assertNull(store.get(1))
        assertOriginalsUnchanged()
    }
}
