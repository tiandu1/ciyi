package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/** F-89-1：恢复路径必须保留 sense_recall_events.source（MANUAL/AUTO 往返；非法回落 AUTO）。 */
class RecallRestoreSourceTest {
    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
    }

    @After fun tearDown() = conn.close()

    private fun backup(recalls: JSONArray): BackupCodec.Backup =
        BackupCodec.Backup(
            schemaVersion = 13,
            exportedAt = 1000L,
            banks = JSONArray().put(
                JSONObject().put("id", 1).put("code", "cet4").put("name", "四级").put("builtin", 1).put("version", 3).put("created_at", 1)
            ),
            lexicon = JSONArray().put(
                JSONObject().put("id", 10).put("headword", "system").put("phonetic", "/s/").put("pos", "n.")
                    .put("meaning", "系统").put("example", "").put("example_zh", "").put("mnemonic", "").put("tier", 1)
            ),
            bankWords = JSONArray().put(JSONObject().put("bank_id", 1).put("lexicon_id", 10).put("ord", 1)),
            progress = JSONArray(),
            reviewLog = JSONArray(),
            settings = JSONObject(),
            senses = JSONArray().put(
                JSONObject().put("id", "11111111-1111-4111-8111-111111111111").put("lexicon_id", 10).put("position", 0)
                    .put("pos", "n.").put("definition", "系统").put("source", "").put("created_at", 0)
            ),
            senseRecalls = recalls,
        )

    @Test fun restorePreservesManualAndAutoRecallSourceAndFallsBackToAutoForInvalid() {
        val senseId = "11111111-1111-4111-8111-111111111111"
        fun recall(key: String, source: String?) =
            JSONObject().apply {
                put("event_key", key).put("sense_id", senseId).put("lexicon_id", 10)
                put("grade", 5).put("at", 100).put("revoked", 0)
                if (source != null) put("source", source)
            }
        val recalls = JSONArray()
            .put(recall("rc-manual", RecallSource.MANUAL))
            .put(recall("rc-auto", RecallSource.AUTO))
            .put(recall("rc-missing", null))
            .put(recall("rc-invalid", "BOGUS"))
        db.tx {
            RestoreRunner(
                db = db,
                backup = backup(recalls),
                mode = WordRepository.RestoreMode.REPLACE,
                choices = emptyMap(),
                pending = PendingImportedSettings.create("p1", JSONObject(), -1L),
                currentAlgorithm = AlgoMode.SM2,
                plainSettings = { Settings() },
                challengeStartDayPref = { -1L },
                beforeRestore = {},
                now = { 1_000L },
            ).execute()
        }
        fun sourceOf(key: String): String =
            db.query("SELECT source FROM sense_recall_events WHERE event_key=?", listOf(key)).single()["source"] as String
        assertEquals("MANUAL 必须原样保留（F-89-1）", RecallSource.MANUAL, sourceOf("rc-manual"))
        assertEquals(RecallSource.AUTO, sourceOf("rc-auto"))
        assertEquals(RecallSource.AUTO, sourceOf("rc-missing"))
        assertEquals("非法 source 回落 AUTO", RecallSource.AUTO, sourceOf("rc-invalid"))
    }
}
