package com.ciyi.app.data

import com.ciyi.app.core.Challenge
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.ScheduleRows

/**
 * T9（K-03/K-04）：WordRepository.restore 的事务编排原样挪到接收 [JournalDatabase] 的 internal 单元。
 * 调用方（WordRepository）负责开启/提交事务、读取算法与偏好钩子；本类不改任何合并/替换语义，
 * 仅在 JVM 上用 sqlite-jdbc 夹具可直接执行真实 SQL。个人内容/拼写/成就/每日目标/待办设置
 * 直接复用既有接收 [JournalDatabase] 的 store。
 */
internal class RestoreRunner(
    private val db: JournalDatabase,
    private val backup: BackupCodec.Backup,
    private val mode: WordRepository.RestoreMode,
    private val choices: Map<Long, PersonalContentChoice>,
    private val pending: PendingImportedSettings,
    private val currentAlgorithm: AlgoMode,
    private val plainSettings: () -> Settings,
    private val challengeStartDayPref: () -> Long,
    private val beforeRestore: (String) -> Unit,
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    private data class Seed(
        val word: String, val phonetic: String, val pos: String, val meaning: String,
        val example: String, val exampleZh: String, val mnemonic: String,
        val tier: Int?
    )

    fun execute(): WordRepository.RestoreResult {
        check(db.inTransaction) { "恢复需要事务" }
        var banksAdded = 0
        var wordsAdded = 0
        var linksAdded = 0
        var progressAdded = 0
        var logsAdded = 0
        var bookmarksAdded = 0

        val importedAlgorithm = ImportedSettings.algorithm(backup.settings, currentAlgorithm)
        check(mode != WordRepository.RestoreMode.MERGE || importedAlgorithm == currentAlgorithm) {
            "备份与当前调度算法不同，请先切换为 ${importedAlgorithm.name} 再合并，或使用替换恢复"
        }
        beforeRestore(if (mode == WordRepository.RestoreMode.REPLACE) "before-replace" else "before-merge")
        db.execute(
            "INSERT OR REPLACE INTO learning_meta(key,value) VALUES('algorithm',?)",
            listOf(importedAlgorithm.name)
        )
        db.execute("DELETE FROM study_resume")
        if (mode == WordRepository.RestoreMode.REPLACE) {
            listOf(
                "word_tags", "sense_recall_events", "sense_tags", "sense_examples", "word_senses",
                "achievement_unlocks", "learning_events", "spell_log", "streak_makeups",
                "folder_items", "card_folders", "bookmarks", "review_log", "progress",
                "bank_words", "personal_word_content", "lexicon", "banks"
            ).forEach { db.execute("DELETE FROM $it") }
        }

        val bankMap = HashMap<Long, Long>()
        for (i in 0 until backup.banks.length()) {
            val row = backup.banks.getJSONObject(i)
            val code = row.optString("code").ifBlank { "bank_" + row.optLong("id") }
            val local = bankIdByCode(code) ?: run {
                banksAdded++
                db.insert(
                    "banks",
                    linkedMapOf(
                        "code" to code,
                        "name" to row.optString("name", code),
                        "builtin" to row.optInt("builtin", 0),
                        "version" to row.optInt("version", 1),
                        "created_at" to row.optLong("created_at", now())
                    )
                )
            }
            bankMap[row.optLong("id")] = local
        }

        val lexMap = HashMap<Long, Long>()
        for (i in 0 until backup.lexicon.length()) {
            val row = backup.lexicon.getJSONObject(i)
            val headword = row.optString("headword").trim()
            if (headword.isEmpty()) continue
            val existed = lexiconIdByHeadword(headword) != null
            val local = upsertLexicon(
                Seed(
                    headword,
                    row.optString("phonetic"),
                    row.optString("pos"),
                    row.optString("meaning"),
                    row.optString("example"),
                    row.optString("example_zh"),
                    row.optString("mnemonic"),
                    row.optInt("tier", 0).takeIf { it == 1 || it == 2 }
                )
            )
            if (!existed) wordsAdded++
            lexMap[row.optLong("id")] = local
        }
        PersonalContentStore(db).restore(backup.personalContent, lexMap, choices)

        for (i in 0 until backup.bankWords.length()) {
            val row = backup.bankWords.getJSONObject(i)
            val bank = bankMap[row.optLong("bank_id")] ?: continue
            val lex = lexMap[row.optLong("lexicon_id")] ?: continue
            val inserted = insertIgnore(
                "bank_words",
                linkedMapOf("bank_id" to bank, "lexicon_id" to lex, "ord" to row.optInt("ord", 0))
            )
            if (inserted) linksAdded++
        }

        val importMoment = now()
        for (i in 0 until backup.progress.length()) {
            val row = backup.progress.getJSONObject(i)
            val lex = lexMap[row.optLong("lexicon_id")] ?: continue
            val rowState = row.optInt("state", 0)
            val rowLastReview = row.optLong("last_review_at", 0L)
            val incoming = ProgressSnapshot(
                state = rowState,
                ease = row.optDouble("ease", 2.5),
                intervalDays = row.optInt("interval_days", 0),
                reps = row.optInt("reps", 0),
                lapses = row.optInt("lapses", 0),
                // 「已学过却没有排期」的行会让队列算待复习、7 天预览却不进桶，落库前先补成真实时刻。
                dueAt = ScheduleRows.repairedDueAt(rowState, row.optLong("due_at", 0L), rowLastReview, importMoment),
                lastReviewAt = rowLastReview,
                lastGrade = row.optInt("last_grade", -1),
                fsrsState = row.optInt("fsrs_state", 0),
                fsrsStability = row.optDouble("fsrs_stability", 0.0),
                fsrsDifficulty = row.optDouble("fsrs_difficulty", 0.0),
                fsrsIntervalDays = row.optInt("fsrs_interval_days", 0),
                fsrsLastReviewAt = row.optLong("fsrs_last_review_at", 0L),
                sm2State = row.optInt("sm2_state", row.optInt("state", 0)),
                sm2IntervalDays = row.optInt("sm2_interval_days", row.optInt("interval_days", 0))
            )
            val local = snapshotOfProgress(db, lex)
            if (mode == WordRepository.RestoreMode.MERGE && local != null &&
                (local.reps > incoming.reps ||
                    (local.reps == incoming.reps && local.dueAt >= incoming.dueAt))
            ) continue
            writeProgressSnapshot(db, lex, incoming)
            progressAdded++
        }

        val eventRows = (0 until backup.learningEvents.length()).map { backup.learningEvents.getJSONObject(it) }
        val existingEvents = eventRows.mapNotNull { row ->
            val old = journalOf(db).events("event_key=?", arrayOf(row.getString("event_key"))).singleOrNull()
                ?: return@mapNotNull null
            check(
                old.wordId == lexMap[row.getLong("lexicon_id")] && old.grade == row.getInt("grade") &&
                    old.at == row.getLong("at") && old.kind.name == row.getString("kind") &&
                    old.bankId == (if (row.getLong("bank_id") < 0) -1L else bankMap[row.getLong("bank_id")]) &&
                    old.useFsrs == (row.getInt("use_fsrs") == 1) &&
                    old.before == ReviewHistory.decode(row.getString("before_json")) &&
                    old.after == ReviewHistory.decode(row.getString("after_json")) &&
                    old.revoked == (row.getInt("revoked") == 1) && old.audit == row.getString("audit") &&
                    old.durationMs == if (row.isNull("duration_ms")) null else row.getLong("duration_ms")
            ) {
                "同一学习事件存在不同修订，合并已取消；可选择替换恢复"
            }
            row.getString("event_key") to old
        }.toMap()
        val eventsByLog = eventRows.filter { !it.isNull("log_id") }.associateBy { it.getLong("log_id") }
        val logMap = HashMap<Long, Long>()
        val usedLogIds = HashSet<Long>()
        for (i in 0 until backup.reviewLog.length()) {
            val row = backup.reviewLog.getJSONObject(i)
            val lex = lexMap[row.optLong("lexicon_id")] ?: continue
            val sourceBank = row.optLong("bank_id")
            val bank = if (sourceBank < 0) -1L else bankMap[sourceBank] ?: error("复习记录引用了不存在的词库")
            val at = row.optLong("at", 0L)
            val grade = row.optInt("grade", 0)
            val oldId = row.optLong("id", -1)
            val sourceEvent = eventsByLog[oldId]
            val existing = sourceEvent?.let { existingEvents[it.getString("event_key")] }
            if (existing?.logId != null) {
                logMap[oldId] = existing.logId
                usedLogIds.add(existing.logId)
                continue
            }
            if (mode == WordRepository.RestoreMode.MERGE) {
                val matchId = matchingLog(lex, bank, at, grade, sourceEvent == null, usedLogIds)
                if (matchId != null) {
                    if (oldId > 0) {
                        logMap[oldId] = matchId
                        usedLogIds.add(matchId)
                    }
                    continue
                }
            }
            val insertedLog = db.insert(
                "review_log",
                linkedMapOf(
                    "lexicon_id" to lex,
                    "bank_id" to bank,
                    "grade" to grade,
                    "prev_state" to row.optInt("prev_state", 0),
                    "prev_interval" to row.optInt("prev_interval", 0),
                    "new_interval" to row.optInt("new_interval", 0),
                    "ease" to row.optDouble("ease", 2.5),
                    "at" to at
                )
            )
            if (oldId > 0) {
                logMap[oldId] = insertedLog
                usedLogIds.add(insertedLog)
            }
            logsAdded++
        }
        journalOf(db).restore(backup.learningEvents, lexMap, bankMap, logMap,
            mode == WordRepository.RestoreMode.MERGE)
        SpellingStore(db).restore(backup.spellLog, lexMap, bankMap)
        for (i in 0 until backup.makeups.length()) {
            val row = backup.makeups.getJSONObject(i)
            db.execute(
                "INSERT OR IGNORE INTO streak_makeups(day,created_at) VALUES(?,?)",
                listOf(row.getLong("day"), row.getLong("created_at"))
            )
        }
        if (mode == WordRepository.RestoreMode.MERGE) {
            val store = journalOf(db)
            for (progressRow in db.query("SELECT lexicon_id FROM progress")) {
                val word = (progressRow.getValue("lexicon_id") as Number).toLong()
                if (store.events("lexicon_id=?", arrayOf(word.toString())).isEmpty()) {
                    store.append(word, -1, ReviewHistory.Kind.BASELINE, baseline = snapshotOfProgress(db, word))
                }
            }
        }

        val folderMap = HashMap<Long, Long>()
        val matchedFolders = HashSet<Long>()
        for (i in 0 until backup.folders.length()) {
            val row = backup.folders.getJSONObject(i)
            val name = row.optString("name").trim().take(24).ifBlank { MigrationV5.DEFAULT_FOLDER_NAME }
            val isDefault = row.optInt("is_default", 0) == 1
            val createdAt = row.optLong("created_at", 0L)
            val matched = if (mode == WordRepository.RestoreMode.MERGE) {
                matchingFolder(name, createdAt, matchedFolders)
            } else null
            val local = matched ?: db.insert(
                "card_folders",
                linkedMapOf(
                    "name" to name,
                    "is_default" to 0,
                    "created_at" to createdAt,
                    "sort" to row.optLong("sort", 0L)
                )
            )
            if (isDefault && mode == WordRepository.RestoreMode.REPLACE) {
                db.execute("UPDATE card_folders SET is_default=0")
                db.execute("UPDATE card_folders SET is_default=1 WHERE id=?", listOf(local))
            }
            folderMap[row.optLong("id")] = local
            matchedFolders.add(local)
        }
        if (!hasDefaultFolder()) {
            val first = folderMap.values.minOrNull()
            if (first != null) {
                db.execute("UPDATE card_folders SET is_default=1 WHERE id=?", listOf(first))
            } else {
                defaultFolderId()
            }
        }
        for (i in 0 until backup.folderItems.length()) {
            val row = backup.folderItems.getJSONObject(i)
            val folder = folderMap[row.optLong("folder_id")] ?: continue
            val lex = lexMap[row.optLong("lexicon_id")] ?: continue
            val inserted = insertIgnore(
                "folder_items",
                linkedMapOf(
                    "folder_id" to folder,
                    "lexicon_id" to lex,
                    "created_at" to row.optLong("created_at", now())
                )
            )
            if (inserted) bookmarksAdded++
        }
        if (backup.bookmarks.length() > 0) {
            val target = defaultFolderId()
            for (i in 0 until backup.bookmarks.length()) {
                val row = backup.bookmarks.getJSONObject(i)
                val lex = lexMap[row.optLong("lexicon_id")] ?: continue
                val inserted = insertIgnore(
                    "folder_items",
                    linkedMapOf(
                        "folder_id" to target,
                        "lexicon_id" to lex,
                        "created_at" to row.optLong("created_at", now())
                    )
                )
                if (inserted) bookmarksAdded++
            }
        }
        val projectedAt = now()
        val restoredSettings = ImportedSettings.merge(plainSettings(), pending.settings)
        val challengeStart = pending.challengeStartDay.takeIf { it >= 0L } ?: challengeStartDayPref()
        val wordIds = DailyGoalStore(db).wordIdsByDay(
            restoredSettings.dayBoundaryHour, sinceAt = 0L, untilAt = projectedAt
        )
        val challenge = Challenge.progress(
            wordIdsByDay = wordIds,
            enabled = restoredSettings.challengeEnabled,
            startDay = challengeStart,
            days = restoredSettings.challengeDays,
            targetWords = restoredSettings.challengeTargetWords,
            today = DailyGoal.epochDay(projectedAt, restoredSettings.dayBoundaryHour)
        )
        val achievements = AchievementStore(db)
        achievements.restore(backup.achievements, replace = mode == WordRepository.RestoreMode.REPLACE)
        achievements.project(restoredSettings.dayBoundaryHour, projectedAt, challenge.met)
        restoreContexts(backup, lexMap)
        clearUndoHistory(db)
        PendingSettingsStore(db).stage(pending)
        return WordRepository.RestoreResult(
            banksAdded, wordsAdded, linksAdded, progressAdded, logsAdded, bookmarksAdded
        )
    }

    private fun insertIgnore(table: String, values: Map<String, Any?>): Boolean {
        db.execute(
            "INSERT OR IGNORE INTO $table(${values.keys.joinToString()}) " +
                "VALUES(${values.keys.joinToString { "?" }})",
            values.values.toList()
        )
        return (db.query("SELECT changes() AS n").single().getValue("n") as Number).toInt() == 1
    }

    private fun lexiconIdByHeadword(headword: String): Long? =
        db.query("SELECT id FROM lexicon WHERE headword=? COLLATE NOCASE", listOf(headword))
            .firstOrNull()?.let { (it.getValue("id") as Number).toLong() }

    private fun upsertLexicon(seed: Seed): Long {
        val existing = lexiconIdByHeadword(seed.word)
        val tier = seed.tier ?: if (seed.phonetic.isNotBlank() && seed.meaning.isNotBlank() &&
            seed.example.isNotBlank() && seed.exampleZh.isNotBlank()
        ) 1 else 2
        if (existing != null) {
            // 只在原字段为空时补充，避免低质量导入覆盖已有完整内容
            db.execute(
                """UPDATE lexicon SET
                     phonetic = CASE WHEN trim(phonetic)='' THEN ? ELSE phonetic END,
                     pos = CASE WHEN trim(pos)='' THEN ? ELSE pos END,
                     meaning = CASE WHEN trim(meaning)='' THEN ? ELSE meaning END,
                     example = CASE WHEN trim(example)='' THEN ? ELSE example END,
                     example_zh = CASE WHEN trim(example_zh)='' THEN ? ELSE example_zh END,
                     mnemonic = CASE WHEN trim(mnemonic)='' THEN ? ELSE mnemonic END,
                     tier = CASE WHEN tier > ? THEN ? ELSE tier END
                   WHERE id=?""".trimIndent(),
                listOf(seed.phonetic, seed.pos, seed.meaning, seed.example, seed.exampleZh, seed.mnemonic,
                    tier, tier, existing)
            )
            return existing
        }
        return db.insert(
            "lexicon",
            linkedMapOf(
                "headword" to seed.word, "phonetic" to seed.phonetic, "pos" to seed.pos,
                "meaning" to seed.meaning, "example" to seed.example, "example_zh" to seed.exampleZh,
                "mnemonic" to seed.mnemonic, "tier" to tier
            )
        )
    }

    private fun restoreContexts(backup: BackupCodec.Backup, lexMap: HashMap<Long, Long>) {
        for (i in 0 until backup.senses.length()) {
            val row = backup.senses.getJSONObject(i)
            val localLex = lexMap[row.optLong("lexicon_id", -1)] ?: continue
            db.execute(
                "INSERT OR IGNORE INTO word_senses(id,lexicon_id,position,pos,definition,source,created_at) " +
                    "VALUES(?,?,?,?,?,?,?)",
                listOf(row.getString("id"), localLex, row.optInt("position", 0),
                    row.optString("pos", ""), row.optString("definition", ""),
                    row.optString("source", ""), row.optLong("created_at", 0))
            )
        }
        for (i in 0 until backup.examples.length()) {
            val row = backup.examples.getJSONObject(i)
            db.execute(
                "INSERT OR IGNORE INTO sense_examples(id,sense_id,position,text,translation,source) " +
                    "VALUES(?,?,?,?,?,?)",
                listOf(row.getString("id"), row.getString("sense_id"), row.optInt("position", 0),
                    row.optString("text", ""), row.optString("translation", ""), row.optString("source", ""))
            )
        }
        for (i in 0 until backup.senseTags.length()) {
            val row = backup.senseTags.getJSONObject(i)
            db.execute(
                "INSERT OR IGNORE INTO sense_tags(sense_id,tag) VALUES(?,?)",
                listOf(row.getString("sense_id"), row.getString("tag"))
            )
        }
        for (i in 0 until backup.senseRecalls.length()) {
            val row = backup.senseRecalls.getJSONObject(i)
            val localLex = lexMap[row.optLong("lexicon_id", -1)] ?: continue
            val rawSource = row.optString("source", RecallSource.AUTO)
            val source = if (rawSource in RecallSource.ALL) rawSource else RecallSource.AUTO
            db.execute(
                "INSERT OR IGNORE INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,duration_ms,revoked,source) " +
                    "VALUES(?,?,?,?,?,?,?,?)",
                listOf(row.getString("event_key"), row.getString("sense_id"), localLex,
                    row.optInt("grade", 0), row.optLong("at", 0), row.optLong("duration_ms", 0),
                    row.optInt("revoked", 0), source)
            )
        }
        for (i in 0 until backup.wordTags.length()) {
            val row = backup.wordTags.getJSONObject(i)
            val localLex = lexMap[row.optLong("lexicon_id", -1)] ?: continue
            db.execute(
                "INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(?,?)",
                listOf(localLex, row.getString("tag"))
            )
        }
    }

    private fun matchingFolder(name: String, createdAt: Long, used: Set<Long>): Long? {
        for (row in db.query(FolderQueries.MATCH_FOLDER, listOf(name, createdAt))) {
            val id = (row.getValue("id") as Number).toLong()
            if (id !in used) return id
        }
        return null
    }

    private fun hasDefaultFolder(): Boolean =
        db.query("SELECT 1 FROM card_folders WHERE is_default=1 LIMIT 1").isNotEmpty()

    private fun defaultFolderId(): Long {
        val row = db.query("SELECT id,is_default FROM card_folders ORDER BY is_default DESC, id LIMIT 1")
            .firstOrNull()
        if (row != null) {
            val id = (row.getValue("id") as Number).toLong()
            if ((row.getValue("is_default") as Number).toInt() != 1) {
                db.execute(FolderQueries.SET_DEFAULT, listOf(id, id))
            }
            return id
        }
        return db.insert(
            "card_folders",
            linkedMapOf(
                "name" to MigrationV5.DEFAULT_FOLDER_NAME,
                "is_default" to 1,
                "created_at" to now(),
                "sort" to 0
            )
        )
    }

    private fun bankIdByCode(code: String): Long? =
        db.query("SELECT id FROM banks WHERE code=?", listOf(code))
            .firstOrNull()?.let { (it.getValue("id") as Number).toLong() }

    private fun matchingLog(
        lexiconId: Long, bankId: Long, at: Long, grade: Int,
        allowBound: Boolean, used: Set<Long>
    ): Long? {
        val boundFilter = if (allowBound) "" else
            "AND id NOT IN (SELECT log_id FROM learning_events WHERE log_id IS NOT NULL)"
        val rows = db.query(
            """SELECT id FROM review_log
               WHERE lexicon_id=? AND bank_id=? AND at=? AND grade=?
                 $boundFilter
               ORDER BY id""",
            listOf(lexiconId, bankId, at, grade)
        )
        for (row in rows) {
            val id = (row.getValue("id") as Number).toLong()
            if (id !in used) return id
        }
        return null
    }
}
