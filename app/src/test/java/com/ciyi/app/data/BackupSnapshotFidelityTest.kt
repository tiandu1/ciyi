package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * K-01（DF-01）：自动快照载荷与手动导出携带同一套 schema-13 表，word_tags 不静默丢失。
 */
class BackupSnapshotFidelityTest {

    private val exportTables = sortedSetOf(
        "banks", "lexicon", "bank_words", "progress", "review_log",
        "card_folders", "folder_items", "learning_events", "spell_log", "streak_makeups",
        "personal_word_content", "achievement_unlocks", "word_senses", "sense_examples",
        "sense_tags", "sense_recall_events", "word_tags"
    )

    private fun banks(): JSONArray = JSONArray().put(
        JSONObject().put("id", 1).put("code", "cet4").put("name", "四级").put("builtin", 1)
    )

    private fun lexicon(): JSONArray = JSONArray()
        .put(JSONObject().put("id", 10).put("headword", "alpha").put("meaning", "x"))
        .put(JSONObject().put("id", 11).put("headword", "beta").put("meaning", "y"))

    private fun bankWords(): JSONArray = JSONArray()
        .put(JSONObject().put("bank_id", 1).put("lexicon_id", 10).put("ord", 1))
        .put(JSONObject().put("bank_id", 1).put("lexicon_id", 11).put("ord", 2))

    private fun wordTags(): JSONArray = JSONArray()
        .put(JSONObject().put("lexicon_id", 10).put("tag", "高频"))
        .put(JSONObject().put("lexicon_id", 11).put("tag", "易混"))

    /** 模拟 dumpTable 的库 dump：有行表返回行，其余表返回空数组；记录被请求的表名。 */
    private fun dump(requested: MutableList<String>): (String) -> JSONArray = { table ->
        requested += table
        when (table) {
            "banks" -> banks()
            "lexicon" -> lexicon()
            "bank_words" -> bankWords()
            "word_tags" -> wordTags()
            else -> JSONArray()
        }
    }

    @Test fun payloadDumpsEveryExportTableIncludingWordTags() {
        val requested = mutableListOf<String>()
        AutoBackup.v2Payload(dump(requested), JSONObject(), 123L, "before-reset")
        assertEquals(exportTables, requested.toSortedSet())
        assertEquals("每张表只转储一次", exportTables.size, requested.size)
    }

    @Test fun payloadKeepsWordTagsAndParsesRoundTrip() {
        val text = AutoBackup.v2Payload(dump(mutableListOf()), JSONObject().put("algo", "SM2"), 123L, "before-reset")
        val root = JSONObject(text)
        assertEquals(BackupCodec.SCHEMA_VERSION, root.getInt("schemaVersion"))
        assertEquals("before-reset", root.getString("kind"))
        assertEquals(123L, root.getLong("exportedAt"))
        assertEquals(2, root.getJSONArray("word_tags").length())
        val restored = BackupCodec.parse(text)
        assertEquals(2, restored.wordTags.length())
        assertEquals(10L, restored.wordTags.getJSONObject(0).getLong("lexicon_id"))
        assertEquals("高频", restored.wordTags.getJSONObject(0).getString("tag"))
        assertEquals(11L, restored.wordTags.getJSONObject(1).getLong("lexicon_id"))
        assertEquals("易混", restored.wordTags.getJSONObject(1).getString("tag"))
        val rebuilt = BackupCodec.build(
            restored.banks, restored.lexicon, restored.bankWords, restored.progress, restored.reviewLog,
            restored.settings, restored.exportedAt, kind = "before-reset",
            folders = restored.folders, folderItems = restored.folderItems,
            learningEvents = restored.learningEvents, spellLog = restored.spellLog, makeups = restored.makeups,
            personalContent = restored.personalContent, achievements = restored.achievements,
            senses = restored.senses, examples = restored.examples, senseTags = restored.senseTags,
            senseRecalls = restored.senseRecalls, wordTags = restored.wordTags
        )
        assertEquals(restored.wordTags.toString(), BackupCodec.parse(rebuilt).wordTags.toString())
    }

    @Test fun snapshotTableListMatchesManualExport() {
        val auto = source("src/main/java/com/ciyi/app/data/AutoBackup.kt")
        val repository = source("src/main/java/com/ciyi/app/data/WordRepository.kt")
        val payload = auto.substringAfter("internal fun v2Payload(").substringBefore("fun listSnapshots(")
        val export = repository.substringAfter("fun exportJson(").substringBefore("fun personalContentConflicts(")
        val dumped = Regex("""dump\("([a-z_]+)"\)""").findAll(payload).map { it.groupValues[1] }.toSortedSet()
        val exported = Regex("""AutoBackup\.dumpTable\(db, "([a-z_]+)"\)""").findAll(export)
            .map { it.groupValues[1] }.toSortedSet()
        assertEquals(exportTables, exported)
        assertEquals(exportTables, dumped)
        assertTrue("word_tags" in dumped)
        val mutant = payload.replace("wordTags = dump(\"word_tags\")", "")
        assertTrue(mutant != payload)
        val mutantDumped = Regex("""dump\("([a-z_]+)"\)""").findAll(mutant).map { it.groupValues[1] }.toSortedSet()
        assertFalse(mutantDumped == exported)
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
