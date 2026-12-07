package com.ciyi.app.data

import com.ciyi.app.core.DailyGoal

internal object TodayCountsQuery {
    fun sql(coreOnly: Boolean): String {
        val core = if (coreOnly) " AND l.tier=1" else ""
        val from = if (coreOnly) {
            "FROM review_log r JOIN lexicon l ON l.id=r.lexicon_id " +
                "WHERE r.bank_id=? AND r.at>=? AND r.at<=?$core"
        } else {
            "FROM review_log r WHERE r.bank_id=? AND r.at>=? AND r.at<=?"
        }
        return "SELECT SUM(CASE WHEN r.prev_state=0 THEN 1 ELSE 0 END), " +
            "SUM(CASE WHEN r.prev_state>0 THEN 1 ELSE 0 END) $from"
    }

    fun args(bankId: Long, boundaryHour: Int, now: Long): Array<String> = arrayOf(
        bankId.toString(),
        DailyGoal.todayStart(now, boundaryHour).toString(),
        now.toString(),
    )
}
