package com.ciyi.app.data

import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.DueForecast
import com.ciyi.app.core.Sm2
import com.ciyi.app.core.StudyTime
import java.time.ZoneId

/** Counts are attempts, except [distinctWords]; spelling is separate from recognition/practice. */
data class StatisticsDay(
    val epochDay: Long,
    val newCount: Int = 0,
    val reviewCount: Int = 0,
    val practiceCount: Int = 0,
    val spellingCount: Int = 0,
    val spellingCorrect: Int = 0,
    val spellingRevealed: Int = 0,
    val distinctWords: Int = 0,
    /** null means no measured scoring event, not a measured zero. */
    val activeSeconds: Int? = null,
    /** All recognition attempts, including first encounters (the legacy grade distribution). */
    val gradeAgain: Int = 0,
    val gradeHard: Int = 0,
    val gradeGood: Int = 0,
    /** Self-reported recall on previously learned words (prev_state > 0), not objective correctness. */
    val recallAgain: Int = 0,
    val recallHard: Int = 0,
    val recallGood: Int = 0,
)

/** Current membership, partitioned into three mutually exclusive progress categories. */
data class StatisticsCoverage(
    val bankId: Long,
    val name: String,
    val total: Int,
    val unlearned: Int,
    val learning: Int,
    val mastered: Int,
)

data class StatisticsReport(
    /** Chronological, zero-filled business days; today is last. */
    val days: List<StatisticsDay>,
    val coverage: List<StatisticsCoverage>,
    /** Seven business-day start timestamps, including overdue words in today's bucket. */
    val forecast: List<DayCount>,
    val leechCount: Int,
    /** Distinct historical recognition/practice words, independent of range and current scope. */
    val lifetimeWords: Int = 0,
    /** 语境独立回忆汇总（与整词排期解耦）。 */
    val contextRecall: ContextRecallSummary = ContextRecallSummary(),
)

/** 语境回忆汇总：有效事件数、涉及义项数、涉及词数、手动标记数。 */
data class ContextRecallSummary(
    val events: Int = 0,
    val senses: Int = 0,
    val words: Int = 0,
    val manualEvents: Int = 0,
)

