package com.ciyi.app.data

import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.DayMark
import com.ciyi.app.core.GoalMode
import com.ciyi.app.core.StudyTime
import com.ciyi.app.core.TimeGoal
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
import java.time.ZonedDateTime

/** 每日目标读数：业务日去重词数、有效学习秒数与补签记录，含 v8 / v9 迁移本身。 */
class DailyGoalStoreTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var store: DailyGoalStore

    private val zone: ZoneId = ZoneId.systemDefault()
    private val day = LocalDate.of(2026, 11, 16)

    /** 某个本地整点的绝对毫秒，保证用例不依赖测试机的时区。 */
    private fun at(d: LocalDate, hour: Int): Long =
        ZonedDateTime.of(d.atTime(hour, 0), zone).toInstant().toEpochMilli()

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
                    args.forEachIndexed { i, value -> s.setString(i + 1, value?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate { r.metaData.getColumnName(it) to r.getObject(it) })
                    } }
                }
        }
        MigrationV2.CREATE_V2.forEach { db.execute(it) }
        MigrationV6.CREATE_V6.forEach { db.execute(it) }
        MigrationV8.CREATE_V8.forEach { db.execute(it) }
        MigrationV9.CREATE_V9.forEach { db.execute(it) }
        store = DailyGoalStore(db)
    }

    @After fun close() { connection.close() }

    private var seq = 0
    private fun event(
        lexiconId: Long,
        bankId: Long,
        kind: String = "REVIEW",
        at: Long,
        revoked: Int = 0,
        durationMs: Long? = null,
        prevState: Int? = null,
        beforeJson: String = "null",
    ) {
        seq++
        val duration = durationMs?.toString() ?: "NULL"
        val logId = if (prevState != null) seq else null
        if (logId != null) {
            db.execute(
                "INSERT INTO review_log(id,lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at)" +
                    " VALUES($logId,$lexiconId,$bankId,5,$prevState,0,1,2.5,$at)"
            )
        }
        db.execute(
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json,audit,revoked,duration_ms) VALUES($seq,'k$seq',$lexiconId,$bankId,'$kind',5,$at,0," +
                "?,?, 'null','[]',$revoked,$duration)",
            listOf(logId, beforeJson)
        )
    }

    private fun insertInTransaction(block: () -> Unit) {
        connection.autoCommit = false
        try {
            block()
            connection.commit()
        } catch (e: Exception) {
            connection.rollback(); throw e
        } finally {
            connection.autoCommit = true
        }
    }

    @Test fun countsDistinctWordsAcrossBanks() {
        // 同一天在两个词库学了同一个单词，只算一个。
        event(10, 1, at = at(day, 9))
        event(10, 2, at = at(day, 10))
        event(11, 2, at = at(day, 11))
        val counts = store.distinctWordsByDay(0, at(day, 0))
        assertEquals(mapOf(day.toEpochDay() to 2), counts)
    }

    @Test fun revokedAndSystemEventsDoNotCount() {
        event(10, 1, at = at(day, 9), revoked = 1)
        event(11, 1, kind = "SWITCH", at = at(day, 9))
        event(12, 1, kind = "BASELINE", at = at(day, 9))
        event(13, 1, kind = "RESET", at = at(day, 9))
        event(14, 1, kind = "SOFTEN", at = at(day, 9))
        event(15, 1, kind = "PRACTICE", at = at(day, 9))
        assertEquals(mapOf(day.toEpochDay() to 1), store.distinctWordsByDay(0, at(day, 0)))
    }

    @Test fun practiceEventsCountTowardTheGoal() {
        event(20, 1, kind = "PRACTICE", at = at(day, 9))
        event(21, 1, kind = "PRACTICE", at = at(day, 9))
        assertEquals(2, store.distinctWordsByDay(0, at(day, 0)).getValue(day.toEpochDay()))
    }

    @Test fun spellingAttemptsAreNotLearnedWords() {
        // spell_log 里有记录，但目标计数只看 learning_events，所以拼写不撑大今日词数。
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('s1',30,1,1,0,1200,${at(day, 9)})")
        assertEquals(0, store.distinctWordsByDay(0, at(day, 0)).size)
    }

    @Test fun activityCountsSeparateCategoriesAndDeduplicateWithinEachDay() {
        event(10, 1, at = at(day, 9), prevState = 0)
        event(10, 2, at = at(day, 10), prevState = 0)
        event(11, 2, at = at(day, 11), prevState = 2)
        event(10, 1, kind = "PRACTICE", at = at(day, 12))
        event(12, 1, kind = "PRACTICE", at = at(day, 13))
        event(13, 1, at = at(day, 14), prevState = 0, revoked = 1)
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('s-activity-1',30,1,1,0,1200,${at(day, 9)})")
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('s-activity-2',30,2,0,0,1500,${at(day, 10)})")
        event(14, 1, at = at(day, 18), prevState = 0)
        val now = at(day, 15)
        assertEquals(
            mapOf(day.toEpochDay() to ActivityCounts(newWords = 1, reviews = 1, practices = 2, spellings = 1)),
            store.activityCountsByDay(0, at(day, 0), now),
        )
        assertEquals(3, store.distinctWordsByDay(0, at(day, 0), now).getValue(day.toEpochDay()))
    }

    @Test fun activityClassificationFallsBackToBeforeSnapshotAndTreatsMissingStateAsReview() {
        val newBefore = ReviewHistory.encode(ProgressSnapshot(0, 2.5, 0, 0, 0, 0, 0, -1))
        val reviewBefore = ReviewHistory.encode(ProgressSnapshot(2, 2.5, 3, 4, 1, 0, 0, 4))
        event(20, 1, at = at(day, 9), beforeJson = newBefore)
        event(21, 1, at = at(day, 10), beforeJson = reviewBefore)
        event(22, 1, at = at(day, 11))
        assertEquals(
            ActivityCounts(newWords = 1, reviews = 2),
            store.activityCountsByDay(0, at(day, 0)).getValue(day.toEpochDay()),
        )
    }

    @Test fun activityCountsUseTheSameBusinessDayBoundaryAsWords() {
        event(40, 1, at = at(day, 2), prevState = 0)
        event(41, 1, at = at(day, 5), prevState = 2)
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('s-boundary',42,1,1,0,1000,${at(day, 2)})")
        val counts = store.activityCountsByDay(4, at(day.minusDays(1), 0))
        assertEquals(ActivityCounts(newWords = 1, spellings = 1), counts.getValue(day.minusDays(1).toEpochDay()))
        assertEquals(ActivityCounts(reviews = 1), counts.getValue(day.toEpochDay()))
    }

    @Test fun boundaryHourMovesEarlyMorningIntoYesterday() {
        event(40, 1, at = at(day, 2))   // 凌晨 2 点
        event(41, 1, at = at(day, 5))   // 早上 5 点
        val midnight = store.distinctWordsByDay(0, at(day.minusDays(1), 0))
        assertEquals(mapOf(day.toEpochDay() to 2), midnight)
        val fourAm = store.distinctWordsByDay(4, at(day.minusDays(1), 0))
        assertEquals(mapOf(day.toEpochDay() to 1, day.minusDays(1).toEpochDay() to 1), fourAm)
        // 与 core 侧的归属口径必须一致，否则查询窗口与展示会对不上。
        assertEquals(DailyGoal.epochDay(at(day, 2), 4, zone), day.minusDays(1).toEpochDay())
        assertEquals(DailyGoal.epochDay(at(day, 5), 4, zone), day.toEpochDay())
    }

    @Test fun dayStartIsTheLowerBoundOfItsBusinessDay() {
        assertEquals(at(day, 0), DailyGoal.dayStart(day.toEpochDay(), 0, zone))
        assertEquals(at(day, 4), DailyGoal.dayStart(day.toEpochDay(), 4, zone))
        assertEquals(day.toEpochDay(), DailyGoal.epochDay(DailyGoal.dayStart(day.toEpochDay(), 4, zone), 4, zone))
        assertEquals(day.toEpochDay(),
            DailyGoal.epochDay(DailyGoal.dayStart(day.toEpochDay(), 4, zone) + 20 * 3600_000L, 4, zone))
    }

    @Test fun wordIdsByDayIsTheSingleSourceForTheCountView() {
        // 同一天在两个词库学了同一个单词，id 集合与词数视图必须给出同一个答案。
        event(10, 1, at = at(day, 9))
        event(10, 2, at = at(day, 10))
        event(11, 1, at = at(day, 11))
        val ids = store.wordIdsByDay(0, at(day, 0))
        assertEquals(mapOf(day.toEpochDay() to setOf(10L, 11L)), ids)
        assertEquals(ids.mapValues { it.value.size }, store.distinctWordsByDay(0, at(day, 0)))
    }

    @Test fun futureEventsAreOutsideUntilAtButInsideTheUnboundedView() {
        // 跨设备合并备份按原样保留备份里的 at，未来时刻就这样进了本机。
        // 目标侧必须与统计页一样把它挡在今天之外，否则同一天会出现两个「今天」。
        val now = at(day, 12)
        event(50, 1, at = at(day, 9), durationMs = 30_000)
        event(51, 1, at = at(day, 18), durationMs = 60_000)
        assertEquals(mapOf(day.toEpochDay() to setOf(50L)), store.wordIdsByDay(0, at(day, 0), now))
        assertEquals(mapOf(day.toEpochDay() to 1), store.distinctWordsByDay(0, at(day, 0), now))
        assertEquals(mapOf(day.toEpochDay() to 30), store.activeSecondsByDay(0, at(day, 0), now))
        // 对照：不封顶时两条都在，证明上界真的在筛，不是查询漏了记录。
        assertEquals(2, store.distinctWordsByDay(0, at(day, 0)).getValue(day.toEpochDay()))
        assertEquals(90, store.activeSecondsByDay(0, at(day, 0)).getValue(day.toEpochDay()))
    }

    @Test fun todayStartFollowsTheBoundaryHour() {
        // 分界 4 点档：凌晨 2 点仍属于昨天的业务日，所以「今天」的起点是昨天 4 点，不是本地零点。
        val twoAm = at(day, 2)
        assertEquals(at(day.minusDays(1), 4), DailyGoal.todayStart(twoAm, 4, zone))
        assertEquals(at(day, 0), DailyGoal.todayStart(twoAm, 0, zone))
        val lastNight = at(day.minusDays(1), 22)
        assertTrue(lastNight >= DailyGoal.todayStart(twoAm, 4, zone))
        // 旧实现按本地零点切：昨晚 10 点会掉出「今日已复习」与每日上限的窗口，与抽屉不同日。
        assertTrue(lastNight < at(day, 0))
    }

    @Test fun makeupsCanBeAddedOnceAndRemoved() {
        insertInTransaction { assertTrue(store.addMakeup(day.toEpochDay(), at(day, 20))) }
        assertEquals(setOf(day.toEpochDay()), store.makeups())
        insertInTransaction { assertFalse(store.addMakeup(day.toEpochDay(), at(day, 21))) }
        assertEquals(1, db.query("SELECT day FROM streak_makeups").size)
        insertInTransaction { assertTrue(store.removeMakeup(day.toEpochDay())) }
        assertEquals(emptySet<Long>(), store.makeups())
        insertInTransaction { assertFalse(store.removeMakeup(day.toEpochDay())) }
    }

    @Test fun makeupWritesRequireATransaction() {
        try {
            store.addMakeup(day.toEpochDay())
            org.junit.Assert.fail("must require transaction")
        } catch (_: IllegalStateException) { }
        try {
            store.removeMakeup(day.toEpochDay())
            org.junit.Assert.fail("must require transaction")
        } catch (_: IllegalStateException) { }
        assertEquals(0, store.makeups().size)
    }

    @Test fun migrationV8CreatesMakeupsWithoutTouchingEvents() {
        event(50, 1, at = at(day, 9))
        MigrationV8.CREATE_V8.forEach { db.execute(it) }
        assertEquals(0, store.makeups().size)
        assertEquals(1, db.query("SELECT id FROM learning_events").size)
    }

    @Test fun goalProgressCombinesCountsAndMakeups() {
        val today = day.toEpochDay()
        for (i in 1..6) event(100L + i, 1, at = at(day, 9))
        event(107, 1, at = at(day.minusDays(2), 9))
        insertInTransaction { store.addMakeup(day.minusDays(1).toEpochDay(), at(day, 20)) }
        val counts = store.distinctWordsByDay(0, at(day.minusDays(13), 0))
        val progress = DailyGoal.progress(counts, store.makeups(), goalWords = 10, makeupQuota = 2,
            policySinceDay = today - 30, today = today)
        assertEquals(6, progress.todayDistinct)
        assertFalse(progress.todayMet)
        // 今天差 4 个词没达标，昨天靠补签打卡，所以当前与最长都是 1。
        assertEquals(1, progress.streak)
        assertEquals(1, progress.bestStreak)
        assertEquals(4, progress.remaining)
        assertEquals(1, progress.makeupsUsedThisMonth)
        assertEquals(1, progress.makeupsLeft)
        assertEquals(DayMark.PARTIAL, progress.cells.last().mark)
    }

    @Test fun activeSecondsTruncateOncePerDayNotPerItem() {
        event(60, 1, at = at(day, 9), durationMs = 1999)
        event(61, 1, at = at(day, 10), durationMs = 1999)
        event(62, 1, at = at(day, 11), durationMs = 1999)
        // 5997 ms 求和后只截断一次 = 5 秒；逐条取整会得到 3 秒，那是另一套口径。
        assertEquals(mapOf(day.toEpochDay() to 5), store.activeSecondsByDay(0, at(day, 0)))
    }

    @Test fun idleCardsAreCappedAtTwoMinutesEach() {
        event(63, 1, at = at(day, 9), durationMs = 30 * 60_000L)
        event(64, 1, at = at(day, 10), durationMs = StudyTime.MAX_ITEM_MILLIS + 1)
        assertEquals(mapOf(day.toEpochDay() to 240), store.activeSecondsByDay(0, at(day, 0)))
    }

    @Test fun daysWithoutAnyDurationAreAbsentNotZero() {
        event(65, 1, at = at(day, 9))
        event(66, 1, at = at(day.minusDays(1), 9), durationMs = 60_000)
        val seconds = store.activeSecondsByDay(0, at(day.minusDays(1), 0))
        assertEquals(mapOf(day.minusDays(1).toEpochDay() to 60), seconds)
        // 缺键 = 这天没有时长数据，与「记到 0 秒」是两回事，不能拿它判不达标。
        assertFalse(seconds.containsKey(day.toEpochDay()))
        assertEquals(1, store.distinctWordsByDay(0, at(day, 0)).getValue(day.toEpochDay()))
    }

    @Test fun recordedZeroSecondsKeepsTheDayKey() {
        event(67, 1, at = at(day, 9), durationMs = 0)
        assertEquals(mapOf(day.toEpochDay() to 0), store.activeSecondsByDay(0, at(day, 0)))
    }

    @Test fun revokedAndSystemEventsDoNotCountSeconds() {
        event(70, 1, at = at(day, 9), revoked = 1, durationMs = 60_000)
        event(71, 1, kind = "SWITCH", at = at(day, 9), durationMs = 60_000)
        event(72, 1, kind = "BASELINE", at = at(day, 9), durationMs = 60_000)
        event(73, 1, kind = "PRACTICE", at = at(day, 9), durationMs = 30_000)
        assertEquals(mapOf(day.toEpochDay() to 30), store.activeSecondsByDay(0, at(day, 0)))
    }

    @Test fun spellingTimeIsNotGoalTime() {
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
            "VALUES('s2',80,1,1,0,600000,${at(day, 9)})")
        assertEquals(0, store.activeSecondsByDay(0, at(day, 0)).size)
    }

    @Test fun boundaryHourBucketsSecondsLikeWords() {
        event(90, 1, at = at(day, 2), durationMs = 60_000)
        event(91, 1, at = at(day, 5), durationMs = 120_000)
        val since = at(day.minusDays(1), 0)
        assertEquals(mapOf(day.toEpochDay() to 180), store.activeSecondsByDay(0, since))
        assertEquals(mapOf(day.minusDays(1).toEpochDay() to 60, day.toEpochDay() to 120),
            store.activeSecondsByDay(4, since))
    }

    @Test fun migrationV9AddsNullableColumnWithoutBackfilling() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { legacy ->
            legacy.createStatement().use { st -> MigrationV6.CREATE_V6.forEach { st.execute(it) } }
            legacy.createStatement().use { st ->
                st.executeUpdate(
                    "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                        "before_json,after_json,audit,revoked) VALUES(1,'legacy',10,1,'REVIEW',5,${at(day, 9)},0," +
                        "NULL,'null','null','[]',0)"
                )
            }
            legacy.createStatement().use { st -> MigrationV9.CREATE_V9.forEach { st.execute(it) } }
            legacy.createStatement().use { st ->
                st.executeQuery("SELECT duration_ms FROM learning_events").use { r ->
                    assertTrue(r.next())
                    // 升级前的事件是「未记录」，不是零秒。
                    assertNull(r.getObject(1))
                }
            }
        }
    }

    @Test fun minutesModeProgressReadsStoreSeconds() {
        val today = day.toEpochDay()
        for (i in 0 until 9) event(110L + i, 1, at = at(day, 9), durationMs = 100_000)
        val since = at(day.minusDays(13), 0)
        val progress = DailyGoal.progress(
            store.distinctWordsByDay(0, since), store.makeups(), goalWords = 10, makeupQuota = 2,
            policySinceDay = today - 30, today = today,
            seconds = store.activeSecondsByDay(0, since), time = TimeGoal(GoalMode.MINUTES, 20, today - 30)
        )
        assertEquals(900, progress.todaySeconds)
        assertTrue(progress.todayHasTime)
        assertFalse(progress.todayMet)
        assertEquals(300, progress.remainingSeconds)
        assertEquals(0.75f, progress.fraction, 0.0001f)
        assertEquals(DayMark.PARTIAL, progress.cells.last().mark)
    }
}
