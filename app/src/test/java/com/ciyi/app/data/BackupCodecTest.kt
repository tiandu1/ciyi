package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCodecTest {

    private fun event(): JSONObject = JSONObject()
        .put("id", 1).put("event_key", "s/1").put("lexicon_id", 10).put("bank_id", 1)
        .put("kind", "PRACTICE").put("grade", 5).put("at", 123).put("use_fsrs", 0)
        .put("log_id", JSONObject.NULL).put("before_json", "null").put("after_json", "null")
        .put("audit", "[]").put("revoked", 0)

    private fun parseEvents(events: JSONArray, logs: JSONArray = JSONArray()): BackupCodec.Backup {
        val b = sample()
        return BackupCodec.parse(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, logs,
            b.settings, 1, learningEvents = events))
    }

    @Test fun eventIdsAndReferencesAreValidated() {
        assertEquals(1, parseEvents(JSONArray().put(event())).learningEvents.length())
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parseEvents(JSONArray().put(event()).put(event().put("event_key", "s/2")))
        }
        listOf("id" to 0, "lexicon_id" to 999, "bank_id" to 999).forEach { (key, value) ->
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
                parseEvents(JSONArray().put(event().put(key, value)))
            }
        }
    }

    @Test fun activeReviewsRequireMatchingLogsAndRevokedOnesHaveNone() {
        val e = event().put("kind", "REVIEW").put("log_id", 9)
        val log = JSONObject().put("id", 9).put("lexicon_id", 10).put("bank_id", 1).put("at", 123).put("grade", 5)
        assertEquals(1, parseEvents(JSONArray().put(e), JSONArray().put(log)).learningEvents.length())
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parseEvents(JSONArray().put(e)) }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parseEvents(JSONArray().put(e), JSONArray().put(JSONObject(log.toString()).put("at", 456)))
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parseEvents(JSONArray().put(JSONObject(e.toString()).put("revoked", 1)), JSONArray().put(log))
        }
        assertEquals(1, parseEvents(JSONArray().put(e.put("revoked", 1).put("log_id", JSONObject.NULL))).learningEvents.length())
    }

    @Test fun legacyV5HasNoSpellingButV6RequiresIt() {
        val b = sample()
        val root = JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, b.settings, 1))
        root.remove("spell_log")
        root.remove("sha256")
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(root.toString()) }
        root.put("schemaVersion", 5)
        root.remove("learning_events")
        root.remove("sha256")
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        assertEquals(0, BackupCodec.parse(root.toString()).spellLog.length())
    }

    @Test fun danglingReferencesAcrossTablesAreRejected() {
        val b = sample()
        val invalidRoots = listOf(
            JSONObject(BackupCodec.build(b.banks, b.lexicon,
                JSONArray().put(JSONObject().put("bank_id", 1).put("lexicon_id", 999)), b.progress, b.reviewLog, b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords,
                JSONArray().put(JSONObject(b.progress.getJSONObject(0).toString()).put("lexicon_id", 999)), b.reviewLog, b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress,
                JSONArray().put(JSONObject(b.reviewLog.getJSONObject(0).toString()).put("lexicon_id", 999)), b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, b.settings, 1L,
                folders = JSONArray().put(JSONObject().put("id", 1).put("name", "f")),
                folderItems = JSONArray().put(JSONObject().put("folder_id", 9).put("lexicon_id", 10))))
        )
        val bookmarks = JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, b.settings, 1L))
            .put("bookmarks", JSONArray().put(JSONObject().put("lexicon_id", 999)))
        invalidRoots.forEach { root ->
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parseSigned(root) }
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parseSigned(bookmarks) }
    }

    @Test fun duplicateBusinessKeysAndRowIdentitiesAreRejected() {
        val b = sample()
        val duplicateHeadword = JSONArray()
            .put(JSONObject().put("id", 10).put("headword", " Alpha ").put("meaning", "x"))
            .put(JSONObject().put("id", 11).put("headword", "alpha").put("meaning", "y"))
        val duplicateBanks = JSONArray()
            .put(JSONObject().put("id", 1).put("code", "same"))
            .put(JSONObject().put("id", 2).put("code", "same"))
        val duplicateLogs = JSONArray()
            .put(JSONObject().put("id", 1).put("lexicon_id", 10).put("bank_id", 1).put("at", 1).put("grade", 5))
            .put(JSONObject().put("id", 1).put("lexicon_id", 11).put("bank_id", 1).put("at", 2).put("grade", 3))
        val invalidRoots = listOf(
            JSONObject(BackupCodec.build(b.banks, duplicateHeadword, JSONArray(), JSONArray(), JSONArray(), JSONObject(), 1L)),
            JSONObject(BackupCodec.build(duplicateBanks, b.lexicon, JSONArray(), JSONArray(), JSONArray(), JSONObject(), 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, JSONArray(b.bankWords.toString()).put(b.bankWords.getJSONObject(0)), b.progress, b.reviewLog, b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, JSONArray(b.progress.toString()).put(b.progress.getJSONObject(0)), b.reviewLog, b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, duplicateLogs, b.settings, 1L)),
            JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, b.settings, 1L,
                folders = JSONArray().put(JSONObject().put("id", 1).put("name", "f")),
                folderItems = JSONArray()
                    .put(JSONObject().put("folder_id", 1).put("lexicon_id", 10))
                    .put(JSONObject().put("folder_id", 1).put("lexicon_id", 10))))
        )
        invalidRoots.forEach { root ->
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parseSigned(root) }
        }
    }

    private fun parseSigned(root: JSONObject): BackupCodec.Backup {
        root.remove("sha256")
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        return BackupCodec.parse(root.toString())
    }

    private fun sample(): BackupCodec.Backup {
        val banks = JSONArray()
            .put(JSONObject().put("id", 1).put("code", "cet4").put("name", "四级").put("builtin", 1))
        val lexicon = JSONArray()
            .put(
                JSONObject().put("id", 10).put("headword", "abandon")
                    .put("phonetic", "/əˈbændən/").put("meaning", "放弃")
                    .put("tier", 1)
            )
            .put(JSONObject().put("id", 11).put("headword", "ability").put("meaning", "能力").put("tier", 2))
        val links = JSONArray()
            .put(JSONObject().put("bank_id", 1).put("lexicon_id", 10).put("ord", 1))
        val progress = JSONArray()
            .put(
                JSONObject().put("lexicon_id", 10).put("state", 2).put("ease", 2.5)
                    .put("interval_days", 6).put("reps", 2).put("due_at", 1700000000000L)
            )
        val logs = JSONArray()
            .put(
                JSONObject().put("lexicon_id", 10).put("bank_id", 1).put("grade", 5)
                    .put("at", 1699999999000L)
            )
        val settings = JSONObject().put("showPhonetic", true).put("autoInsertReview", false)
        val text = BackupCodec.build(banks, lexicon, links, progress, logs, settings, 1700000000000L)
        return BackupCodec.parse(text)
    }

    @Test fun duplicateLexiconOrBankIdsAreRejected() {
        val banks = JSONArray().put(JSONObject().put("id", 1).put("code", "c").put("name", "n").put("builtin", 1))
        val dupLexicon = JSONArray()
            .put(JSONObject().put("id", 10).put("headword", "a").put("meaning", "x").put("tier", 1))
            .put(JSONObject().put("id", 10).put("headword", "b").put("meaning", "y").put("tier", 1))
        val links = JSONArray().put(JSONObject().put("bank_id", 1).put("lexicon_id", 10).put("ord", 1))
        val empty = JSONArray()
        val settings = JSONObject()
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(BackupCodec.build(banks, dupLexicon, links, empty, empty, settings, 1L))
        }
        val dupBanks = JSONArray()
            .put(JSONObject().put("id", 1).put("code", "a").put("name", "A").put("builtin", 1))
            .put(JSONObject().put("id", 1).put("code", "b").put("name", "B").put("builtin", 0))
        val oneLexicon = JSONArray().put(JSONObject().put("id", 10).put("headword", "a").put("meaning", "x").put("tier", 1))
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(BackupCodec.build(dupBanks, oneLexicon, empty, empty, empty, settings, 1L))
        }
    }

    @Test fun blankHeadwordLexiconRowIsRejected() {
        val banks = JSONArray().put(JSONObject().put("id", 1).put("code", "c").put("name", "n").put("builtin", 1))
        val blankLexicon = JSONArray()
            .put(JSONObject().put("id", 10).put("headword", "  ").put("meaning", "x").put("tier", 1))
        val empty = JSONArray()
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(BackupCodec.build(banks, blankLexicon, empty, empty, empty, JSONObject(), 1L))
        }
    }

    @Test fun statisticsOptionsSurviveSignedBackup() {
        val b = sample()
        val preferences = StatisticsPreferences(
            order = StatisticsModule.values().reversed(),
            hidden = setOf(StatisticsModule.STREAK),
            calendarWeeks = 26,
            calendarMetric = CalendarMetric.TIME,
            weekStartsMonday = false,
            coverageAllBanks = true,
            coveragePreset = CoveragePreset.LONG_TERM,
            qualityDays = 90,
            qualitySpelling = false
        )
        val settings = JSONObject().put("statistics", preferences.toJson())
        val restored = BackupCodec.parse(BackupCodec.build(
            b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, settings, 1L
        ))
        assertEquals(preferences, StatisticsPreferences.fromJson(restored.settings.getJSONObject("statistics")))
    }

    @Test fun milestoneVisibilitySurvivesSignedBackupWithoutPersistingAchievements() {
        val b = sample()
        for (hidden in listOf(emptySet(), setOf(StatisticsModule.MILESTONES))) {
            val preferences = StatisticsPreferences(order = StatisticsModule.values().reversed(), hidden = hidden)
            val restored = BackupCodec.parse(BackupCodec.build(
                b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog,
                JSONObject().put("statistics", preferences.toJson()), 1L
            ))
            assertEquals(preferences, StatisticsPreferences.fromJson(restored.settings.getJSONObject("statistics")))
            assertEquals(setOf("statistics"), restored.settings.keys().asSequence().toSet())
            assertFalse(restored.settings.getJSONObject("statistics").has("lifetimeWords"))
        }
    }

    @Test fun oldBackupDoesNotReplaceStatisticsOptions() {
        val current = StatisticsPreferences(calendarWeeks = 8, qualityDays = 7, todayForecast = false)
        assertEquals(current, StatisticsPreferences.fromJson(sample().settings.optJSONObject("statistics"), current))
    }

    @Test
    fun roundTripKeepsTablesAndSettings() {
        val b = sample()
        assertEquals(1, b.banks.length())
        assertEquals(2, b.wordCount)
        assertEquals(1, b.linkCount)
        assertEquals(1, b.progress.length())
        assertEquals(1, b.reviewLog.length())
        assertEquals(true, b.settings.getBoolean("showPhonetic"))
        assertEquals(false, b.settings.getBoolean("autoInsertReview"))
        assertEquals("abandon", b.lexicon.getJSONObject(0).getString("headword"))
    }

    @Test
    fun checksumIsStableHex() {
        val text = BackupCodec.build(
            JSONArray().put(JSONObject().put("id", 1).put("code", "c")),
            JSONArray().put(JSONObject().put("id", 1).put("headword", "w")),
            JSONArray(), JSONArray(), JSONArray(), JSONObject(), 1L
        )
        val checksum = JSONObject(text).getString("sha256")
        assertEquals(64, checksum.length)
        assertTrue(checksum.all { it in "0123456789abcdef" })
        val body = JSONObject(text).apply { remove("sha256") }
        assertEquals(checksum, BackupCodec.sha256(BackupCodec.canonical(body)))
        // 键顺序不同的等价对象得到同一个校验和
        val reordered = JSONObject()
        body.keys().asSequence().toList().reversed().forEach { reordered.put(it, body.get(it)) }
        assertEquals(checksum, BackupCodec.sha256(BackupCodec.canonical(reordered)))
    }

    @Test
    fun legacyChecksumOverSerializedTextStillAccepted() {
        val body = JSONObject()
            .put("app", "ciyi")
            .put("schemaVersion", 3)
            .put("kind", "export")
            .put("exportedAt", 1700000000000L)
            .put("banks", JSONArray().put(JSONObject().put("id", 1).put("code", "cet4")))
            .put("lexicon", JSONArray().put(JSONObject().put("id", 10).put("headword", "abandon")))
            .put("bank_words", JSONArray())
            .put("progress", JSONArray())
            .put("review_log", JSONArray())
            .put("settings", JSONObject())
        val root = JSONObject(body.toString()).put("sha256", BackupCodec.sha256(body.toString()))
        assertEquals(3, BackupCodec.parse(root.toString()).schemaVersion)
    }

    @Test
    fun tamperedPayloadIsRejected() {
        val text = BackupCodec.build(
            JSONArray().put(JSONObject().put("id", 1).put("code", "c")),
            JSONArray().put(JSONObject().put("id", 1).put("headword", "w")),
            JSONArray(), JSONArray(), JSONArray(), JSONObject(), 1L
        )
        val tampered = text.replace("\"headword\":\"w\"", "\"headword\":\"x\"")
        try {
            BackupCodec.parse(tampered)
            fail("should reject tampered backup")
        } catch (e: BackupCodec.InvalidBackup) {
            assertTrue(e.message!!.contains("sha256"))
        }
    }

    @Test
    fun corruptJsonIsRejectedWithFriendlyMessage() {
        try {
            BackupCodec.parse("{\"banks\": [")
            fail("should reject corrupt json")
        } catch (e: BackupCodec.InvalidBackup) {
            assertTrue(e.message!!.contains("不是合法 JSON"))
        }
    }

    @Test
    fun v1SnapshotIsRejectedExplicitly() {
        val v1 = JSONObject().put("schemaVersion", 1).put("words", JSONArray()).toString()
        try {
            BackupCodec.parse(v1)
            fail("should reject v1 snapshot")
        } catch (e: BackupCodec.InvalidBackup) {
            assertTrue(e.message!!.contains("1.0"))
        }
    }

    @Test
    fun futureSchemaIsRejected() {
        val future = JSONObject().put("schemaVersion", 99).put("banks", JSONArray()).toString()
        try {
            BackupCodec.parse(future)
            fail("should reject future schema")
        } catch (e: BackupCodec.InvalidBackup) {
            assertTrue(e.message!!.contains("更高版本"))
        }
    }

    @Test
    fun foldersRoundTrip() {
        val banks = JSONArray().put(JSONObject().put("id", 1).put("code", "cet4").put("name", "四级"))
        val lexicon = JSONArray().put(JSONObject().put("id", 10).put("headword", "abandon"))
        val folders = JSONArray()
            .put(JSONObject().put("id", 1).put("name", "卡片夹").put("is_default", 1).put("created_at", 1L))
        val items = JSONArray()
            .put(JSONObject().put("folder_id", 1).put("lexicon_id", 10).put("created_at", 1700000000123L))
        val text = BackupCodec.build(
            banks, lexicon, JSONArray(), JSONArray(), JSONArray(), JSONObject(), 1L,
            folders = folders, folderItems = items
        )
        val b = BackupCodec.parse(text)
        assertEquals(BackupCodec.SCHEMA_VERSION, b.schemaVersion)
        assertEquals(1, b.folders.length())
        assertEquals(1, b.folderItems.length())
        assertEquals(10L, b.folderItems.getJSONObject(0).getLong("lexicon_id"))
        assertEquals(0, b.bookmarks.length())
        assertEquals(1, b.folderItemCount)
    }

    private fun makeupsText(rows: JSONArray): String {
        val b = sample()
        return BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog, b.settings, 1L,
            makeups = rows)
    }

    @Test
    fun makeupsRoundTripAndEmptyByDefault() {
        assertEquals(0, sample().makeups.length())
        val text = makeupsText(JSONArray()
            .put(JSONObject().put("day", 20458).put("created_at", 1700000000000L))
            .put(JSONObject().put("day", 20459).put("created_at", 1700000001000L)))
        val b = BackupCodec.parse(text)
        assertEquals(2, b.makeups.length())
        assertEquals(20458L, b.makeups.getJSONObject(0).getLong("day"))
    }

    @Test
    fun invalidOrDuplicateMakeupIsRejected() {
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(makeupsText(JSONArray().put(JSONObject().put("day", 0).put("created_at", 1L))))
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(makeupsText(JSONArray().put(JSONObject().put("day", 20458))))
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            BackupCodec.parse(makeupsText(JSONArray()
                .put(JSONObject().put("day", 20458).put("created_at", 1L))
                .put(JSONObject().put("day", 20458).put("created_at", 2L))))
        }
    }

    @Test
    fun v6BackupWithoutMakeupsStillParses() {
        val b = sample()
        val root = JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog,
            b.settings, 1L)).apply {
            put("schemaVersion", 6)
            remove("streak_makeups")
            remove("sha256")
        }
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        assertEquals(6, BackupCodec.parse(root.toString()).schemaVersion)
        assertEquals(0, BackupCodec.parse(root.toString()).makeups.length())
    }

    @Test
    fun v4BookmarksStillParsed() {        val body = JSONObject()
            .put("app", "ciyi")
            .put("schemaVersion", 4)
            .put("kind", "export")
            .put("exportedAt", 1700000000000L)
            .put("banks", JSONArray().put(JSONObject().put("id", 1).put("code", "cet4")))
            .put("lexicon", JSONArray().put(JSONObject().put("id", 10).put("headword", "abandon")))
            .put("bank_words", JSONArray())
            .put("progress", JSONArray())
            .put("review_log", JSONArray())
            .put("bookmarks", JSONArray().put(JSONObject().put("lexicon_id", 10).put("created_at", 1700000000123L)))
            .put("settings", JSONObject())
        val root = JSONObject(body.toString()).put("sha256", BackupCodec.sha256(BackupCodec.canonical(body)))
        val b = BackupCodec.parse(root.toString())
        assertEquals(4, b.schemaVersion)
        assertEquals(1, b.bookmarks.length())
        assertEquals(10L, b.bookmarks.getJSONObject(0).getLong("lexicon_id"))
        assertEquals(0, b.folders.length())
        assertEquals(1, b.folderItemCount)
    }

    @Test
    fun v2BackupWithoutBookmarksStillRestores() {        val body = JSONObject()
            .put("app", "ciyi")
            .put("schemaVersion", 2)
            .put("kind", "export")
            .put("exportedAt", 1700000000000L)
            .put("banks", JSONArray().put(JSONObject().put("id", 1).put("code", "cet4")))
            .put("lexicon", JSONArray().put(JSONObject().put("id", 10).put("headword", "abandon")))
            .put("bank_words", JSONArray())
            .put("progress", JSONArray())
            .put("review_log", JSONArray())
            .put("settings", JSONObject())
        val root = JSONObject(body.toString()).put("sha256", BackupCodec.sha256(body.toString()))
        val b = BackupCodec.parse(root.toString())
        assertEquals(2, b.schemaVersion)
        assertEquals(0, b.bookmarks.length())
        assertEquals(1, b.wordCount)
    }

    @Test fun durationRoundTripsAndMissingColumnStaysUnrecorded() {
        assertEquals(42_000L, parseEvents(JSONArray().put(event().put("duration_ms", 42_000)))
            .learningEvents.getJSONObject(0).getLong("duration_ms"))
        // 缺键与显式 NULL 都是「未记录」；只有真记到 0 才是零秒。
        assertTrue(parseEvents(JSONArray().put(event())).learningEvents.getJSONObject(0).isNull("duration_ms"))
        assertTrue(parseEvents(JSONArray().put(event().put("duration_ms", JSONObject.NULL)))
            .learningEvents.getJSONObject(0).isNull("duration_ms"))
        assertEquals(0L, parseEvents(JSONArray().put(event().put("duration_ms", 0)))
            .learningEvents.getJSONObject(0).getLong("duration_ms"))
    }

    @Test fun negativeDurationIsRejected() {
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parseEvents(JSONArray().put(event().put("duration_ms", -1)))
        }
    }

    @Test fun schemaIsNineAndSevenStillParses() {
        assertEquals(9, BackupCodec.SCHEMA_VERSION)
        val b = sample()
        val root = JSONObject(BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog,
            b.settings, 1L)).apply {
            put("schemaVersion", 7)
            remove("sha256")
        }
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        assertEquals(7, BackupCodec.parse(root.toString()).schemaVersion)
    }

    private fun personalRow(id: Long = 10, content: PersonalWordContent = PersonalWordContent()): JSONObject =
        PersonalContentCodec.encode(id, content, 123)

    private fun personalText(rows: JSONArray = JSONArray()): String {
        val b = sample()
        return BackupCodec.build(b.banks, b.lexicon, b.bankWords, b.progress, b.reviewLog,
            JSONObject().put("showPersonalNote", false), 1, personalContent = rows)
    }

    private fun signed(root: JSONObject): String {
        root.remove("sha256")
        root.put("sha256", BackupCodec.sha256(BackupCodec.canonical(root)))
        return root.toString()
    }

    /** Re-sign deliberately invalid rows to exercise parse validation independently of build. */
    private fun parsePersonalRows(rows: JSONArray): BackupCodec.Backup =
        BackupCodec.parse(signed(JSONObject(personalText()).put("personal_word_content", rows)))

    @Test fun personalContentRoundTripsNullEmptyExplicitRevertAndNotePreference() {
        assertEquals(0, sample().personalContent.length())
        val content = PersonalWordContent(null, "", "中文\ntranslation", "a \\\"hint\\\"", "  note\n")
        val rows = JSONArray().put(personalRow(content = content)).put(personalRow(11))
        val text = personalText(rows)
        val restored = BackupCodec.parse(text)
        assertEquals(9, restored.schemaVersion)
        assertEquals(2, restored.personalContent.length())
        assertEquals(content, PersonalContentCodec.decode(restored.personalContent.getJSONObject(0)).content)
        assertEquals(PersonalWordContent(), PersonalContentCodec.decode(restored.personalContent.getJSONObject(1)).content)
        assertTrue(restored.personalContent.getJSONObject(0).isNull("meaning"))
        assertEquals("", restored.personalContent.getJSONObject(0).getString("example"))
        assertEquals(false, restored.settings.getBoolean("showPersonalNote"))
        val root = JSONObject(text)
        val checksum = root.getString("sha256")
        root.remove("sha256")
        assertEquals(checksum, BackupCodec.sha256(BackupCodec.canonical(root)))
    }

    @Test fun checksumCoversEveryPersonalFieldAndRowPresence() {
        val text = personalText(JSONArray().put(personalRow()))
        listOf("meaning", "example", "example_zh", "mnemonic", "note", "updated_at").forEach { key ->
            val root = JSONObject(text)
            root.getJSONArray("personal_word_content").getJSONObject(0).put(key, if (key == "updated_at") 999 else "tampered")
            val error = org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(root.toString()) }
            assertTrue(error.message!!.contains("sha256"))
        }
        val root = JSONObject(text).put("personal_word_content", JSONArray())
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(root.toString()) }
    }

    @Test fun versionNineRequiresArrayWhileOldTwoThroughEightHaveNoPersonalContent() {
        val root = JSONObject(personalText())
        root.remove("personal_word_content")
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(signed(root)) }
        listOf(JSONObject.NULL, JSONObject(), "[]", 1).forEach { invalid ->
            root.put("personal_word_content", invalid)
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(signed(root)) }
        }
        root.remove("personal_word_content")
        (2..8).forEach { version ->
            root.put("schemaVersion", version)
            val restored = BackupCodec.parse(signed(root))
            assertEquals(version, restored.schemaVersion)
            assertEquals(0, restored.personalContent.length())
        }
        // An extension field in an old-version payload must not become a personal revision.
        root.put("personal_word_content", JSONArray().put(personalRow()))
        assertEquals(0, BackupCodec.parse(signed(root)).personalContent.length())
    }

    @Test fun duplicateOrphanAndInvalidPersonalIdsAreRejectedAtBothBackupBoundaries() {
        val cases = listOf(
            JSONArray().put(personalRow()).put(personalRow().put("updated_at", 456)),
            JSONArray().put(personalRow().put("lexicon_id", 999)),
            JSONArray().put(personalRow().put("lexicon_id", 0)),
            JSONArray().put(personalRow().put("lexicon_id", -1)),
            JSONArray().put(personalRow().put("lexicon_id", 10.5)),
            JSONArray().put(personalRow().put("lexicon_id", "10")),
            JSONArray().put(personalRow().put("lexicon_id", true)),
            JSONArray().put(personalRow().put("lexicon_id", JSONObject.NULL)),
            JSONArray().put(personalRow().apply { remove("lexicon_id") }),
            JSONArray().put(JSONObject.NULL), JSONArray().put("row"), JSONArray().put(JSONArray())
        )
        cases.forEach { rows ->
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { personalText(rows) }
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parsePersonalRows(rows) }
        }
    }

    @Test fun invalidPersonalTimestampsAreRejectedWithoutNumericCoercion() {
        val invalidValues = listOf(-1, 1.5, "123", true, JSONObject.NULL, JSONObject(), JSONArray(),
            java.math.BigInteger("9223372036854775808"))
        invalidValues.forEach { value ->
            val rows = JSONArray().put(personalRow().put("updated_at", value))
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { personalText(rows) }
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parsePersonalRows(rows) }
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parsePersonalRows(JSONArray().put(personalRow().apply { remove("updated_at") }))
        }
        listOf(0L, Long.MAX_VALUE).forEach { at ->
            assertEquals(at, parsePersonalRows(JSONArray().put(personalRow().put("updated_at", at)))
                .personalContent.getJSONObject(0).getLong("updated_at"))
        }
    }

    @Test fun wrongTextTypesMissingFieldsAndNullNotesAreRejected() {
        listOf("meaning", "example", "example_zh", "mnemonic", "note").forEach { key ->
            listOf(1, true, JSONObject(), JSONArray()).forEach { value ->
                val rows = JSONArray().put(personalRow().put(key, value))
                org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { personalText(rows) }
                org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parsePersonalRows(rows) }
            }
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
                parsePersonalRows(JSONArray().put(personalRow().apply { remove(key) }))
            }
        }
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) {
            parsePersonalRows(JSONArray().put(personalRow().put("note", JSONObject.NULL)))
        }
    }

    @Test fun personalTextLimitAcceptsTwentyThousandAndRejectsEveryOversizedField() {
        val boundary = "字".repeat(20_000)
        val content = PersonalWordContent(boundary, boundary, boundary, boundary, boundary)
        val restored = BackupCodec.parse(personalText(JSONArray().put(personalRow(content = content))))
        assertEquals(content, PersonalContentCodec.decode(restored.personalContent.getJSONObject(0)).content)
        listOf("meaning", "example", "example_zh", "mnemonic", "note").forEach { key ->
            val rows = JSONArray().put(personalRow().put(key, boundary + "字"))
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { personalText(rows) }
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { parsePersonalRows(rows) }
        }
    }

    @Test fun personalLexiconReferencesCannotBeAmbiguousOrCoerced() {
        listOf(0, -1, "10", true, 10.5, JSONObject.NULL).forEach { invalidId ->
            val root = JSONObject(personalText(JSONArray().put(personalRow())))
            root.getJSONArray("lexicon").getJSONObject(0).put("id", invalidId)
            org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(signed(root)) }
        }
        val root = JSONObject(personalText(JSONArray().put(personalRow())))
        root.getJSONArray("lexicon").getJSONObject(1).put("id", 10)
        org.junit.Assert.assertThrows(BackupCodec.InvalidBackup::class.java) { BackupCodec.parse(signed(root)) }
    }
}
