package com.ciyi.app.data

import com.ciyi.app.core.ActivityCounts
import com.ciyi.app.core.ActivityKind
import com.ciyi.app.core.DailyGoal
import com.ciyi.app.core.StudyTime
import java.time.LocalDate

/**
 * 每日目标读数：按业务日统计跨词库去重的学习单词数与有效学习秒数，以及补签记录的增删查。
 *
 * 计数只认 `REVIEW`/`PRACTICE` 且未撤销的事件——撤销与改判已经反映在 `revoked` 上，
 * 因此不需要另存一份「今日已学」的计数器。拼写记录（`spell_log`）默认不计入目标。
 */
internal class DailyGoalStore(private val db: JournalDatabase) {

    /**
     * 返回 `sinceAt <= at < untilAt` 之间每个业务日学过的词 id 集合（跨词库去重）。
     * 分桶把 `at` 前移 `boundaryHour` 小时后取本地日期，与 [DailyGoal.epochDay] 用同一条偏移规则。
     *
     * 这是目标侧唯一的原始读数：词数视图与个人挑战的跨天并集都从它派生，
     * 免得「按天去重再求和」和「窗口内取并集」两套算法各说各话。
     * `untilAt` 上界与统计页的 `at <= now` 同义——按备份原样导入的未来时刻不该算进今天。
     * 仓储侧调用必须显式传 `untilAt`；默认不封顶只服务于测试夹具。
     */
    fun wordIdsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long = Long.MAX_VALUE): Map<Long, Set<Long>> {
        val offset = boundaryHour.coerceIn(0, 23) * HOUR_MILLIS
        // 数值全部由内部整型拼进语句，避免以文本绑定时间戳导致比较与算术走错分支。
        val sql = "SELECT date((at - $offset) / 1000, 'unixepoch', 'localtime') AS bucket, lexicon_id" +
            " FROM learning_events" +
            " WHERE kind IN ('REVIEW','PRACTICE') AND revoked = 0 AND at >= $sinceAt AND at < $untilAt" +
            " GROUP BY bucket, lexicon_id"
        val days = LinkedHashMap<Long, MutableSet<Long>>()
        for (row in db.query(sql)) {
            val bucket = row["bucket"] as? String ?: continue
            val day = runCatching { LocalDate.parse(bucket).toEpochDay() }.getOrNull() ?: continue
            val lexiconId = (row["lexicon_id"] as? Number)?.toLong() ?: continue
            days.getOrPut(day) { LinkedHashSet<Long>() }.add(lexiconId)
        }
        return days
    }

    /**
     * [wordIdsByDay] 的词数视图，分桶与上界口径与它逐字一致，只是每天改取集合大小。
     */
    fun distinctWordsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long = Long.MAX_VALUE): Map<Long, Int> =
        wordIdsByDay(boundaryHour, sinceAt, untilAt).mapValues { it.value.size }

    /** 原始活动读数与去重词数分开：每类按当天不同单词计次，拼写也单独记录，是否计入由上层权重决定。 */
    fun activityCountsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long = Long.MAX_VALUE): Map<Long, ActivityCounts> {
        val offset = boundaryHour.coerceIn(0, 23) * HOUR_MILLIS
        val sql = "SELECT bucket,kind,lexicon_id,prev_state,before_json FROM (" +
            "SELECT date((e.at - $offset) / 1000, 'unixepoch', 'localtime') AS bucket," +
            "e.kind AS kind,e.lexicon_id AS lexicon_id,r.prev_state AS prev_state,e.before_json AS before_json" +
            " FROM learning_events e LEFT JOIN review_log r ON r.id=e.log_id" +
            " WHERE e.kind IN ('REVIEW','PRACTICE') AND e.revoked=0 AND e.at >= $sinceAt AND e.at < $untilAt " +
            "UNION ALL " +
            "SELECT date((at - $offset) / 1000, 'unixepoch', 'localtime') AS bucket," +
            "'SPELLING' AS kind,lexicon_id,NULL AS prev_state,NULL AS before_json FROM spell_log" +
            " WHERE at >= $sinceAt AND at < $untilAt)"
        val sets = mutableMapOf<Long, MutableMap<ActivityKind, MutableSet<Long>>>()
        for (row in db.query(sql)) {
            val bucket = row["bucket"] as? String ?: continue
            val day = runCatching { LocalDate.parse(bucket).toEpochDay() }.getOrNull() ?: continue
            val lexiconId = (row["lexicon_id"] as? Number)?.toLong() ?: continue
            val kind = when (row["kind"] as? String) {
                "PRACTICE" -> ActivityKind.PRACTICE
                "SPELLING" -> ActivityKind.SPELLING
                else -> {
                    val previousState = (row["prev_state"] as? Number)?.toInt()
                    val beforeState = if (previousState == null) {
                        runCatching { ReviewHistory.decode(row["before_json"] as? String ?: "null")?.state }.getOrNull()
                    } else null
                    if (previousState == 0 || (previousState == null && beforeState == 0)) ActivityKind.NEW_WORD
                    else ActivityKind.REVIEW
                }
            }
            sets.getOrPut(day) { mutableMapOf() }.getOrPut(kind) { linkedSetOf() }.add(lexiconId)
        }
        return sets.mapValues { (_, kinds) ->
            ActivityCounts(
                newWords = kinds[ActivityKind.NEW_WORD]?.size ?: 0,
                reviews = kinds[ActivityKind.REVIEW]?.size ?: 0,
                practices = kinds[ActivityKind.PRACTICE]?.size ?: 0,
                spellings = kinds[ActivityKind.SPELLING]?.size ?: 0,
            )
        }
    }

    /**
     * 返回 `sinceAt` 之后每个业务日的有效学习秒数（逐条封顶后求和，每天只截断一次）。
     *
     * 只收录「这天至少有一条时长记录」的日子：缺键即 [com.ciyi.app.core.DailyGoal] 里的「没有时长数据」，
     * 与「记到 0 秒」是两回事。分桶算法与 [distinctWordsByDay] 逐字一致，两侧口径不许漂移。
     * 拼写时长（`spell_log.elapsed_ms`）不参与，与「拼写默认不计入每日目标」一致。
     */
    fun activeSecondsByDay(boundaryHour: Int, sinceAt: Long, untilAt: Long = Long.MAX_VALUE): Map<Long, Int> {
        val offset = boundaryHour.coerceIn(0, 23) * HOUR_MILLIS
        val cap = StudyTime.MAX_ITEM_MILLIS
        val sql = "SELECT date((at - $offset) / 1000, 'unixepoch', 'localtime') AS bucket," +
            " SUM(MIN(duration_ms, $cap)) AS ms FROM learning_events" +
            " WHERE kind IN ('REVIEW','PRACTICE') AND revoked = 0 AND duration_ms IS NOT NULL" +
            " AND at >= $sinceAt AND at < $untilAt" +
            " GROUP BY bucket"
        return db.query(sql).mapNotNull { row ->
            val bucket = row["bucket"] as? String ?: return@mapNotNull null
            val day = runCatching { LocalDate.parse(bucket).toEpochDay() }.getOrNull() ?: return@mapNotNull null
            day to StudyTime.secondsOfTotal((row["ms"] as? Number)?.toLong() ?: 0L)
        }.toMap()
    }

    fun makeups(): Set<Long> =
        db.query("SELECT day FROM streak_makeups").mapNotNull { (it["day"] as? Number)?.toLong() }.toSet()

    /** 补一个不存在学习达标的日子；同一天重复补不额外占用额度，返回 false。 */
    fun addMakeup(day: Long, at: Long = System.currentTimeMillis()): Boolean {
        check(db.inTransaction)
        db.execute(
            "INSERT OR IGNORE INTO streak_makeups(day, created_at) VALUES($day, $at)"
        )
        return (db.query("SELECT changes() AS n").single()["n"] as Number).toInt() == 1
    }

    /** 撤销补签展示，不动任何学习记录。 */
    fun removeMakeup(day: Long): Boolean {
        check(db.inTransaction)
        db.execute("DELETE FROM streak_makeups WHERE day = $day")
        return (db.query("SELECT changes() AS n").single()["n"] as Number).toInt() >= 1
    }

    private companion object {
        const val HOUR_MILLIS = 3_600_000L
    }
}
