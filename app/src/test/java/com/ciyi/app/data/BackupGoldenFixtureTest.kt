package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T9（K-05）：备份往返黄金夹具——schema-13 全量 17 张表 + settings + word_tags。
 * 任何 schema/字段语义变化都会改变这份夹具的规范化载荷或校验和，必须同步评审。
 */
class BackupGoldenFixtureTest {

    private val after = ProgressSnapshot(
        state = 2, ease = 2.5, intervalDays = 4, reps = 2, lapses = 0,
        dueAt = 5000, lastReviewAt = 4000, lastGrade = 5,
        fsrsState = 1, fsrsStability = 3.5, fsrsDifficulty = 4.5, fsrsIntervalDays = 4,
        fsrsLastReviewAt = 4000, sm2State = 2, sm2IntervalDays = 4
    )
    private val senseId = "11111111-1111-4111-8111-111111111111"
    private val exampleId = "22222222-2222-4222-8222-222222222222"

    private fun banks() = JSONArray().put(
        JSONObject().put("id", 1).put("code", "cet4").put("name", "四级")
            .put("builtin", 1).put("version", 1).put("created_at", 1000)
    )

    private fun lexicon() = JSONArray()
        .put(
            JSONObject().put("id", 10).put("headword", "alpha").put("phonetic", "/alpha/")
                .put("pos", "n.").put("meaning", "释义").put("example", "example")
                .put("example_zh", "例句").put("mnemonic", "助记").put("tier", 1)
        )
        .put(
            JSONObject().put("id", 11).put("headword", "beta").put("phonetic", "/beta/")
                .put("pos", "n.").put("meaning", "乙").put("example", "").put("example_zh", "")
                .put("mnemonic", "").put("tier", 2)
        )

    private fun bankWords() = JSONArray()
        .put(JSONObject().put("bank_id", 1).put("lexicon_id", 10).put("ord", 1))
        .put(JSONObject().put("bank_id", 1).put("lexicon_id", 11).put("ord", 2))

    private fun progress() = JSONArray().put(
        JSONObject()
            .put("lexicon_id", 10).put("state", 2).put("ease", 2.5).put("interval_days", 4)
            .put("reps", 2).put("lapses", 0).put("due_at", 5000).put("last_review_at", 4000)
            .put("last_grade", 5).put("fsrs_state", 1).put("fsrs_stability", 3.5)
            .put("fsrs_difficulty", 4.5).put("fsrs_interval_days", 4)
            .put("fsrs_last_review_at", 4000).put("sm2_state", 2).put("sm2_interval_days", 4)
    )

    private fun reviewLog() = JSONArray().put(
        JSONObject().put("id", 1).put("lexicon_id", 10).put("bank_id", 1).put("grade", 5)
            .put("prev_state", 0).put("prev_interval", 0).put("new_interval", 4)
            .put("ease", 2.5).put("at", 4000)
    )

    private fun learningEvents() = JSONArray().put(
        JSONObject().put("id", 1).put("event_key", "ev-1").put("lexicon_id", 10).put("bank_id", 1)
            .put("kind", "REVIEW").put("grade", 5).put("at", 4000).put("use_fsrs", 0).put("log_id", 1)
            .put("before_json", "null").put("after_json", ReviewHistory.encode(after))
            .put("audit", "[]").put("revoked", 0).put("duration_ms", JSONObject.NULL)
    )

    private fun folders() = JSONArray().put(
        JSONObject().put("id", 1).put("name", "卡片夹").put("is_default", 1).put("created_at", 3000).put("sort", 0)
    )

    private fun folderItems() = JSONArray().put(
        JSONObject().put("folder_id", 1).put("lexicon_id", 10).put("created_at", 3100)
    )

    private fun spellLog() = JSONArray().put(
        JSONObject().put("attempt_key", "sp-1").put("lexicon_id", 10).put("bank_id", 1)
            .put("correct", 1).put("revealed", 0).put("elapsed_ms", 500).put("at", 4100)
    )

    private fun makeups() = JSONArray().put(JSONObject().put("day", 20000).put("created_at", 500))

    private fun personalContent() = JSONArray().put(
        PersonalContentCodec.encode(10, PersonalWordContent(meaning = "个人释义", note = "注"), 4200)
    )

    private fun achievements() = JSONArray().put(
        JSONObject().put("badge_id", "B1").put("unlocked_at", 4400).put("source", "LEARNING_HISTORY")
    )

    private fun senses() = JSONArray().put(
        JSONObject().put("id", senseId).put("lexicon_id", 10).put("position", 0).put("pos", "n.")
            .put("definition", "义项").put("source", "MANUAL").put("created_at", 4500)
    )

    private fun examples() = JSONArray().put(
        JSONObject().put("id", exampleId).put("sense_id", senseId).put("position", 0)
            .put("text", "example").put("translation", "例句").put("source", "")
    )

    private fun senseTags() = JSONArray().put(JSONObject().put("sense_id", senseId).put("tag", "法律"))

    private fun senseRecalls() = JSONArray().put(
        JSONObject().put("event_key", "rc-1").put("sense_id", senseId).put("lexicon_id", 10)
            .put("grade", 5).put("at", 4600).put("duration_ms", 10).put("revoked", 0)
    )

    private fun wordTags() = JSONArray().put(JSONObject().put("lexicon_id", 10).put("tag", "高频"))

