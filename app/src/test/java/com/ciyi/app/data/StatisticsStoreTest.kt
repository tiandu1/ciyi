package com.ciyi.app.data

import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.ScheduleRows
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.time.LocalDate
import java.time.ZoneId

class StatisticsStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: StatisticsStore
    private var sequence = 0
    private val utc = ZoneId.of("UTC")
    private val day = LocalDate.of(2026, 11, 16)

    @Before fun setup() {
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
                    // Match Android rawQuery, including its numeric-versus-text binding pitfalls.
                    args.forEachIndexed { index, value -> statement.setString(index + 1, value?.toString()) }
                    statement.executeQuery().use { result -> buildList {
                        while (result.next()) add((1..result.metaData.columnCount).associate {
                            result.metaData.getColumnName(it) to result.getObject(it)
                        })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV6.CREATE_V6 + MigrationV9.CREATE_V9 +
            MigrationV13.CREATE_V13 + MigrationV14.CREATE_V14).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(1,'a','Alpha',1),(2,'b','Beta',1),(3,'c','Empty',1)")
        store = StatisticsStore(db)
    }

    @After fun close() { connection.close() }

    private fun at(date: LocalDate = day, hour: Int = 9, zone: ZoneId = utc): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun report(
        bankId: Long? = null,
        coreOnly: Boolean = false,
        boundaryHour: Int = 0,
        days: Int = 3,
        now: Long = at(hour = 12),
        zone: ZoneId = utc,
        masteryDays: Int = 21,
    ) = store.report(bankId, coreOnly, boundaryHour, days, now, zone, masteryDays)

    private fun word(id: Long, tier: Int = 1, banks: List<Long> = listOf(1)) {
        db.execute("INSERT INTO lexicon(id,headword,tier) VALUES(?,?,?)", listOf(id, "word$id", tier))
        banks.forEach { bank ->
            db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(?,?,?)", listOf(bank, id, id))
        }
    }

    private fun recall(senseId: String, wordId: Long, source: String = RecallSource.AUTO, revoked: Int = 0, key: String = senseId) {
        db.execute("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,source,revoked) VALUES(?,?,?,5,?,?,?)",
            listOf("k-$key", senseId, wordId, 1000L, source, revoked))
    }

    @Test fun contextRecallSummaryAggregatesScopedAndExcludesRevoked() {
        word(1, tier = 1, banks = listOf(1))
        word(2, tier = 1, banks = listOf(1))
        word(3, tier = 1, banks = listOf(2)) // 别的词库
        recall("s1", 1)
        recall("s2", 1)
        recall("s3", 2, source = RecallSource.MANUAL)
        recall("s4", 3) // 不在 bank 1
        recall("s5", 2, revoked = 1) // 已撤销
        val summary = store.report(1L, false, 0, now = at(hour = 12), zone = utc).contextRecall
        // bank 1 内有效：s1,s2,s3 = 3 事件、3 义项、2 词；手动 1（s3）。s4 越库、s5 撤销都不计。
        assertEquals(3, summary.events)
        assertEquals(3, summary.senses)
        assertEquals(2, summary.words)
        assertEquals(1, summary.manualEvents)
    }

    @Test fun contextRecallSummaryZeroWhenNoEvents() {
        word(1)
        val summary = store.report(1L, false, 0, now = at(hour = 12), zone = utc).contextRecall
        assertEquals(0, summary.events)
    }

    private fun progress(id: Long, state: Int = 2, interval: Int = 1, due: Long = 0, lapses: Int = 0) {
        db.execute("INSERT INTO progress(lexicon_id,state,interval_days,due_at,lapses) VALUES(?,?,?,?,?)",
            listOf(id, state, interval, due, lapses))
    }

    private fun log(
        word: Long = 1,
        bank: Long = 1,
        grade: Int = Sm2.GRADE_GOOD,
        previous: Int = 0,
        time: Long = at(),
    ): Long = db.insert("review_log", linkedMapOf(
        "lexicon_id" to word, "bank_id" to bank, "grade" to grade, "prev_state" to previous, "at" to time,
    ))

    private fun event(
        word: Long = 1,
        bank: Long = 1,
        kind: String = "REVIEW",
        time: Long = at(),
        revoked: Int = 0,
        duration: Long? = null,
        logId: Long? = null,
        grade: Int = Sm2.GRADE_GOOD,
    ): Long = db.insert("learning_events", linkedMapOf(
        "event_key" to "event${++sequence}", "lexicon_id" to word, "bank_id" to bank, "kind" to kind,
        "grade" to grade, "at" to time, "use_fsrs" to 0, "log_id" to logId,
        "before_json" to "null", "after_json" to "null", "audit" to "[]", "revoked" to revoked,
        "duration_ms" to duration,
    ))

    private fun spelling(
        word: Long = 1,
        bank: Long = 1,
        time: Long = at(),
        correct: Int = 0,
        revealed: Int = 0,
    ) {
        db.insert("spell_log", linkedMapOf(
            "attempt_key" to "spell${++sequence}", "lexicon_id" to word, "bank_id" to bank,
            "correct" to correct, "revealed" to revealed, "elapsed_ms" to 600_000, "at" to time,
        ))
    }

    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }

    private fun journal(): LearningJournal {
        val snapshots = mutableMapOf<Long, ProgressSnapshot?>()
        return LearningJournal(db, { snapshots[it] }) { id, snapshot -> snapshots[id] = snapshot }
    }

    private fun entry(event: ReviewHistory.Event) = UndoEntry(
        event.wordId, event.bankId, event.logId ?: -event.id, event.at, "word", event.before, event.key
    )

    @Test fun multipleDaysAndGradesRemainSeparateAndRecallExcludesFirstEncounters() {
        word(1)
        word(2)
        log(grade = 1, time = at(day.minusDays(2)))
        log(grade = 3, previous = 1, time = at(day.minusDays(2)))
        log(grade = 5, previous = 2, time = at(day.minusDays(1)))
        log(word = 2, grade = 3, time = at(day.minusDays(1)))
        log(grade = 1, previous = 2)
        log(grade = 3, previous = 1)
        log(grade = 5, previous = 2)
        log(word = 2, grade = 5)
        assertEquals(listOf(
            StatisticsDay(day.minusDays(2).toEpochDay(), newCount = 1, reviewCount = 1, distinctWords = 1,
                gradeAgain = 1, gradeHard = 1, recallHard = 1),
            StatisticsDay(day.minusDays(1).toEpochDay(), newCount = 1, reviewCount = 1, distinctWords = 2,
                gradeHard = 1, gradeGood = 1, recallGood = 1),
            StatisticsDay(day.toEpochDay(), newCount = 1, reviewCount = 3, distinctWords = 2,
                gradeAgain = 1, gradeHard = 1, gradeGood = 2, recallAgain = 1, recallHard = 1, recallGood = 1),
        ), report().days)
    }

    @Test fun lifetimeWordsDeduplicateAcrossDaysBanksAndEventAndLegacySources() {
        word(1, banks = listOf(1, 2))
        word(2)
        word(3)
        val older = at(day.minusDays(2))
        event(logId = log(time = older), time = older)
        event(bank = 2, kind = "PRACTICE", time = at(day.minusDays(1)))
        log(bank = 2)
        event(word = 2)
        log(word = 3)
        val actual = report()
        assertEquals(listOf(1, 1, 3), actual.days.map { it.distinctWords })
        assertEquals(3, actual.lifetimeWords) // Neither five daily words nor six source rows.
        assertTrue(db.query("SELECT lexicon_id FROM progress").isEmpty())
    }

    @Test fun lifetimeWordsIncludeHistoryBeyond188DaysAndDoNotCountProgressOnlyWords() {
        for (id in 1L..4L) word(id)
        event(time = at(day.minusDays(400)))
        event(word = 2, kind = "PRACTICE", time = at(day.minusDays(250)))
        log(word = 3, time = at(day.minusDays(189)))
        progress(4, interval = 90)
        val actual = report(days = 188)
        assertTrue(actual.days.all { it == StatisticsDay(it.epochDay) })
        assertEquals(3, actual.lifetimeWords)
        assertEquals(3, report(days = 1).lifetimeWords)
        assertEquals(3, report(days = 500).lifetimeWords)
        assertEquals(3, store.report(null, false, 0, now = at(hour = 12), zone = utc).lifetimeWords)
        assertEquals(1, db.query("SELECT lexicon_id FROM progress WHERE state>0").size)
        assertTrue(db.query("SELECT lexicon_id FROM progress WHERE lexicon_id=2").isEmpty())
    }

    @Test fun lifetimeWordsIgnoreBankCoreAndMembershipIncludingDeletedBanksAndOrphanLegacyLogs() {
        word(1)
        word(2, tier = 2, banks = listOf(2))
        word(3, banks = emptyList())
        word(4, banks = listOf(999))
        word(6, banks = emptyList())
        event()
        event(word = 2, bank = 2, kind = "PRACTICE")
        event(word = 3, bank = -1)
        event(word = 4, bank = 999, kind = "PRACTICE")
        log(word = 5, bank = -1, time = at(day.minusDays(400))) // No lexicon or membership remains.
        log(word = 6, bank = 2, time = at(day.minusDays(200)))
        val actual = report()
        assertEquals(4, actual.days.last().distinctWords)
        assertEquals(2, actual.coverage.sumOf { it.total })
        assertEquals(6, actual.lifetimeWords)
        assertEquals(1, report(bankId = 1, coreOnly = true).days.last().distinctWords)
        assertEquals(0, report(bankId = 2, coreOnly = true).days.last().distinctWords)
        listOf(null, 1L, 2L, -1L, 999L, 9999L).forEach { bank ->
            listOf(false, true).forEach { core ->
                assertEquals("bank=$bank coreOnly=$core", 6,
                    report(bankId = bank, coreOnly = core).lifetimeWords)
            }
        }
    }

    @Test fun lifetimeWordsExcludeRevokedSystemSpellingAndFutureIdentitiesButIncludeExactlyNow() {
        val now = at(hour = 12)
        (listOf(1L, 2L, 3L, 20L) + (10L..14L) + (30L..32L) + (40L..43L)).forEach { word(it) }
        listOf("SWITCH", "RESET", "SOFTEN", "BASELINE").forEachIndexed { index, kind ->
            event(word = 10L + index, kind = kind)
        }
        event(word = 14, kind = "RESET", logId = log(word = 14))
        spelling(word = 20)
        event(word = 30, revoked = 1, logId = log(word = 30))
        event(word = 31, kind = "PRACTICE", revoked = 1)
        event(word = 32, revoked = 1)
        event(word = 40, time = now + 1, logId = log(word = 40, time = now + 1))
        event(word = 41, kind = "PRACTICE", time = now + 1)
        log(word = 42, time = now + 1)
        // A linked log is not legacy even when its owning event is outside the time cutoff.
        event(word = 43, time = now + 1, logId = log(word = 43))
        assertEquals(0, report(now = now).lifetimeWords)
        event(word = 1, time = now, logId = log(word = 1, time = now))
        event(word = 2, kind = "PRACTICE", time = now)
        log(word = 3, time = now)
        assertEquals(3, report(now = now).lifetimeWords)
        assertEquals(7, report(now = now + 1).lifetimeWords)
    }

    @Test fun legacyLogsWithoutAnyEventsStillContributeRecognitionAndWords() {
        word(1)
        log(grade = 3)
        log(grade = 5, previous = 2)
        assertTrue(db.query("SELECT id FROM learning_events").isEmpty())
        assertEquals(StatisticsDay(day.toEpochDay(), newCount = 1, reviewCount = 1, distinctWords = 1,
            gradeHard = 1, gradeGood = 1, recallGood = 1), report(days = 1).days.single())
    }

    @Test fun linkedEventsNeverDoubleAttemptsAndWordUnionDeduplicatesRepeatsAcrossBanksPerDay() {
        word(1, banks = listOf(1, 2))
        word(2, banks = listOf(2))
        val first = log()
        event(logId = first, duration = 1_000)
        val second = log(bank = 2, previous = 2, grade = 3)
        event(bank = 2, logId = second, duration = 1_000, grade = 3)
        event(bank = 2, kind = "PRACTICE", duration = 1_000)
        event(word = 2, bank = 2, kind = "PRACTICE", duration = 1_000)
        log(time = at(day.minusDays(1)))
        val actual = report()
        assertEquals(1, actual.days[1].distinctWords)
        assertEquals(StatisticsDay(day.toEpochDay(), newCount = 1, reviewCount = 1, practiceCount = 2,
            distinctWords = 2, activeSeconds = 4, gradeHard = 1, gradeGood = 1, recallHard = 1), actual.days.last())
        assertEquals(1, report(bankId = 1).days.last().distinctWords)
        assertEquals(2, report(bankId = 2).days.last().distinctWords)
    }

    @Test fun unlinkedReviewEventSuppliesGoalWordsAndTimeButDoesNotInventRecognitionAttempts() {
        word(1)
        event(duration = 1_500)
        assertEquals(StatisticsDay(day.toEpochDay(), distinctWords = 1, activeSeconds = 1),
            report(days = 1).days.single())
    }

    @Test fun linkedRevokedLogsAreDefensivelyExcludedAlongWithRevokedEvents() {
        word(1)
        val staleLog = log(previous = 2, grade = 1)
        event(logId = staleLog, revoked = 1, duration = 60_000)
        event(word = 2, revoked = 1, duration = 60_000)
        event(word = 3, kind = "PRACTICE", revoked = 1, duration = 60_000)
        assertEquals(StatisticsDay(day.toEpochDay()), report(days = 1).days.single())
        assertEquals(0, report().lifetimeWords)
        assertEquals(1, db.query("SELECT id FROM review_log").size) // Reporting does not repair/mutate it.
    }

    @Test fun practiceCountsButSystemEventsNeverSupplyAttemptsWordsOrTime() {
        word(1)
        event(kind = "PRACTICE", grade = 1, duration = 2_500)
        event(kind = "PRACTICE", grade = 3, duration = 2_500)
        listOf("SWITCH", "RESET", "SOFTEN", "BASELINE").forEachIndexed { index, kind ->
            event(word = 10L + index, kind = kind, duration = 120_000)
        }
        assertEquals(StatisticsDay(day.toEpochDay(), practiceCount = 2, distinctWords = 1, activeSeconds = 5),
            report(days = 1).days.single())
    }

    @Test fun spellingHasItsOwnCorrectAndRevealedCountsWithoutGoalWordsOrTime() {
        word(1)
        spelling(time = at(day.minusDays(1)), correct = 1)
        spelling(correct = 1)
        spelling()
        spelling(revealed = 1)
        assertEquals(listOf(
            StatisticsDay(day.minusDays(1).toEpochDay(), spellingCount = 1, spellingCorrect = 1),
            StatisticsDay(day.toEpochDay(), spellingCount = 3, spellingCorrect = 1, spellingRevealed = 1),
        ), report(days = 2).days)
    }

    @Test fun unmeasuredAndMeasuredZeroAreDifferentAndDoNotBleedBetweenDays() {
        word(1)
        log(time = at(day.minusDays(2)))
        event(time = at(day.minusDays(1)))
        event(kind = "PRACTICE", duration = 0)
        val actual = report().days
        assertNull(actual[0].activeSeconds)
        assertNull(actual[1].activeSeconds)
        assertEquals(0, actual[2].activeSeconds)
    }

    @Test fun activeTimeCapsEachEventRatherThanTheWholeDay() {
        event(duration = 30 * 60_000L)
        event(kind = "PRACTICE", duration = StudyTime.MAX_ITEM_MILLIS + 1)
        assertEquals(240, report(days = 1).days.single().activeSeconds)
    }

    @Test fun millisecondsAreSummedBeforeOneTruncationPerBusinessDay() {
        event(time = at(day.minusDays(1)), duration = 999)
        event(duration = 1_999)
        event(kind = "PRACTICE", duration = 1_999)
        event(duration = 1_999)
        val actual = report(days = 2).days
        assertEquals(0, actual.first().activeSeconds)
        assertEquals(5, actual.last().activeSeconds)
    }

    @Test fun historicalCountsFilterActionBankEvenAfterMembershipMovesOrDisappears() {
        word(1, banks = listOf(2))
        word(2, banks = emptyList())
        event(logId = log(), duration = 1_000)
        event(word = 2, kind = "PRACTICE", duration = 1_000)
        spelling(correct = 1)
        // The word now belongs to bank 2, but this action occurred in the deleted-bank scope (-1).
        log(bank = -1, previous = 2)
        event(bank = -1, kind = "PRACTICE")
        spelling(bank = -1, revealed = 1)
        assertEquals(StatisticsDay(day.toEpochDay(), newCount = 1, practiceCount = 1,
            spellingCount = 1, spellingCorrect = 1, distinctWords = 2, activeSeconds = 2, gradeGood = 1),
            report(bankId = 1, days = 1).days.single())
        assertEquals(StatisticsDay(day.toEpochDay()), report(bankId = 2, days = 1).days.single())
        assertEquals(1, report(bankId = -1, days = 1).days.single().reviewCount)
        assertEquals(2, report(days = 1).days.single().practiceCount)
        assertEquals(2, report(days = 1).days.single().spellingCount)
    }

    @Test fun coreOnlyFiltersEveryHistoricalSourceByLexiconTierNotMembership() {
        word(1, banks = emptyList())
        word(2, tier = 2)
        for (id in 1L..2L) {
            event(word = id, logId = log(word = id), duration = 1_000)
            event(word = id, kind = "PRACTICE", duration = 1_000)
            spelling(word = id, correct = 1)
        }
        assertEquals(StatisticsDay(day.toEpochDay(), newCount = 1, practiceCount = 1, spellingCount = 1,
            spellingCorrect = 1, distinctWords = 1, activeSeconds = 2, gradeGood = 1),
            report(bankId = 1, coreOnly = true, days = 1).days.single())
        assertEquals(2, report(bankId = 1, days = 1).days.single().newCount)
        assertEquals(4, report(bankId = 1, days = 1).days.single().activeSeconds)
    }

    @Test fun selectedRangeIsInclusiveAtStartAndNowButExcludesOlderAndFutureActions() {
        word(1)
        val start = at(day.minusDays(1), 0)
        val now = at(hour = 12)
        listOf(start - 1, start, now, now + 1, at(day.plusDays(1))).forEach { time ->
            event(logId = log(time = time), time = time, duration = 1_000)
            event(kind = "PRACTICE", time = time, duration = 1_000)
            spelling(time = time, correct = 1)
        }
        val actual = report(days = 2, now = now).days
        assertEquals(listOf(1, 1), actual.map { it.newCount })
        assertEquals(listOf(1, 1), actual.map { it.practiceCount })
        assertEquals(listOf(1, 1), actual.map { it.spellingCount })
        assertEquals(listOf(1, 1), actual.map { it.distinctWords })
        assertEquals(listOf(2, 2), actual.map { it.activeSeconds })
    }

    @Test fun emptyDatabaseZeroFillsTheDefault182DaysAndSevenForecastDays() {
        val actual = store.report(null, false, 0, now = at(hour = 12), zone = utc)
        assertEquals((day.toEpochDay() - 181..day.toEpochDay()).map { StatisticsDay(it) }, actual.days)
        assertEquals(List(7) { DayCount(at(day.plusDays(it.toLong()), 0), 0) }, actual.forecast)
        assertEquals(listOf(
            StatisticsCoverage(1, "Alpha", 0, 0, 0, 0),
            StatisticsCoverage(2, "Beta", 0, 0, 0, 0),
            StatisticsCoverage(3, "Empty", 0, 0, 0, 0),
        ), actual.coverage)
        assertEquals(0, actual.leechCount)
        assertEquals(0, actual.lifetimeWords)
    }

    @Test fun unknownBankIsNotMistakenForAllBanks() {
        word(1)
        progress(1, due = at(), lapses = 8)
        log()
        val actual = report(bankId = 999, days = 1)
        assertEquals(listOf(StatisticsDay(day.toEpochDay())), actual.days)
        assertTrue(actual.coverage.isEmpty())
        assertTrue(actual.forecast.all { it.count == 0 })
        assertEquals(0, actual.leechCount)
    }

    @Test fun coverageIsAMutuallyExclusivePartitionForAllCurrentAndCoreScopes() {
        word(1) // Missing progress is unlearned.
        word(2)
        progress(2, state = 0, interval = 90) // Interval alone cannot mean mastered.
        word(3)
        progress(3, state = 1, interval = 20)
        word(4, banks = listOf(1, 2))
        progress(4, interval = 21)
        word(5, tier = 2)
        progress(5, interval = 90)
        word(6, tier = 2, banks = listOf(2))
        val actual = report().coverage
        assertEquals(listOf(
            StatisticsCoverage(1, "Alpha", 5, 2, 1, 2),
            StatisticsCoverage(2, "Beta", 2, 1, 0, 1),
            StatisticsCoverage(3, "Empty", 0, 0, 0, 0),
        ), actual)
        actual.forEach { assertEquals(it.total, it.unlearned + it.learning + it.mastered) }
        assertEquals(listOf(actual[0]), report(bankId = 1).coverage)
        assertEquals(listOf(
            StatisticsCoverage(1, "Alpha", 4, 2, 1, 1),
            StatisticsCoverage(2, "Beta", 1, 0, 0, 1),
            StatisticsCoverage(3, "Empty", 0, 0, 0, 0),
        ), report(coreOnly = true).coverage)
        assertEquals(StatisticsCoverage(1, "Alpha", 5, 2, 2, 1),
            report(bankId = 1, masteryDays = 22).coverage.single())
        assertEquals(StatisticsCoverage(1, "Alpha", 4, 2, 0, 2),
            report(bankId = 1, coreOnly = true, masteryDays = 20).coverage.single())
    }

    @Test fun coverageChangesWithMembershipNotPastActionsAndKeepsEmptyCoreBanks() {
        word(1)
        progress(1, interval = 30)
        word(2, tier = 2, banks = listOf(2))
        log()
        db.execute("DELETE FROM bank_words WHERE lexicon_id=1")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(2,1,1)")
        val actual = report()
        assertEquals(StatisticsCoverage(1, "Alpha", 0, 0, 0, 0), actual.coverage[0])
        assertEquals(StatisticsCoverage(2, "Beta", 2, 1, 0, 1), actual.coverage[1])
        assertEquals(1, report(bankId = 1).days.last().newCount)
        db.execute("DELETE FROM bank_words WHERE lexicon_id=1")
        assertEquals(StatisticsCoverage(2, "Beta", 0, 0, 0, 0),
            report(bankId = 2, coreOnly = true).coverage.single())
    }

    @Test fun forecastIncludesOverdueAndLaterTodayAndUsesExclusiveSevenDayHorizon() {
        val start = at(hour = 0)
        val tomorrow = at(day.plusDays(1), 0)
        val horizon = at(day.plusDays(7), 0)
        val dueTimes = listOf(start - 1, start, at(hour = 23), tomorrow - 1, tomorrow, horizon - 1, horizon, 0L)
        dueTimes.forEachIndexed { index, due ->
            val id = index + 1L
            word(id, banks = listOf(1, 2))
            progress(id, due = due)
        }
        word(20)
        progress(20, state = 0, due = start)
        val actual = report().forecast
        assertEquals(listOf(4, 1, 0, 0, 0, 0, 1), actual.map { it.count })
        assertEquals(List(7) { at(day.plusDays(it.toLong()), 0) }, actual.map { it.dayStart })
        assertEquals(actual, report(bankId = 1).forecast)
        assertEquals(actual, report(bankId = 2).forecast)
    }

    @Test fun unscheduledLearnedRowIsVisibleToTheQueueButInNoForecastBucket() {
        // 缺陷取证：state>0 而 due_at<=0 的行（只能来自畸形备份）在队列侧算「已到期」，
        // 预览侧却因为 `due_at>0` 的前置条件一个桶都不进 —— 同一屏会「待复习 1 · 未来 7 天合计 0」。
        val now = at(hour = 12)
        word(1, banks = listOf(1))
        progress(1, due = 0L)
        assertEquals(1, (db.query("SELECT count(*) AS n FROM progress WHERE state>0 AND due_at <= $now")
            .single()["n"] as Number).toInt())
        assertEquals(0, report(now = now).forecast.sumOf { it.count })
    }

    @Test fun repairedScheduleLandsInTheTodayBucketAndMatchesTheQueue() {
        val now = at(hour = 12)
        word(1, banks = listOf(1))
        progress(1, due = ScheduleRows.repairedDueAt(state = 2, dueAt = 0L, lastReviewAt = 0L, now = now))
        assertEquals(1, (db.query("SELECT count(*) AS n FROM progress WHERE state>0 AND due_at <= $now")
            .single()["n"] as Number).toInt())
        val forecast = report(now = now).forecast
        assertEquals(1, forecast.sumOf { it.count })
        assertEquals(1, forecast.first().count)
        assertEquals(0, (db.query("SELECT count(*) AS n FROM progress WHERE state>0 AND due_at<=0")
            .single()["n"] as Number).toInt())
    }

    @Test fun forecastAndLeechesDeduplicateAllBanksAndHonorCurrentMembershipAndCoreScope() {
        word(1, banks = listOf(1, 2))
        progress(1, due = at(), lapses = 8)
        word(2, tier = 2)
        progress(2, due = at(), lapses = 9)
        word(3, banks = listOf(2))
        progress(3, due = at(day.plusDays(1)), lapses = 7)
        word(4, banks = emptyList())
        progress(4, due = at(), lapses = 99)
        word(5, banks = listOf(999)) // A dangling membership is not a current bank.
        progress(5, due = at(), lapses = 99)
        progress(6, due = at(), lapses = 99) // Neither lexicon nor membership exists.
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,6,6)")
        val all = report()
        assertEquals(listOf(2, 1, 0, 0, 0, 0, 0), all.forecast.map { it.count })
        assertEquals(2, all.leechCount)
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0), report(coreOnly = true).forecast.map { it.count })
        assertEquals(1, report(coreOnly = true).leechCount)
        assertEquals(listOf(2, 0, 0, 0, 0, 0, 0), report(bankId = 1).forecast.map { it.count })
        assertEquals(2, report(bankId = 1).leechCount)
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0), report(bankId = 2).forecast.map { it.count })
        assertEquals(1, report(bankId = 2).leechCount)
    }

    @Test fun leechesUseCurrentLearnedProgressAtEightLapsesEvenOutsideForecastHorizon() {
        for (id in 1L..4L) word(id)
        progress(1, lapses = 7)
        progress(2, lapses = 8)
        progress(3, lapses = 9, due = at(day.plusDays(30)))
        progress(4, state = 0, lapses = 99, due = at())
        val actual = report()
        assertEquals(2, actual.leechCount)
        assertTrue(actual.forecast.all { it.count == 0 })
        db.execute("UPDATE progress SET lapses=0 WHERE lexicon_id=2")
        assertEquals(1, report().leechCount)
        db.execute("DELETE FROM bank_words WHERE lexicon_id=3")
        assertEquals(0, report().leechCount)
    }

    private fun assertBoundary(date: LocalDate, zone: ZoneId, expectedStartHour: Int, expectedHours: Long) {
        word(1)
        val epoch = date.toEpochDay()
        val start = DailyGoal.dayStart(epoch, 4, zone)
        val tomorrow = DailyGoal.dayStart(epoch + 1, 4, zone)
        assertEquals(at(date, expectedStartHour, zone), start)
        assertEquals(expectedHours * 3_600_000, tomorrow - start)
        listOf(start - 1, start, start + 1, tomorrow - 1).forEach { time ->
            event(logId = log(time = time), time = time, duration = 1_000)
            event(kind = "PRACTICE", time = time, duration = 1_000)
            spelling(time = time, correct = 1)
        }
        val actual = report(boundaryHour = 4, days = 2, now = tomorrow - 1, zone = zone)
        assertEquals(listOf(epoch - 1, epoch), actual.days.map { it.epochDay })
        assertEquals(listOf(1, 3), actual.days.map { it.newCount })
        assertEquals(listOf(1, 3), actual.days.map { it.practiceCount })
        assertEquals(listOf(1, 3), actual.days.map { it.spellingCount })
        assertEquals(listOf(1, 1), actual.days.map { it.distinctWords })
        assertEquals(listOf(2, 6), actual.days.map { it.activeSeconds })
        assertEquals(List(7) { DailyGoal.dayStart(epoch + it, 4, zone) }, actual.forecast.map { it.dayStart })
        assertEquals(epoch - 1, DailyGoal.epochDay(start - 1, 4, zone))
        assertEquals(epoch, DailyGoal.epochDay(start, 4, zone))
        progress(1, due = tomorrow - 1)
        word(2)
        progress(2, due = tomorrow)
        assertEquals(listOf(1, 1, 0, 0, 0, 0, 0),
            report(boundaryHour = 4, days = 2, now = tomorrow - 1, zone = zone).forecast.map { it.count })
    }

    @Test fun boundaryFourInUtcPlusEightBucketsExactBeforeAtAndAfterAcrossAllSources() {
        assertBoundary(day, ZoneId.of("Asia/Shanghai"), expectedStartHour = 4, expectedHours = 24)
    }

    @Test fun springDstUsesShiftedInstantDayStartsRatherThanLocalFourAmOrFixedDays() {
        assertBoundary(LocalDate.of(2026, 3, 8), ZoneId.of("America/New_York"),
            expectedStartHour = 5, expectedHours = 23)
    }

    @Test fun fallDstUsesShiftedInstantDayStartsRatherThanLocalFourAmOrFixedDays() {
        assertBoundary(LocalDate.of(2026, 11, 1), ZoneId.of("America/New_York"),
            expectedStartHour = 3, expectedHours = 25)
    }

    @Test fun nowBeforeBoundaryMakesPreviousBusinessDayTheLastDayEvenWithLaterRowsPresent() {
        val zone = ZoneId.of("Asia/Shanghai")
        val start = at(hour = 4, zone = zone)
        log(time = start - 1)
        log(time = start)
        val before = report(boundaryHour = 4, days = 1, now = start - 1, zone = zone).days.single()
        assertEquals(day.minusDays(1).toEpochDay(), before.epochDay)
        assertEquals(1, before.newCount)
        val after = report(boundaryHour = 4, days = 1, now = start, zone = zone).days.single()
        assertEquals(day.toEpochDay(), after.epochDay)
        assertEquals(1, after.newCount)
    }

    @Test fun journalCorrectionChangesGradesWithoutAddingAttemptsOrMovingTimeToCorrectionDay() {
        word(1)
        val journal = journal()
        transaction { journal.mark("first", 1, 1, 5, at(day.minusDays(1)), false, false) }
        val review = transaction { journal.mark("review", 1, 1, 1, at(), false, false, 1_999) }
        assertEquals(1, report().days.last().recallAgain)
        assertEquals(1, report().lifetimeWords)
        transaction { journal.mark("review", 1, 1, 3, at(day.plusDays(1)), false, false, 60_000) }
        assertEquals(StatisticsDay(day.toEpochDay(), reviewCount = 1, distinctWords = 1, activeSeconds = 1,
            gradeHard = 1, recallHard = 1), report().days.last())
        assertEquals(1, report().lifetimeWords)
        assertEquals(2, db.query("SELECT id FROM review_log").size)
        assertEquals(2, db.query("SELECT id FROM learning_events").size)
        assertEquals(review.at, (db.query("SELECT at FROM review_log WHERE id=?", listOf(review.logId))
            .single()["at"] as Number).toLong())
    }

    @Test fun journalUndoOfSoleRecognitionWordClearsLifetimeWords() {
        word(1)
        val journal = journal()
        val review = transaction { journal.mark("only", 1, 1, 5, at(), false, false) }
        assertEquals(1, report().lifetimeWords)
        transaction { journal.undo(entry(review)) }
        val actual = report()
        assertEquals(0, actual.lifetimeWords)
        assertEquals(StatisticsDay(day.toEpochDay()), actual.days.last())
        assertTrue(db.query("SELECT id FROM review_log").isEmpty())
        assertEquals(1, db.query("SELECT id FROM learning_events WHERE revoked=1").size)
    }

    @Test fun journalUndoRemovesRecognitionWordsAndTimeWithoutChangingLegacyLogs() {
        word(1)
        log(time = at(day.minusDays(1))) // Pre-V6 history remains independent of the event stream.
        val journal = journal()
        val review = transaction { journal.mark("review", 1, 1, 1, at(), false, false, 9_000) }
        assertEquals(1, report().days.last().newCount)
        assertEquals(1, report().lifetimeWords)
        transaction { journal.undo(entry(review)) }
        val actual = report()
        assertEquals(StatisticsDay(day.toEpochDay()), actual.days.last())
        assertEquals(1, actual.days[1].newCount)
        assertEquals(1, actual.lifetimeWords)
        assertEquals(1, db.query("SELECT id FROM review_log").size)
        assertEquals(1, db.query("SELECT id FROM learning_events WHERE revoked=1").size)
    }

    @Test fun undoEarlierRecognitionReclassifiesLaterAttemptFromRecallToNew() {
        word(1)
        val journal = journal()
        val first = transaction { journal.mark("first", 1, 1, 5, at(day.minusDays(1)), false, false) }
        transaction { journal.mark("second", 1, 1, 3, at(), false, false) }
        assertEquals(1, report().days.last().recallHard)
        assertEquals(1, report().lifetimeWords)
        transaction { journal.undo(entry(first)) }
        val actual = report()
        assertEquals(1, actual.lifetimeWords)
        assertEquals(StatisticsDay(day.minusDays(1).toEpochDay()), actual.days[1])
        assertEquals(StatisticsDay(day.toEpochDay(), newCount = 1, distinctWords = 1, gradeHard = 1),
            actual.days.last())
    }

    @Test fun journalPracticeCorrectionUndoRestoresGradeThenRevokeRemovesItsTimeAndWords() {
        word(1)
        val journal = journal()
        val practice = transaction { journal.mark("practice", 1, 1, 1, at(), false, true, 2_999) }
        assertEquals(1, report().lifetimeWords)
        transaction { journal.mark("practice", 1, 1, 5, at(hour = 10), false, true, 90_000) }
        assertEquals(StatisticsDay(day.toEpochDay(), practiceCount = 1, distinctWords = 1, activeSeconds = 2),
            report().days.last())
        assertEquals(1, report().lifetimeWords)
        assertTrue(db.query("SELECT id FROM review_log").isEmpty())
        // 撤销打在「那次改判」上：记录仍有效，档位从熟词回到生词，学习读数不动。
        val restored = transaction { journal.undoOf(entry(practice)) }
        assertEquals(1, restored.restoredGrade)
        assertEquals(1, journal.events("event_key=?", arrayOf("practice")).single().grade)
        assertFalse(journal.events("event_key=?", arrayOf("practice")).single().revoked)
        assertEquals(StatisticsDay(day.toEpochDay(), practiceCount = 1, distinctWords = 1, activeSeconds = 2),
            report().days.last())
        assertEquals(1, report().lifetimeWords)
        // 再撤一次才是整条撤销，这时词数与时长才退出读数。
        transaction { journal.undo(entry(practice)) }
        assertEquals(StatisticsDay(day.toEpochDay()), report().days.last())
        assertEquals(0, report().lifetimeWords)
    }
}