/** Read-only statistics. Historical actions use their recorded bank, not today's membership. */
internal class StatisticsStore(private val db: JournalDatabase) {
    fun report(
        bankId: Long?,
        coreOnly: Boolean,
        boundaryHour: Int,
        days: Int = 182,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
        masteryDays: Int = 21,
    ): StatisticsReport = db.readSnapshot {
        require(days > 0) { "days must be positive" }
        require(masteryDays > 0) { "masteryDays must be positive" }
        val today = DailyGoal.epochDay(now, boundaryHour, zone)
        val firstDay = today - days + 1
        val since = DailyGoal.dayStart(firstDay, boundaryHour, zone)
        val buckets = List(days) { DayAccumulator(firstDay + it) }
        fun bucket(at: Long): DayAccumulator? {
            val day = DailyGoal.epochDay(at, boundaryHour, zone)
            return if (day in firstDay..today) buckets[(day - firstDay).toInt()] else null
        }

        // V6 did not backfill learning_events; review_log preserves legacy attempts without double-counting.
        db.query(
            "SELECT r.at,r.lexicon_id,r.prev_state,r.grade FROM review_log r " +
                "LEFT JOIN learning_events e ON e.log_id=r.id " +
                "WHERE r.at >= $since AND r.at <= $now AND (e.id IS NULL OR e.revoked=0)" +
                actionScope("r", bankId, coreOnly)
        ).forEach { row ->
            val day = bucket(row.long("at")) ?: return@forEach
            val previousState = row.int("prev_state")
            if (previousState == 0) day.newCount++
            if (previousState > 0) day.reviewCount++
            day.words.add(row.long("lexicon_id"))
            // Preserve the legacy distribution's fallback of other historical grades to Good.
            when (row.int("grade")) {
                Sm2.GRADE_AGAIN -> {
                    day.gradeAgain++
                    if (previousState > 0) day.recallAgain++
                }
                Sm2.GRADE_HARD -> {
                    day.gradeHard++
                    if (previousState > 0) day.recallHard++
                }
                else -> {
                    day.gradeGood++
                    if (previousState > 0) day.recallGood++
                }
            }
        }

        // Union event word IDs with legacy logs so repeated cards and cross-bank use count once per day.
        db.query(
            "SELECT e.at,e.lexicon_id,e.kind,e.duration_ms FROM learning_events e " +
                "WHERE e.at >= $since AND e.at <= $now AND e.revoked=0 " +
                "AND e.kind IN ('REVIEW','PRACTICE')" + actionScope("e", bankId, coreOnly)
        ).forEach { row ->
            val day = bucket(row.long("at")) ?: return@forEach
            if (row["kind"] == "PRACTICE") day.practiceCount++
            day.words.add(row.long("lexicon_id"))
            StudyTime.cappedMillis((row["duration_ms"] as? Number)?.toLong())?.let { millis ->
                day.millis = (day.millis ?: 0L) + millis
            }
        }

        db.query(
            "SELECT s.at,s.correct,s.revealed FROM spell_log s " +
                "WHERE s.at >= $since AND s.at <= $now" + actionScope("s", bankId, coreOnly)
        ).forEach { row ->
            val day = bucket(row.long("at")) ?: return@forEach
            day.spellingCount++
            day.spellingCorrect += row.int("correct")
            day.spellingRevealed += row.int("revealed")
        }

        val starts = List(8) { DailyGoal.dayStart(today + it, boundaryHour, zone) }
        // EXISTS keeps each global progress row once, even for words in several banks.
        val scheduled = db.query(
            "SELECT p.due_at,p.lapses FROM progress p JOIN lexicon l ON l.id=p.lexicon_id WHERE p.state>0 " +
                "AND ((p.due_at>0 AND p.due_at<${starts.last()}) OR p.lapses >= $LEECH_MIN_LAPSES) " +
                "AND EXISTS(SELECT 1 FROM bank_words bw JOIN banks b ON b.id=bw.bank_id " +
                "WHERE bw.lexicon_id=p.lexicon_id" +
                (bankId?.let { " AND bw.bank_id=$it" } ?: "") + ")" + coreScope("p", coreOnly)
        )
        val dueCounts = DueForecast.counts(
            starts.take(7), starts.last(), scheduled.map { it.long("due_at") }.filter { it > 0 }
        )
        StatisticsReport(
            days = buckets.map { it.result() },
            coverage = coverage(bankId, coreOnly, masteryDays),
            forecast = dueCounts.mapIndexed { index, count -> DayCount(starts[index], count) },
            leechCount = scheduled.count { it.int("lapses") >= LEECH_MIN_LAPSES },
            lifetimeWords = lifetimeWords(now),
            contextRecall = contextRecallSummary(bankId, coreOnly),
        )
    }

    /** 语境回忆汇总：按当前词库范围统计有效事件/义项/词数与手动标记数。 */
    private fun contextRecallSummary(bankId: Long?, coreOnly: Boolean): ContextRecallSummary {
        val scope = if (bankId == null) "" else
            " AND EXISTS(SELECT 1 FROM bank_words bw WHERE bw.lexicon_id = r.lexicon_id AND bw.bank_id = $bankId)" +
                (if (coreOnly) " AND EXISTS(SELECT 1 FROM lexicon l WHERE l.id = r.lexicon_id AND l.tier = 1)" else "")
        val row = db.query(
            "SELECT COUNT(*) AS events, COUNT(DISTINCT r.sense_id) AS senses, " +
                "COUNT(DISTINCT r.lexicon_id) AS words, " +
                "SUM(CASE WHEN r.source='MANUAL' THEN 1 ELSE 0 END) AS manual " +
                "FROM sense_recall_events r WHERE r.revoked = 0$scope"
        ).singleOrNull() ?: return ContextRecallSummary()
        return ContextRecallSummary(
            events = (row["events"] as? Number)?.toInt() ?: 0,
            senses = (row["senses"] as? Number)?.toInt() ?: 0,
            words = (row["words"] as? Number)?.toInt() ?: 0,
            manualEvents = (row["manual"] as? Number)?.toInt() ?: 0,
        )
    }