    private fun settings() = JSONObject()
        .put("coreOnly", true).put("dailyNewLimit", 12).put("algoMode", "SM2").put("themeMode", "DARK")

    private fun goldenText(includeWordTags: Boolean = true): String = BackupCodec.build(
        banks(), lexicon(), bankWords(), progress(), reviewLog(), settings(), 555L,
        folders = folders(), folderItems = folderItems(), learningEvents = learningEvents(),
        spellLog = spellLog(), makeups = makeups(), personalContent = personalContent(),
        achievements = achievements(), senses = senses(), examples = examples(),
        senseTags = senseTags(), senseRecalls = senseRecalls(),
        wordTags = if (includeWordTags) wordTags() else JSONArray()
    )

    private val allTables = setOf(
        "banks", "lexicon", "bank_words", "progress", "review_log", "card_folders", "folder_items",
        "learning_events", "spell_log", "streak_makeups", "personal_word_content", "achievements",
        "word_senses", "sense_examples", "sense_tags", "sense_recall_events", "word_tags"
    )

    @Test fun goldenFixtureHasSchema13AllTablesAndSettings() {
        val text = goldenText()
        val root = JSONObject(text)
        assertEquals(13, root.getInt("schemaVersion"))
        assertEquals(13, BackupCodec.SCHEMA_VERSION)
        assertEquals("export", root.getString("kind"))
        assertEquals(555L, root.getLong("exportedAt"))
        assertTrue("黄金夹具必须带 sha256 校验", root.getString("sha256").matches(Regex("[0-9a-f]{64}")))
        val expectedKeys = allTables + setOf("app", "schemaVersion", "kind", "exportedAt", "settings", "sha256")
        assertEquals(expectedKeys, root.keys().asSequence().toSet())
        allTables.forEach { table ->
            assertTrue("黄金夹具表 $table 必须有行", root.getJSONArray(table).length() > 0)
        }
        val parsed = BackupCodec.parse(text)
        assertEquals("高频", parsed.wordTags.getJSONObject(0).getString("tag"))
        assertEquals(12, parsed.settings.getInt("dailyNewLimit"))
        assertEquals("alpha", parsed.lexicon.getJSONObject(0).getString("headword"))
        assertEquals(senseId, parsed.senses.getJSONObject(0).getString("id"))
        assertEquals(senseId, parsed.senseRecalls.getJSONObject(0).getString("sense_id"))
        assertEquals("个人释义", parsed.personalContent.getJSONObject(0).getString("meaning"))
        assertEquals("B1", parsed.achievements.getJSONObject(0).getString("badge_id"))
        assertEquals(20000L, parsed.makeups.getJSONObject(0).getLong("day"))
    }

    @Test fun rebuildFromParsedGoldenIsCanonicallyStable() {
        val first = BackupCodec.parse(goldenText())
        val rebuilt = BackupCodec.build(
            first.banks, first.lexicon, first.bankWords, first.progress, first.reviewLog,
            first.settings, first.exportedAt, kind = "export",
            folders = first.folders, folderItems = first.folderItems,
            learningEvents = first.learningEvents, spellLog = first.spellLog, makeups = first.makeups,
            personalContent = first.personalContent, achievements = first.achievements,
            senses = first.senses, examples = first.examples, senseTags = first.senseTags,
            senseRecalls = first.senseRecalls, wordTags = first.wordTags
        )
        val second = BackupCodec.parse(rebuilt)
        assertEquals(JSONObject(goldenText()).getString("sha256"), JSONObject(rebuilt).getString("sha256"))
        allTables.forEach { table ->
            assertEquals("重建后表 $table 必须规范化一致", BackupCodec.canonical(JSONObject(goldenText()).get(table)),
                BackupCodec.canonical(JSONObject(rebuilt).get(table)))
        }
        assertEquals(BackupCodec.canonical(first.settings), BackupCodec.canonical(second.settings))
    }

    @Test fun omittingWordTagsChangesChecksumAndLosesTags() {
        val golden = JSONObject(goldenText())
        val noTags = JSONObject(goldenText(includeWordTags = false))
        assertNotEquals("漏传 word_tags 必须改变载荷校验和", golden.getString("sha256"), noTags.getString("sha256"))
        val parsed = BackupCodec.parse(noTags.toString())
        assertEquals(0, parsed.wordTags.length())
        assertEquals("高频", BackupCodec.parse(golden.toString()).wordTags.getJSONObject(0).getString("tag"))
    }

    @Test fun goldenFixtureCarriesEveryEncodedFieldThroughReencode() {
        val parsed = BackupCodec.parse(goldenText())
        val event = parsed.learningEvents.getJSONObject(0)
        assertFalse(event.isNull("log_id"))
        assertEquals(ReviewHistory.encode(after), event.getString("after_json"))
        assertEquals(ProgressSnapshot(2, 2.5, 4, 2, 0, 5000, 4000, 5, 1, 3.5, 4.5, 4, 4000, 2, 4), after)
        assertEquals(5, event.getInt("grade"))
        assertEquals(0, event.getInt("revoked"))
        assertEquals(1, parsed.folderItems.getJSONObject(0).getInt("folder_id"))
        assertEquals("sp-1", parsed.spellLog.getJSONObject(0).getString("attempt_key"))
    }
}
