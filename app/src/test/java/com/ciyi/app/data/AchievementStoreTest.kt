package com.ciyi.app.data

import com.ciyi.app.core.AchievementSource
import com.ciyi.app.core.AchievementUnlock
import org.json.JSONArray
import org.json.JSONObject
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
import java.sql.SQLException
import java.time.Instant

class AchievementStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: AchievementStore
    private val dayOne = Instant.parse("2026-01-01T12:00:00Z").toEpochMilli()
    private val dayMillis = 86_400_000L
    private val now = dayOne + 10 * dayMillis
    private val originalTables = listOf("banks", "lexicon", "bank_words", "progress", "review_log",
        "learning_events", "spell_log", "learning_meta", "study_resume", "undo_stack", "streak_makeups",
        "card_folders", "folder_items", "personal_word_content")

    @Before fun setup() {
        Class.forName("org.sqlite.JDBC")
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
                        while (rows.next()) add((1..rows.metaData.columnCount).associate {
                            rows.metaData.getColumnName(it) to rows.getObject(it)
                        })
                    } }
                }
        }
        db.execute("PRAGMA foreign_keys=ON")
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5 +
            MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 + MigrationV8.CREATE_V8 + MigrationV9.CREATE_V9 +
            MigrationV10.CREATE_V10).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,builtin,created_at) VALUES(1,'cet4','四级',1,1)")
        (1L..6L).forEach { id ->
            db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(?,?,?)", listOf(id, "word$id", "meaning$id"))
        }
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,1,1)")
        MigrationV11.CREATE_V11.forEach { db.execute(it) }
        MigrationV12.CREATE_V12.forEach { db.execute(it) }
        store = AchievementStore(db)
    }

    @After fun close() { connection.close() }

    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }

    private fun practice(key: String, wordId: Long, at: Long, revoked: Int = 0) {
        db.execute("INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
            "before_json,after_json,revoked) VALUES(?,?,1,'PRACTICE',5,?,0,NULL,'null','null',?)",
            listOf(key, wordId, at, revoked))
    }

    private fun review(id: Long, wordId: Long, at: Long, revoked: Int = 0) {
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(?,?,1,5,?)",
            listOf(id, wordId, at))
        db.execute("INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
            "before_json,after_json,revoked) VALUES(?,?,1,'REVIEW',5,?,0,?,'null','null',?)",
            listOf("review-$id", wordId, at, id, revoked))
    }

    private fun spell(key: String, wordId: Long, at: Long, correct: Int) {
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES(?,?,1,?,0,100,?)", listOf(key, wordId, correct, at))
    }

    private fun row(id: String, at: Long, source: AchievementSource) =
        AchievementCodec.encode(AchievementUnlock(id, at, source))

    private fun rows(vararg unlocks: AchievementUnlock) = JSONArray().apply {
        unlocks.forEach { put(AchievementCodec.encode(it)) }
    }

    private fun dump(table: String) = db.query("SELECT * FROM $table")

    @Test fun migrationIsAdditiveRepeatableAndKeepsOriginalTables() {
        val originals = originalTables.associateWith { dump(it) }
        MigrationV11.CREATE_V11.forEach { db.execute(it) }
        MigrationV11.CREATE_V11.forEach { db.execute(it) }
        originals.forEach { (table, expected) -> assertEquals(table, expected, dump(table)) }
        assertTrue(store.unlocks().isEmpty())
    }

    @Test fun factsUseLifetimeUnionConsecutiveDaysAttemptsLegacyFallbackAndFutureBounds() {
        practice("p1", 1, dayOne)
        practice("p2", 1, dayOne)
        practice("p3", 2, dayOne + dayMillis)
        practice("p4", 3, dayOne + 3 * dayMillis)
        practice("future", 4, now + dayMillis)
        practice("revoked", 5, dayOne + dayMillis, revoked = 1)
        review(1, 1, dayOne + dayMillis)
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(2,4,1,5,?)",
            listOf(dayOne + 2 * dayMillis))
        review(3, 3, dayOne + dayMillis, revoked = 1)
        spell("right", 1, dayOne, 1)
        spell("wrong", 2, dayOne, 0)
        spell("future-right", 3, now + dayMillis, 1)
        db.execute("INSERT INTO progress(lexicon_id,state,interval_days) VALUES(1,2,21),(2,2,20),(3,0,50)")

        val facts = store.facts(boundaryHour = 0, now = now)
        assertEquals(4, facts.lifetimeWords)
        assertEquals(4, facts.longestLearningStreak)
        assertEquals(2, facts.reviewAttempts)
        assertEquals(4, facts.practiceAttempts)
        assertEquals(1, facts.spellingCorrect)
        assertEquals(1, facts.masteredWords)
        assertFalse(facts.challengeMet)
    }

    @Test fun projectionIsIdempotentAndUnlockSurvivesRevokedOrDeletedFacts() {
        practice("p1", 1, dayOne)
        val first = transaction { store.project(0, now, false) }.single { it.definition.id == "words.first" }
        assertEquals(AchievementUnlock("words.first", now, AchievementSource.LEARNING_HISTORY), first.unlock)
        val repeated = transaction { store.project(0, now + dayMillis, false) }
            .single { it.definition.id == "words.first" }
        assertEquals(first.unlock, repeated.unlock)
        db.execute("DELETE FROM learning_events")
        val decreased = transaction { store.project(0, now + 2 * dayMillis, false) }
            .single { it.definition.id == "words.first" }
        assertEquals(0, decreased.current)
        assertEquals(first.unlock, decreased.unlock)
        val challenge = transaction { store.project(0, now + 3 * dayMillis, true) }
            .single { it.definition.id == "challenge.first" }
        assertEquals(AchievementUnlock("challenge.first", now + 3 * dayMillis,
            AchievementSource.PERSONAL_CHALLENGE), challenge.unlock)
    }

    @Test fun mergeKeepsEarliestTimeAndLocalSourceOnSameTimeTie() {
        val local = AchievementUnlock("words.first", 100L, AchievementSource.LEARNING_HISTORY)
        transaction { store.restore(rows(local), replace = true) }
        transaction { store.restore(rows(local.copy(unlockedAt = 200L,
            source = AchievementSource.PERSONAL_CHALLENGE)), replace = false) }
        assertEquals(local, store.unlocks()["words.first"])
        transaction { store.restore(rows(local.copy(source = AchievementSource.PERSONAL_CHALLENGE)), replace = false) }
        assertEquals(local, store.unlocks()["words.first"])
        val earlier = local.copy(unlockedAt = 50L, source = AchievementSource.PERSONAL_CHALLENGE)
        val future = AchievementUnlock("future.badge", 25L, AchievementSource.LEARNING_HISTORY)
        transaction { store.restore(rows(earlier, future), replace = false) }
        assertEquals(earlier, store.unlocks()["words.first"])
        assertEquals(future, store.unlocks()["future.badge"])
        val before = dump("achievement_unlocks")
        transaction { store.restore(rows(earlier, future), replace = false) }
        assertEquals(before, dump("achievement_unlocks"))
    }

    @Test fun replaceUsesOnlyIncomingIdentityAndUnknownIdsNeverEnterCurrentCatalog() {
        transaction { store.restore(rows(
            AchievementUnlock("words.first", 100L, AchievementSource.LEARNING_HISTORY),
            AchievementUnlock("old.future", 200L, AchievementSource.LEARNING_HISTORY)
        ), replace = true) }
        val incoming = AchievementUnlock("future.only", 300L, AchievementSource.PERSONAL_CHALLENGE)
        transaction { store.restore(rows(incoming), replace = true) }
        assertEquals(mapOf(incoming.badgeId to incoming), store.unlocks())
        val projected = transaction { store.project(0, now, false) }
        assertFalse(projected.any { it.definition.id == incoming.badgeId })
        assertEquals(incoming, store.unlocks()[incoming.badgeId])
    }

    @Test fun malformedRestoreAndProjectionFailureRollBackWholeTransaction() {
        val local = AchievementUnlock("words.first", 100L, AchievementSource.LEARNING_HISTORY)
        transaction { store.restore(rows(local), replace = true) }
        val before = dump("achievement_unlocks")
        val duplicate = rows(local, local.copy(source = AchievementSource.PERSONAL_CHALLENGE))
        assertThrows(IllegalArgumentException::class.java) { transaction { store.restore(duplicate, replace = true) } }
        assertEquals(before, dump("achievement_unlocks"))
        practice("p1", 1, dayOne)
        assertThrows(IllegalStateException::class.java) {
            transaction {
                store.restore(rows(AchievementUnlock("challenge.first", 500L,
                    AchievementSource.PERSONAL_CHALLENGE)), replace = true)
                store.project(0, now, true)
                error("force rollback")
            }
        }
        assertEquals(before, dump("achievement_unlocks"))
    }

    @Test fun transactionAndDatabaseConstraintsRejectInvalidIdentity() {
        assertThrows(IllegalStateException::class.java) { store.restore(JSONArray(), replace = true) }
        assertThrows(IllegalStateException::class.java) { store.project(0, now, false) }
        listOf(
            "INSERT INTO achievement_unlocks VALUES(' ',1,'LEARNING_HISTORY')",
            "INSERT INTO achievement_unlocks VALUES('x',-1,'LEARNING_HISTORY')",
            "INSERT INTO achievement_unlocks VALUES('x',1,'UNKNOWN')"
        ).forEach { sql -> assertThrows(SQLException::class.java) { db.execute(sql) } }
        assertTrue(store.unlocks().isEmpty())
    }

    @Test fun badgeOnlyDataPreventsPristineInstallClassification() {
        assertEquals(0, (db.query(USER_DATA_EXISTS_SQL).single().values.single() as Number).toInt())
        transaction { store.restore(rows(AchievementUnlock("future.badge", 1L,
            AchievementSource.LEARNING_HISTORY)), replace = true) }
        assertEquals(1, (db.query(USER_DATA_EXISTS_SQL).single().values.single() as Number).toInt())
    }
}