    private fun lifetimeWords(now: Long): Int = db.query(
        "SELECT COUNT(*) AS count FROM (" +
            "SELECT lexicon_id FROM learning_events WHERE revoked=0 AND kind IN ('REVIEW','PRACTICE') AND at<=$now " +
            "UNION SELECT r.lexicon_id FROM review_log r WHERE r.at<=$now " +
            // Any linked event owns the log, including revoked events; it is never a legacy fallback.
            "AND NOT EXISTS(SELECT 1 FROM learning_events e WHERE e.log_id=r.id))"
    ).single().int("count")

    fun coverage(bankId: Long?, coreOnly: Boolean, masteryDays: Int): List<StatisticsCoverage> =
        db.query(
            "SELECT b.id AS bank_id,b.name,COUNT(l.id) AS total," +
                "SUM(CASE WHEN l.id IS NOT NULL AND COALESCE(p.state,0)<=0 THEN 1 ELSE 0 END) AS unlearned," +
                "SUM(CASE WHEN p.state>0 AND p.interval_days<$masteryDays THEN 1 ELSE 0 END) AS learning," +
                "SUM(CASE WHEN p.state>0 AND p.interval_days >= $masteryDays THEN 1 ELSE 0 END) AS mastered " +
                "FROM banks b LEFT JOIN bank_words bw ON bw.bank_id=b.id " +
                "LEFT JOIN lexicon l ON l.id=bw.lexicon_id" + (if (coreOnly) " AND l.tier=1" else "") +
                " LEFT JOIN progress p ON p.lexicon_id=l.id" +
                (bankId?.let { " WHERE b.id=$it" } ?: "") + " GROUP BY b.id,b.name ORDER BY b.id"
        ).map { row ->
            StatisticsCoverage(row.long("bank_id"), row["name"] as String, row.int("total"),
                row.int("unlearned"), row.int("learning"), row.int("mastered"))
        }

    private fun actionScope(alias: String, bankId: Long?, coreOnly: Boolean): String =
        (bankId?.let { " AND $alias.bank_id=$it" } ?: "") + coreScope(alias, coreOnly)

    private fun coreScope(alias: String, coreOnly: Boolean): String = if (coreOnly)
        " AND EXISTS(SELECT 1 FROM lexicon l WHERE l.id=$alias.lexicon_id AND l.tier=1)" else ""

    private fun Map<String, Any?>.long(key: String): Long = (getValue(key) as Number).toLong()
    private fun Map<String, Any?>.int(key: String): Int = (getValue(key) as Number).toInt()

    private class DayAccumulator(val epochDay: Long) {
        var newCount = 0
        var reviewCount = 0
        var practiceCount = 0
        var spellingCount = 0
        var spellingCorrect = 0
        var spellingRevealed = 0
        val words = mutableSetOf<Long>()
        var millis: Long? = null
        var gradeAgain = 0
        var gradeHard = 0
        var gradeGood = 0
        var recallAgain = 0
        var recallHard = 0
        var recallGood = 0

        fun result() = StatisticsDay(
            epochDay = epochDay, newCount = newCount, reviewCount = reviewCount, practiceCount = practiceCount,
            spellingCount = spellingCount, spellingCorrect = spellingCorrect, spellingRevealed = spellingRevealed,
            distinctWords = words.size, activeSeconds = millis?.let(StudyTime::secondsOfTotal),
            gradeAgain = gradeAgain, gradeHard = gradeHard, gradeGood = gradeGood,
            recallAgain = recallAgain, recallHard = recallHard, recallGood = recallGood,
        )
    }

    private companion object {
        // Existing WordRepository.leechWords predicate; its caller MainViewModel uses 8.
        const val LEECH_MIN_LAPSES = 8
    }
}
