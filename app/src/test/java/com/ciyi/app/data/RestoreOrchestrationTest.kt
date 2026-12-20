package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T9（K-03/K-04）：WordRepository.restore 的事务编排（seam：RestoreRunner，接收 JournalDatabase 真实 SQLite）。
 * REPLACE 清表/重映射/上下文与设置待办；MERGE 进度取大、日志去重、事件修订冲突、算法一致性、
 * 卡片夹按名+时间匹配、补签/标签幂等、个人内容 choices 三态。
 */
class RestoreOrchestrationTest {

    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase

    private val senseUuid = "11111111-1111-4111-8111-111111111111"
    private val exampleUuid = "22222222-2222-4222-8222-222222222222"

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
    }

    @After fun tearDown() { conn.close() }

    private fun lexRow(id: Long, headword: String, meaning: String = "释义$id", example: String = "", exampleZh: String = "") =
        JSONObject()
            .put("id", id).put("headword", headword).put("phonetic", "/$headword/").put("pos", "n.")
            .put("meaning", meaning).put("example", example).put("example_zh", exampleZh)
            .put("mnemonic", "").put("tier", 1)

    private fun bankRow(id: Long, code: String, name: String = code, builtin: Int = 1, version: Int = 1, createdAt: Long = 1000) =
        JSONObject()
            .put("id", id).put("code", code).put("name", name).put("builtin", builtin)
            .put("version", version).put("created_at", createdAt)

    private fun bankWord(bank: Long, lex: Long, ord: Int) =
        JSONObject().put("bank_id", bank).put("lexicon_id", lex).put("ord", ord)

    private fun progressRow(
        lex: Long, reps: Int, dueAt: Long, state: Int = 2, ease: Double = 2.5, interval: Int = 4,
        lapses: Int = 0, lastReviewAt: Long = 6000, lastGrade: Int = 5,
        sm2State: Int = state, sm2Interval: Int = interval
    ) = JSONObject()
        .put("lexicon_id", lex).put("state", state).put("ease", ease).put("interval_days", interval)
        .put("reps", reps).put("lapses", lapses).put("due_at", dueAt)
        .put("last_review_at", lastReviewAt).put("last_grade", lastGrade)
        .put("fsrs_state", 0).put("fsrs_stability", 0.0).put("fsrs_difficulty", 0.0)
        .put("fsrs_interval_days", 0).put("fsrs_last_review_at", 0)
        .put("sm2_state", sm2State).put("sm2_interval_days", sm2Interval)

    private fun snapshotOfRow(row: JSONObject) = ProgressSnapshot(
        row.getInt("state"), row.getDouble("ease"), row.getInt("interval_days"), row.getInt("reps"),
        row.getInt("lapses"), row.getLong("due_at"), row.getLong("last_review_at"), row.getInt("last_grade"),
        row.getInt("fsrs_state"), row.getDouble("fsrs_stability"), row.getDouble("fsrs_difficulty"),
        row.getInt("fsrs_interval_days"), row.getLong("fsrs_last_review_at"),
        row.getInt("sm2_state"), row.getInt("sm2_interval_days")
    )

    private fun reviewLogRow(id: Long, lex: Long, bank: Long, at: Long, grade: Int) =
        JSONObject()
            .put("id", id).put("lexicon_id", lex).put("bank_id", bank).put("grade", grade)
            .put("prev_state", 0).put("prev_interval", 0).put("new_interval", 4)
            .put("ease", 2.7).put("at", at)

    private fun reviewEvent(
        id: Long, key: String, lex: Long, bank: Long, grade: Int, at: Long, logId: Long,
        after: ProgressSnapshot, audit: String = "[]"
    ) = JSONObject()
        .put("id", id).put("event_key", key).put("lexicon_id", lex).put("bank_id", bank)
        .put("kind", "REVIEW").put("grade", grade).put("at", at).put("use_fsrs", 0).put("log_id", logId)
        .put("before_json", "null").put("after_json", ReviewHistory.encode(after)).put("audit", audit)
        .put("revoked", 0).put("duration_ms", JSONObject.NULL)

    private fun backup(
        banks: JSONArray,
        lexicon: JSONArray,
        bankWords: JSONArray,
        progress: JSONArray = JSONArray(),
        reviewLog: JSONArray = JSONArray(),
        settings: JSONObject = JSONObject(),
        folders: JSONArray = JSONArray(),
        folderItems: JSONArray = JSONArray(),
        learningEvents: JSONArray = JSONArray(),
        spellLog: JSONArray = JSONArray(),
        makeups: JSONArray = JSONArray(),
        personalContent: JSONArray = JSONArray(),
        achievements: JSONArray = JSONArray(),
        senses: JSONArray = JSONArray(),
        examples: JSONArray = JSONArray(),
        senseTags: JSONArray = JSONArray(),
        senseRecalls: JSONArray = JSONArray(),
        wordTags: JSONArray = JSONArray()
    ): BackupCodec.Backup = BackupCodec.parse(
        BackupCodec.build(
            banks, lexicon, bankWords, progress, reviewLog, settings, 555L,
            folders = folders, folderItems = folderItems, learningEvents = learningEvents,
            spellLog = spellLog, makeups = makeups, personalContent = personalContent,
            achievements = achievements, senses = senses, examples = examples,
            senseTags = senseTags, senseRecalls = senseRecalls, wordTags = wordTags
        )
    )

    private fun pending(id: String = "p1") =
        PendingImportedSettings.create(id, JSONObject().put("coreOnly", true), -1L)

    private fun runRestore(
        backup: BackupCodec.Backup,
        mode: WordRepository.RestoreMode,
        choices: Map<Long, PersonalContentChoice> = emptyMap(),
        pending: PendingImportedSettings = pending(),
        currentAlgorithm: AlgoMode = AlgoMode.SM2,
        plainSettings: Settings = Settings(),
        challengeStartDay: Long = -1L,
        restoreKinds: MutableList<String> = mutableListOf()
    ): WordRepository.RestoreResult = RestoreRunner(
        db = db,
        backup = backup,
        mode = mode,
        choices = choices,
        pending = pending,
        currentAlgorithm = currentAlgorithm,
        plainSettings = { plainSettings },
        challengeStartDayPref = { challengeStartDay },
        beforeRestore = { restoreKinds += it },
        now = { 1_000_000L }
    ).execute()

    private fun seedReplaceBaseline() {
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(2,'old','旧库',0,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'oldword','旧')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(10,2,2.5,5,3,0,9000)")
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(1,10,1,3,1000)")
        db.execute(
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json) VALUES(1,'old-ev',10,1,'REVIEW',3,1000,0,1,'null','null')"
        )
        db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'旧标签')")
        db.execute("INSERT INTO card_folders(id,name,is_default,created_at) VALUES(5,'旧夹',1,500)")
        db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(5,10,500)")
        db.execute("INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('OLD',100,'LEARNING_HISTORY')")
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('old-sp',10,1,1,0,100,1000)")
        db.execute("INSERT INTO streak_makeups(day,created_at) VALUES(1,1000)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('last_batch_undo','{}')")
        db.execute(
            "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) " +
                "VALUES(10,1,1,1000,'oldword','old-ev','null')"
        )
        db.execute("INSERT INTO study_resume(scope,state) VALUES('s1','{}')")
    }

    @Test fun replaceClearsOldStateRemapsIdsAndStagesPendingSettings() {
        seedReplaceBaseline()
        val alphaProgress = progressRow(100, reps = 2, dueAt = 7000, state = 2, ease = 2.7, interval = 4,
            lapses = 1, lastReviewAt = 6000, lastGrade = 5, sm2State = 2, sm2Interval = 4)
        val after = snapshotOfRow(alphaProgress)
        val b = backup(
            banks = JSONArray()
                .put(bankRow(1, "cet4", "四级新版", 1, 2, 1100))
                .put(bankRow(2, "newbank", "新库", 0, 1, 1200)),
            lexicon = JSONArray()
                .put(lexRow(100, "alpha", "新释义", "新例句", "新例句中"))
                .put(lexRow(101, "beta", "β义")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)).put(bankWord(2, 101, 1)),
            progress = JSONArray().put(alphaProgress),
            reviewLog = JSONArray().put(reviewLogRow(50, 100, 1, 6000, 5)),
            learningEvents = JSONArray().put(reviewEvent(9, "new-ev", 100, 1, 5, 6000, 50, after)),
            wordTags = JSONArray().put(JSONObject().put("lexicon_id", 100).put("tag", "高频")),
            folders = JSONArray().put(
                JSONObject().put("id", 7).put("name", "新夹").put("is_default", 1).put("created_at", 2000).put("sort", 0)
            ),
            folderItems = JSONArray().put(
                JSONObject().put("folder_id", 7).put("lexicon_id", 101).put("created_at", 2001)
            ),
            makeups = JSONArray().put(JSONObject().put("day", 20000).put("created_at", 100)),
            spellLog = JSONArray().put(
                JSONObject().put("attempt_key", "new-sp").put("lexicon_id", 100).put("bank_id", 1)
                    .put("correct", 1).put("revealed", 0).put("elapsed_ms", 300).put("at", 6000)
            ),
            achievements = JSONArray().put(
                JSONObject().put("badge_id", "B1").put("unlocked_at", 100).put("source", "LEARNING_HISTORY")
            ),
            senses = JSONArray().put(
                JSONObject().put("id", senseUuid).put("lexicon_id", 100).put("position", 0)
                    .put("pos", "n.").put("definition", "义项").put("source", "").put("created_at", 0)
            ),
            examples = JSONArray().put(
                JSONObject().put("id", exampleUuid).put("sense_id", senseUuid).put("position", 0)
                    .put("text", "ex").put("translation", "例").put("source", "")
            ),
            senseTags = JSONArray().put(JSONObject().put("sense_id", senseUuid).put("tag", "法律")),
            senseRecalls = JSONArray().put(
                JSONObject().put("event_key", "rc1").put("sense_id", senseUuid).put("lexicon_id", 100)
                    .put("grade", 5).put("at", 100).put("duration_ms", 10).put("revoked", 0)
            ),
            settings = JSONObject().put("coreOnly", true)
        )
        val hook = mutableListOf<String>()
        val result = db.tx { runRestore(b, WordRepository.RestoreMode.REPLACE, restoreKinds = hook) }

        assertEquals(listOf("before-replace"), hook)
        assertEquals(2, result.banks)
        assertEquals(2, result.words)
        assertEquals(2, result.links)
        assertEquals(1, result.progress)
        assertEquals(1, result.logs)
        assertEquals(1, result.bookmarks)

        // 旧数据全部清空，新数据按备份重建
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM banks WHERE code='old'"))
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM lexicon WHERE headword='oldword'"))
        assertEquals(2, db.int("SELECT COUNT(*) AS n FROM banks"))
        assertEquals(2, db.int("SELECT COUNT(*) AS n FROM lexicon"))
        val alphaLocal = db.int("SELECT id FROM lexicon WHERE headword='alpha'").toLong()
        val betaLocal = db.int("SELECT id FROM lexicon WHERE headword='beta'").toLong()
        val bankLocal = db.int("SELECT id FROM banks WHERE code='cet4'").toLong()
        val bankNewLocal = db.int("SELECT id FROM banks WHERE code='newbank'").toLong()
        assertNotEquals("REPLACE 后 lexicon id 重新分配", 100L, alphaLocal)
        assertNotEquals("REPLACE 后 bank id 重新分配", 1L, bankLocal)
        assertNotEquals(101L, betaLocal)
        assertEquals(
            "按 code 重映射后名称版本来自备份",
            "四级新版",
            db.query("SELECT name FROM banks WHERE id=?", listOf(bankLocal)).single()["name"]
        )
        assertEquals("新释义", db.query("SELECT meaning FROM lexicon WHERE id=?", listOf(alphaLocal)).single()["meaning"])

        val progress = db.query("SELECT * FROM progress").single()
        assertEquals(alphaLocal, (progress["lexicon_id"] as Number).toLong())
        assertEquals(2, (progress["reps"] as Number).toInt())
        assertEquals(7000L, (progress["due_at"] as Number).toLong())
        assertEquals(6000L, (progress["last_review_at"] as Number).toLong())
        assertEquals(5, (progress["last_grade"] as Number).toInt())

        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM bank_words WHERE bank_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", bankLocal, alphaLocal))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM bank_words WHERE bank_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", bankNewLocal, betaLocal))

        val log = db.query("SELECT * FROM review_log").single()
        assertEquals(alphaLocal, (log["lexicon_id"] as Number).toLong())
        assertEquals(bankLocal, (log["bank_id"] as Number).toLong())
        assertEquals(6000L, (log["at"] as Number).toLong())
        val localLogId = (log["id"] as Number).toLong()
        val event = db.query("SELECT * FROM learning_events").single()
        assertEquals("new-ev", event["event_key"])
        assertEquals(alphaLocal, (event["lexicon_id"] as Number).toLong())
        assertEquals(bankLocal, (event["bank_id"] as Number).toLong())
        assertEquals(localLogId, (event["log_id"] as Number).toLong())

        assertEquals(
            1,
            db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", alphaLocal, "高频")
        )
        val folder = db.query("SELECT * FROM card_folders").single()
        assertEquals("新夹", folder["name"])
        assertEquals(1, (folder["is_default"] as Number).toInt())
        val folderId = (folder["id"] as Number).toLong()
        assertEquals(
            1,
            db.int("SELECT COUNT(*) AS n FROM folder_items WHERE folder_id=CAST(? AS INTEGER) AND lexicon_id=CAST(? AS INTEGER)", folderId, betaLocal)
        )

        val sense = db.query("SELECT * FROM word_senses").single()
        assertEquals(alphaLocal, (sense["lexicon_id"] as Number).toLong())
        assertEquals(senseUuid, sense["id"])
        assertEquals(alphaLocal, (db.query("SELECT lexicon_id FROM sense_recall_events").single()["lexicon_id"] as Number).toLong())
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM sense_examples"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM sense_tags"))

        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM achievement_unlocks WHERE badge_id='OLD'"))
        assertEquals(
            100L,
            (db.query("SELECT unlocked_at FROM achievement_unlocks WHERE badge_id='B1'").single()["unlocked_at"] as Number).toLong()
        )
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM spell_log WHERE attempt_key='old-sp'"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM spell_log WHERE attempt_key='new-sp'"))
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM streak_makeups WHERE day=1"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM streak_makeups WHERE day=20000"))

        assertEquals("SM2", db.query("SELECT value FROM learning_meta WHERE key='algorithm'").single()["value"])
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM learning_meta WHERE key='last_batch_undo'"))
        assertFalse("批量撤销单槽一并清空", BatchEditStore(db).hasPendingUndo())
        assertEquals(0, UndoStack(db).count())
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM study_resume"))
        val recovery = PendingSettingsStore(db).recovery(null)
        assertTrue(recovery is PendingSettingsStore.Recovery.Apply)
        assertEquals("p1", (recovery as PendingSettingsStore.Recovery.Apply).pending.id)
        assertTrue(PendingSettingsStore(db).recovery("p1") is PendingSettingsStore.Recovery.Acknowledge)
    }

    @Test fun replaceRollsBackEntirelyWhenJournalConsistencyCheckFails() {
        seedReplaceBaseline()
        val goodProgress = progressRow(100, reps = 2, dueAt = 7000)
        val mismatchedAfter = ProgressSnapshot(1, 2.5, 1, 1, 0, 5000, 6000, 5)
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)),
            progress = JSONArray().put(goodProgress),
            reviewLog = JSONArray().put(reviewLogRow(50, 100, 1, 6000, 5)),
            learningEvents = JSONArray().put(reviewEvent(9, "bad-ev", 100, 1, 5, 6000, 50, mismatchedAfter)),
            wordTags = JSONArray().put(JSONObject().put("lexicon_id", 100).put("tag", "高频"))
        )
        var message: String? = null
        db.rollbackAlways {
            try {
                runRestore(b, WordRepository.RestoreMode.REPLACE)
            } catch (e: IllegalStateException) {
                message = e.message
            }
        }
        assertEquals("备份事件与进度不一致", message)
        assertEquals("旧词保留", 1, db.int("SELECT COUNT(*) AS n FROM lexicon WHERE headword='oldword'"))
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM lexicon WHERE headword='alpha'"))
        assertEquals("旧词级标签保留", 1, db.int("SELECT COUNT(*) AS n FROM word_tags WHERE tag='旧标签'"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM word_tags"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_events WHERE event_key='old-ev'"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM undo_stack"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM study_resume"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_meta WHERE key='last_batch_undo'"))
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
        assertEquals("旧夹保留", 1, db.int("SELECT COUNT(*) AS n FROM card_folders WHERE name='旧夹'"))
    }

    @Test fun mergeRejectsDifferentAlgorithmBeforeAnyWrite() {
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)),
            settings = JSONObject().put("algoMode", "FSRS")
        )
        val hook = mutableListOf<String>()
        var message: String? = null
        db.rollbackAlways {
            try {
                runRestore(b, WordRepository.RestoreMode.MERGE, restoreKinds = hook)
            } catch (e: IllegalStateException) {
                message = e.message
            }
        }
        assertEquals("备份与当前调度算法不同，请先切换为 FSRS 再合并，或使用替换恢复", message)
        assertTrue("算法不一致时不做快照也不落任何写", hook.isEmpty())
        assertEquals("SM2", db.query("SELECT value FROM learning_meta WHERE key='algorithm'").single()["value"])
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM lexicon"))
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
    }

    @Test fun mergeProgressFollowsRepsThenDueAtRules() {
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        val words = listOf(10L to "alpha", 11L to "beta", 12L to "gamma", 13L to "delta")
        words.forEachIndexed { i, (id, headword) ->
            db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(?,?,?)", listOf(id, headword, "旧释义"))
            db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,?,?)", listOf(id, i + 1))
        }
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(10,2,2.5,9,5,0,9000,8000,5,0,0,0,0,0,2,9)"
        )
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(11,2,2.5,3,3,0,9000,8000,5,0,0,0,0,0,2,3)"
        )
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(12,2,2.5,3,3,0,8000,8000,5,0,0,0,0,0,2,3)"
        )
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(13,2,2.5,1,1,0,1000,1000,5,0,0,0,0,0,2,1)"
        )
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")

        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray()
                .put(lexRow(100, "alpha")).put(lexRow(101, "beta"))
                .put(lexRow(102, "gamma")).put(lexRow(103, "delta")).put(lexRow(104, "epsilon")),
            bankWords = JSONArray()
                .put(bankWord(1, 100, 1)).put(bankWord(1, 101, 2)).put(bankWord(1, 102, 3))
                .put(bankWord(1, 103, 4)).put(bankWord(1, 104, 5)),
            progress = JSONArray()
                .put(progressRow(100, reps = 2, dueAt = 7000, interval = 2))
                .put(progressRow(101, reps = 3, dueAt = 9000, interval = 3))
                .put(progressRow(102, reps = 3, dueAt = 9500, interval = 3))
                .put(progressRow(103, reps = 4, dueAt = 2000, interval = 4))
                .put(progressRow(104, reps = 2, dueAt = 6000, interval = 2))
        )
        val hook = mutableListOf<String>()
        val result = db.tx { runRestore(b, WordRepository.RestoreMode.MERGE, restoreKinds = hook) }

        assertEquals(listOf("before-merge"), hook)
        assertEquals(0, result.banks)
        assertEquals(1, result.words)
        assertEquals(1, result.links)
        assertEquals("gamma/delta/epsilon 被写入；alpha/beta 保留本机", 3, result.progress)
        assertEquals(0, result.logs)
        assertEquals(0, result.bookmarks)

        fun progress(lex: Long) = db.query("SELECT * FROM progress WHERE lexicon_id=?", listOf(lex)).single()
        assertEquals("本地 reps 更大保留", 5, (progress(10)["reps"] as Number).toInt())
        assertEquals(9000L, (progress(10)["due_at"] as Number).toLong())
        assertEquals("平局且本地 due 更晚保留", 3, (progress(11)["reps"] as Number).toInt())
        assertEquals(9000L, (progress(11)["due_at"] as Number).toLong())
        assertEquals("平局但备份 due 更晚采用备份", 9500L, (progress(12)["due_at"] as Number).toLong())
        assertEquals("备份 reps 更大采用备份", 4, (progress(13)["reps"] as Number).toInt())
        assertEquals(2000L, (progress(13)["due_at"] as Number).toLong())
        val epsilonLocal = db.int("SELECT id FROM lexicon WHERE headword='epsilon'").toLong()
        assertNotEquals(104L, epsilonLocal)
        assertEquals(2, (progress(epsilonLocal)["reps"] as Number).toInt())
        assertEquals(6000L, (progress(epsilonLocal)["due_at"] as Number).toLong())

        assertEquals("合并后为无事件进度补基线锚点", 5, db.int("SELECT COUNT(*) AS n FROM learning_events WHERE kind='BASELINE'"))
        listOf(10L, 11L, 12L, 13L, epsilonLocal).forEach { lex ->
            assertTrue("词 $lex 应有事件流", journalOf(db).events("lexicon_id=?", arrayOf(lex.toString())).isNotEmpty())
        }
        assertEquals("SM2", db.query("SELECT value FROM learning_meta WHERE key='algorithm'").single()["value"])
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.Apply)
    }

    @Test fun mergeDedupesReviewLogAndSkipsIdenticalExistingEvent() {
        val after = ProgressSnapshot(2, 2.7, 4, 2, 1, 7000, 6000, 5, 0, 0.0, 0.0, 0, 0, 2, 4)
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute(
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(10,2,2.7,4,2,1,7000,6000,5,0,0,0,0,0,2,4)"
        )
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at) VALUES(7,10,1,5,0,0,4,2.7,6000)")
        db.execute(
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json,audit,revoked,duration_ms) VALUES(1,'ev1',10,1,'REVIEW',5,6000,0,7," +
                "'null','${ReviewHistory.encode(after)}','[]',0,NULL)"
        )
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)),
            progress = JSONArray().put(progressRow(100, reps = 2, dueAt = 7000, ease = 2.7, interval = 4, lapses = 1)),
            reviewLog = JSONArray().put(reviewLogRow(50, 100, 1, 6000, 5)),
            learningEvents = JSONArray().put(reviewEvent(9, "ev1", 100, 1, 5, 6000, 50, after))
        )
        val result = db.tx { runRestore(b, WordRepository.RestoreMode.MERGE) }
        assertEquals(0, result.progress)
        assertEquals("同 (词,库,时间,评级) 的本地日志被复用，不重复插入", 0, result.logs)
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM review_log"))
        assertEquals(7, db.int("SELECT id FROM review_log").toInt())
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_events"))
        assertEquals(7L, (db.query("SELECT log_id FROM learning_events WHERE event_key='ev1'").single()["log_id"] as Number).toLong())
        val events = journalOf(db).events("lexicon_id=?", arrayOf("10"))
        assertEquals(1, events.size)
        assertEquals(7L, events.single().logId)
    }

    @Test fun mergeRejectsDifferentRevisionOfSameEventAndRollsBack() {
        val after = ProgressSnapshot(2, 2.7, 4, 2, 1, 7000, 6000, 5, 0, 0.0, 0.0, 0, 0, 2, 4)
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(7,10,1,5,6000)")
        db.execute(
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json,audit,revoked,duration_ms) VALUES(1,'ev1',10,1,'REVIEW',5,6000,0,7," +
                "'null','${ReviewHistory.encode(after)}','[]',0,NULL)"
        )
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)),
            reviewLog = JSONArray().put(reviewLogRow(50, 100, 1, 6000, 5)),
            learningEvents = JSONArray().put(
                reviewEvent(9, "ev1", 100, 1, 5, 6000, 50, after, audit = "[{\"at\":9000,\"from\":5,\"to\":3}]")
            )
        )
        var message: String? = null
        db.rollbackAlways {
            try {
                runRestore(b, WordRepository.RestoreMode.MERGE)
            } catch (e: IllegalStateException) {
                message = e.message
            }
        }
        assertEquals("同一学习事件存在不同修订，合并已取消；可选择替换恢复", message)
        assertEquals("[]", db.query("SELECT audit FROM learning_events WHERE event_key='ev1'").single()["audit"])
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM review_log"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_events"))
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
    }

    @Test fun mergeMatchesFolderByNameAndTimeAndKeepsMakeupAndTagDuplicatesIdempotent() {
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(11,'beta','b')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,11,2)")
        db.execute("INSERT INTO card_folders(id,name,is_default,created_at,sort) VALUES(3,'夹A',0,2000,0)")
        db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(3,11,2001)")
        db.execute("INSERT INTO streak_makeups(day,created_at) VALUES(20000,100)")
        db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'旧')")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")).put(lexRow(101, "beta")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)).put(bankWord(1, 101, 2)),
            folders = JSONArray().put(
                JSONObject().put("id", 7).put("name", "夹A").put("is_default", 0).put("created_at", 2000).put("sort", 0)
            ),
            folderItems = JSONArray().put(
                JSONObject().put("folder_id", 7).put("lexicon_id", 101).put("created_at", 2001)
            ),
            makeups = JSONArray()
                .put(JSONObject().put("day", 20000).put("created_at", 999))
                .put(JSONObject().put("day", 20001).put("created_at", 100)),
            wordTags = JSONArray()
                .put(JSONObject().put("lexicon_id", 100).put("tag", "旧"))
                .put(JSONObject().put("lexicon_id", 100).put("tag", "新"))
        )
        val result = db.tx { runRestore(b, WordRepository.RestoreMode.MERGE) }
        assertEquals("卡片夹按名+创建时间匹配，不新建", 1, db.int("SELECT COUNT(*) AS n FROM card_folders WHERE name='夹A'"))
        assertEquals("已有夹条目不重复", 1, db.int("SELECT COUNT(*) AS n FROM folder_items"))
        assertEquals(0, result.bookmarks)
        assertEquals(2, db.int("SELECT COUNT(*) AS n FROM streak_makeups"))
        assertEquals(
            "重复补签保留原行 created_at",
            100L,
            (db.query("SELECT created_at FROM streak_makeups WHERE day=20000").single()["created_at"] as Number).toLong()
        )
        assertEquals(
            2,
            db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER)", 10L)
        )
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", 10L, "新"))
    }

    @Test fun mergePersonalContentRequiresChoiceAndHonorsIt() {
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO personal_word_content(lexicon_id,meaning,note,updated_at) VALUES(10,'本地','',40)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        val local = PersonalWordContent(meaning = "本地", note = "")
        val incoming = PersonalWordContent(meaning = "备份", note = "")
        val b = backup(
            banks = JSONArray().put(bankRow(1, "cet4")),
            lexicon = JSONArray().put(lexRow(100, "alpha")),
            bankWords = JSONArray().put(bankWord(1, 100, 1)),
            personalContent = JSONArray().put(PersonalContentCodec.encode(100, incoming, 50))
        )

        var message: String? = null
        db.rollbackAlways {
            try {
                runRestore(b, WordRepository.RestoreMode.MERGE)
            } catch (e: IllegalStateException) {
                message = e.message
            }
        }
        assertEquals("个人内容冲突未选择，请重新确认（100）", message)
        assertEquals("本地", db.query("SELECT meaning FROM personal_word_content WHERE lexicon_id=10").single()["meaning"])

        db.tx {
            runRestore(
                b, WordRepository.RestoreMode.MERGE,
                choices = mapOf(100L to PersonalContentChoice(local, incoming, useIncoming = false))
            )
        }
        assertEquals("保留本地", "本地", db.query("SELECT meaning FROM personal_word_content WHERE lexicon_id=10").single()["meaning"])
        assertEquals(40L, (db.query("SELECT updated_at FROM personal_word_content WHERE lexicon_id=10").single()["updated_at"] as Number).toLong())

        db.tx {
            runRestore(
                b, WordRepository.RestoreMode.MERGE,
                choices = mapOf(100L to PersonalContentChoice(local, incoming, useIncoming = true))
            )
        }
        assertEquals("采用备份", "备份", db.query("SELECT meaning FROM personal_word_content WHERE lexicon_id=10").single()["meaning"])
        assertEquals(50L, (db.query("SELECT updated_at FROM personal_word_content WHERE lexicon_id=10").single()["updated_at"] as Number).toLong())
    }
}
